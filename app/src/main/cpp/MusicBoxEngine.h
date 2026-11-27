#ifndef MUSICBOX_ENGINE_H
#define MUSICBOX_ENGINE_H

#include <oboe/Oboe.h>
#include <vector>

#include <DefaultAudioStreamCallback.h>
#include <TappableAudioSource.h>
#include <IRestartable.h>
#include "WaveTableSynthesizerSource.h"

#include <thread>
#include <atomic>
#include <mutex>

using namespace oboe;

class MusicBoxEngine : public IRestartable
{

public:
    MusicBoxEngine(std::vector<int> cpuIds);

    virtual ~MusicBoxEngine();

    void resetSynthesizer();

    bool isSilent() const;

    void noteOn(uint8_t note);

    void pause(bool isPause);

    void stopAndFlush();

    void resetForNewTrack();

    // from IRestartable
    virtual void restart() override;

    void readWaveformData(float *data, int32_t capacity);
    void readSpectrumData(float *data, int32_t capacity);

    static constexpr int SPECTRUM_MODE_FILTERBANK = 0;
    static constexpr int SPECTRUM_MODE_FFT = 1;
    void setSpectrumMode(int mode);

    FrameSpectrumProcessor4th spectrumProcessor;
    SpectrumProcessorFFT fftSpectrumProcessor;
    WaveformProcessor waveformProcessor;
    VuMeterProcessor vuMeterProcessor;

private:
    oboe::ManagedStream mStream;
    std::shared_ptr<WaveTableSynthesizerSource> mAudioSource;
    std::unique_ptr<DefaultAudioStreamCallback> mCallback;

    std::atomic<bool> visualCalcRunning{false};
    std::thread visualCalcWorker;
    std::mutex visualCalcMutex;

    std::atomic<int> spectrumMode{SPECTRUM_MODE_FILTERBANK};
    std::mutex spectrumMutex;


    oboe::Result createPlaybackStream();
    void createCallback(std::vector<int> cpuIds);
    bool start();


    void runVisualCalc();
    void stopVisualCalc();
    void visualCalcThread();
};

#endif //MUSICBOX_ENGINE_H
