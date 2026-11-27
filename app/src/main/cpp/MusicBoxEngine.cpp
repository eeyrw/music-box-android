#include <memory>
#include <cstring>
#include "MusicBoxEngine.h"
#include "WaveTableSynthesizerSource.h"
#include "AudioVisualCalc.h"
/**
 * Main audio engine for the MegaDrone sample. It is responsible for:
 *
 * - Creating the callback object which will be supplied when constructing the audio stream
 * - Setting the CPU core IDs to which the callback thread should bind to
 * - Creating the playback stream, including setting the callback object
 * - Creating `Synth` which will render the audio inside the callback
 * - Starting the playback stream
 * - Restarting the playback stream when `restart()` is called by the callback object
 *
 * @param cpuIds
 */
MusicBoxEngine::MusicBoxEngine(std::vector<int> cpuIds) {
    createCallback(cpuIds);
    if (start()) {
        runVisualCalc();
    }
}

MusicBoxEngine::~MusicBoxEngine() {
    // Stop the visualization worker before any member it touches is destroyed.
    stopVisualCalc();
    if (visualCalcWorker.joinable()) {
        visualCalcWorker.join();
    }

    // Close the stream before releasing the callback it points at.
    if (mStream) {
        mStream->stop();
        mStream->close();
        mStream.reset();
    }

    mCallback.reset();
    mAudioSource.reset();
}

void MusicBoxEngine::pause(bool isPause) {
    if (!mStream) {
        return;
    }
    if (isPause) {
        mStream->pause();
        // 暂停后清掉硬件/队列里尚未播出的旧帧，避免下次启动先放出上一首的残留。
        mStream->flush();
        stopVisualCalc();
    } else {
        // 启动前再清一次；部分设备 pause/start 之间仍会保留 buffer。
        mStream->flush();
        mStream->start();
        runVisualCalc();
    }
}

void MusicBoxEngine::stopAndFlush() {
    if (!mStream) {
        return;
    }
    // OpenSL ES 的 requestStop() 会同时 Clear buffer queue；AAudio stop 也会
    // 丢弃尚未播放的帧。比 pause + flush 更适合换曲。
    mStream->stop();
    mStream->flush();
    stopVisualCalc();
}

void MusicBoxEngine::resetForNewTrack() {
    LOGD("Reset audio stream for new track.");
    stopVisualCalc();

    // 仅 stop + flush 在部分设备/后端上仍可能留下已提交到音频设备的帧。
    // 换曲时直接关闭并重新打开 stream，硬件缓冲必然是空的。
    if (mStream) {
        mStream->stop();
        mStream->flush();
        mStream->close();
        mStream.reset();
    }

    if (!start()) {
        LOGE("Failed to recreate playback stream for new track.");
        return;
    }
    resetSynthesizer();
}

void MusicBoxEngine::resetSynthesizer() {
    LOGD("Reset the synthesizer.");
    auto source = std::atomic_load(&mAudioSource);
    if (source) {
        source->resetSynthesizer();
    }

    {
        std::lock_guard<std::mutex> lock(spectrumMutex);
        waveformProcessor.reset();
        spectrumProcessor.reset();
        fftSpectrumProcessor.reset();
        vuMeterProcessor.reset();
    }
}

bool MusicBoxEngine::isSilent() const {
    auto source = std::atomic_load(&mAudioSource);
    return !source || source->isSilent();
}

void MusicBoxEngine::noteOn(uint8_t note) {
    auto source = std::atomic_load(&mAudioSource);
    if (source) {
        source->postNoteOn(note);
    }
}

void MusicBoxEngine::restart() {
    LOGD("Restart the playback stream.");
    if (start()) {
        runVisualCalc();
        if (mStream) {
            mStream->start();
        }
    }
}

void MusicBoxEngine::readWaveformData(float *data, int32_t capacity) {
    if (!data || capacity <= 0) {
        return;
    }
    const WaveformFrame* pBlk;
    pBlk = waveformProcessor.waveformSnapshot.beginRead();
    if(pBlk) {
        int32_t n = std::min<int32_t>(capacity, VISUAL_POINTS);
        memcpy(data, pBlk->waveform, n * sizeof(float));
        if (n < capacity) {
            memset(data + n, 0, (capacity - n) * sizeof(float));
        }
        waveformProcessor.waveformSnapshot.endRead(pBlk);
    } else if (capacity > 0) {
        memset(data, 0, capacity * sizeof(float));
    }

}

void MusicBoxEngine::setSpectrumMode(int mode) {
    mode = (mode == SPECTRUM_MODE_FFT) ? SPECTRUM_MODE_FFT : SPECTRUM_MODE_FILTERBANK;
    if (spectrumMode.exchange(mode) == mode) {
        return;
    }

    std::lock_guard<std::mutex> lock(spectrumMutex);
    spectrumProcessor.reset();
    fftSpectrumProcessor.reset();
}

void MusicBoxEngine::readSpectrumData(float *data, int32_t capacity) {
    if (!data || capacity <= 0) {
        return;
    }

    const int mode = spectrumMode.load();
    if (mode == SPECTRUM_MODE_FFT) {
        const SpectrumFrame* pBlk = fftSpectrumProcessor.spectrumSnapshot.beginRead();
        if (pBlk) {
            int32_t n = std::min<int32_t>(capacity, SPECTRUM_BANDS);
            memcpy(data, pBlk->bands, n * sizeof(float));
            for (int32_t i = n; i < capacity; i++) {
                data[i] = DB_SILENCE;
            }
            fftSpectrumProcessor.spectrumSnapshot.endRead(pBlk);
        } else {
            for (int32_t i = 0; i < capacity; i++) {
                data[i] = DB_SILENCE;
            }
        }
        return;
    }

    const SpectrumFrame* pBlk = spectrumProcessor.spectrumSnapshot.beginRead();
    if(pBlk) {
        int32_t n = std::min<int32_t>(capacity, SPECTRUM_BANDS);
        memcpy(data, pBlk->bands, n * sizeof(float));
        for (int32_t i = n; i < capacity; i++) {
            data[i] = DB_SILENCE;
        }
        spectrumProcessor.spectrumSnapshot.endRead(pBlk);
    } else {
        // 没有有效帧时必须是静音（不能留 0，0 代表 0dBFS）
        for (int32_t i = 0; i < capacity; i++) {
            data[i] = DB_SILENCE;
        }
    }
}

// Create the playback stream
oboe::Result MusicBoxEngine::createPlaybackStream() {
    oboe::AudioStreamBuilder builder;
    return builder.setSharingMode(oboe::SharingMode::Exclusive)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setFormat(oboe::AudioFormat::Float)
            ->setCallback(mCallback.get())
            ->setSampleRate(32000)
            ->setFramesPerCallback(512)
            ->openManagedStream(mStream);
}

// Create the callback and set its thread affinity to the supplied CPU core IDs
void MusicBoxEngine::createCallback(std::vector<int> cpuIds) {
    // Create the callback, we supply ourselves as the parent so that we can restart the stream
    // when it's disconnected
    mCallback = std::make_unique<DefaultAudioStreamCallback>(*this);

    // Bind the audio callback to specific CPU cores as this can help avoid underruns caused by
    // core migrations
    mCallback->setCpuIds(cpuIds);
    mCallback->setThreadAffinityEnabled(true);
}

void MusicBoxEngine::runVisualCalc()
{
    std::lock_guard<std::mutex> lock(visualCalcMutex);
    if (visualCalcRunning.load()) {
        return;
    }
    if (visualCalcWorker.joinable()) {
        visualCalcWorker.join();
    }
    visualCalcRunning.store(true);
    visualCalcWorker = std::thread(&MusicBoxEngine::visualCalcThread, this);
}

void MusicBoxEngine::stopVisualCalc()
{
    std::lock_guard<std::mutex> lock(visualCalcMutex);
    visualCalcRunning.store(false);
}

bool MusicBoxEngine::start() {
    auto result = createPlaybackStream();
    if (result != Result::OK) {
        LOGE("Failed to create the playback stream. Error: %s", convertToText(result));
        return false;
    }

    LOGD("Start the playback stream.");
    // Create our synthesizer audio source using the properties of the stream
    auto source = std::make_shared<WaveTableSynthesizerSource>(mStream->getSampleRate(),
                                                               mStream->getChannelCount());
    std::atomic_store(&mAudioSource, source);
    mCallback->setSource(std::dynamic_pointer_cast<IRenderableAudio>(source));
    return true;
}

void MusicBoxEngine::visualCalcThread() {
    using clock = std::chrono::steady_clock;
    constexpr auto interval = std::chrono::milliseconds(EXTRACT_INTERVAL_MS);
    auto nextTick = clock::now();

    while (visualCalcRunning.load()) {
        nextTick += interval;

        // 非阻塞：永远读“最新快照”
        auto source = std::atomic_load(&mAudioSource);
        if (source) {
            const AudioBlock* pBlk = source->visualInputSnapshot.beginRead();
            if (pBlk != nullptr) {
                {
                    std::lock_guard<std::mutex> lock(spectrumMutex);
                    waveformProcessor.processBlock(*pBlk);
                    vuMeterProcessor.processBlock(*pBlk);
                    if (spectrumMode.load() == SPECTRUM_MODE_FFT) {
                        fftSpectrumProcessor.processBlock(*pBlk);
                    } else {
                        spectrumProcessor.processBlock(*pBlk);
                    }
                }
                source->visualInputSnapshot.endRead(pBlk);
            }
        }

        std::this_thread::sleep_until(nextTick);
    }
}