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
#include <atomic>
#include <cstring>
#include <mutex>

struct SynthEvent {
    enum Type : uint8_t {
        NoteOn
    } type;

    uint8_t note;
    uint32_t generation;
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
        postEvent(SynthEvent{SynthEvent::NoteOn, note,
                             eventGeneration.load(std::memory_order_acquire)});
    }

    void noteOn(uint8_t note) {
        postNoteOn(note);
    };

    void resetSynthesizer() {
        // 不通过事件队列重置：队列里可能还有旧的 NoteOn，重置必须立即生效。
        eventGeneration.fetch_add(1, std::memory_order_acq_rel);
    }

    bool isSilent() const {
        return silent.load(std::memory_order_acquire);
    }

    // From IRenderableAudio
    void renderAudio(float *audioData, int32_t numFrames) override {

        SynthEvent evt;

        // 换曲/停止时递增 generation；音频线程在这里丢弃旧曲目遗留的事件和声音。
        applyResetIfNeeded(eventGeneration.load(std::memory_order_acquire));

        for (int i = 0; i < numFrames; ++i) {
            while (eventQueue.pop(evt)) {
                if (evt.generation != appliedGeneration) {
                    // 事件可能比本 block 开始时更新：只接受当前 generation 的事件，
                    // 旧 generation 的 NoteOn 直接丢弃。
                    uint32_t latest = eventGeneration.load(std::memory_order_acquire);
                    if (evt.generation != latest) {
                        continue;
                    }
                    applyResetIfNeeded(latest);
                }
                if (evt.type == SynthEvent::NoteOn) {
                    NoteOn(&player.mainSynthesizer, evt.note);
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

        // 给 Java 层一个可靠的“尾音是否已经结束”信号；envelopeLevel 未归零
        // 就说明还有 voice 在发声（包括低音尚未走完 attack 的情况）。
        bool active = false;
        for (uint32_t i = 0; i < POLY_NUM; ++i) {
            if (player.mainSynthesizer.SoundUnitList[i].envelopeLevel != 0) {
                active = true;
                break;
            }
        }
        silent.store(!active, std::memory_order_release);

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
    void applyResetIfNeeded(uint32_t generation) {
        if (generation == appliedGeneration) {
            return;
        }
        PlayerResetSynthesizer(&player);
        appliedGeneration = generation;
        rawPCMTapPtr = 0;
        memset(pcmSamples, 0, sizeof(pcmSamples));
        silent.store(true, std::memory_order_release);

        auto *block = visualInputSnapshot.beginWrite();
        if (block != nullptr) {
            memset(block->samples, 0, sizeof(block->samples));
            visualInputSnapshot.endWrite(block);
        }
    }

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
    std::atomic<uint32_t> eventGeneration{0};
    uint32_t appliedGeneration = 0;
    std::atomic<bool> silent{true};
    float pcmSamples[AUDIO_BLOCK];
    int rawPCMTapPtr = 0;
};

#endif //MEGADRONE_SYNTH_H
