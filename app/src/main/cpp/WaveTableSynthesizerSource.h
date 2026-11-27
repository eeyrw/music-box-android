#ifndef MUSICBOX_SYNTH_H
#define MUSICBOX_SYNTH_H

#include <array>
#include <TappableAudioSource.h>
#include <MonoToStereo.h>
#include <Player.h>
#include "LockFreeQueue.h"
#include "PinnedSnapshot.h"
#include "AudioVisualCalc.h"

#include <cstdint>
#include <mutex>

struct SynthEvent {
    enum Type : uint8_t {
        NoteOn,
        NoteOff,
        Reset
    } type;

    uint8_t note;
};





extern "C" void pushAudio(const float *data);


class WaveTableSynthesizerSource : public IRenderableAudio {
public:

    PinnedSnapshot<AudioBlock> visualInputSnapshot;

    WaveTableSynthesizerSource(int32_t sampleRate, int32_t channelCount){
        mChannelCount = channelCount;
        mSampleRate = sampleRate;
        PlayerInit(&player);
    }

    // 主线程或 MIDI 线程调用
    void postNoteOn(uint8_t note) {
        postEvent(SynthEvent{SynthEvent::NoteOn, note});
    }

    void noteOn(uint8_t note) {
        postNoteOn(note);
    };

    void resetSynthesizer() {
        postEvent(SynthEvent{SynthEvent::Reset, 0});
    }

    // From IRenderableAudio
    void renderAudio(float *audioData, int32_t numFrames) override {

        SynthEvent evt;


        for (int i = 0; i < numFrames; ++i) {
            while (eventQueue.pop(evt)) {
                if (evt.type == SynthEvent::NoteOn) {
                    NoteOn(&player.mainSynthesizer, evt.note);
                } else if (evt.type == SynthEvent::Reset) {
                    PlayerResetSynthesizer(&player);
                }
            }
            Player32kProc(&player);
            audioData[i] = (float) (player.mainSynthesizer.mixOut >> 8) / (float) 32768 * 0.5;

            // ======== 频谱 tap（新增） ========
            float tapSample = audioData[i];
            if (!std::isfinite(tapSample)) {
                tapSample = 0.0f;
            }
            pcmSamples[rawPCMTapPtr++] = std::max(-1.0f, std::min(1.0f, tapSample));
            if (rawPCMTapPtr == AUDIO_BLOCK) {
                auto *block = visualInputSnapshot.beginWrite();
                if (block != nullptr) {
                    memcpy(block->samples, pcmSamples, sizeof(block->samples));
                    visualInputSnapshot.endWrite(block);
                }
                rawPCMTapPtr = 0;
            }
            // =================================
            PlayerProcess(&player);
        }


        constexpr int kChannelCountStereo = 2;
        // We assume that audioData has sufficient frames to hold the stereo output, so copy each
        // frame in the input to the output twice, working our way backwards through the input array
        // e.g. 123 => 112233
        if (mChannelCount == oboe::ChannelCount::Stereo) {
            for (int i = numFrames - 1; i >= 0; --i) {
                audioData[i * kChannelCountStereo] = audioData[i];
                audioData[i * kChannelCountStereo + 1] = audioData[i];
            }
        }
    };

    virtual ~WaveTableSynthesizerSource() {
    }

private:
    void postEvent(const SynthEvent &event) {
        // The queue is SPSC; serialize the (rare) multiple producer paths.
        std::lock_guard<std::mutex> lock(mQueueMutex);
        eventQueue.push(event);
    }

    // Rendering objects
    int mChannelCount;
    int mSampleRate;
    Player player;
    LockFreeQueue<SynthEvent, 32> eventQueue;
    std::mutex mQueueMutex;
    float pcmSamples[AUDIO_BLOCK];
    int rawPCMTapPtr = 0;
};

#endif //MEGADRONE_SYNTH_H
