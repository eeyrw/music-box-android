#pragma once
#include <cmath>
#include <vector>
#include <complex>
#include <algorithm>
#include <cstring>
#include "PinnedSnapshot.h"

/*
 * =========================================================
 * 全局配置
 * =========================================================
 */

#define SAMPLE_RATE        32000
#define AUDIO_BLOCK        1024
#define SPECTRUM_BANDS     128
#define VISUAL_POINTS      256
#define EXTRACT_INTERVAL_MS 20

static_assert(SPECTRUM_BANDS > 1, "SPECTRUM_BANDS must be at least 2");
static_assert(VISUAL_POINTS <= AUDIO_BLOCK, "VISUAL_POINTS must not exceed AUDIO_BLOCK");
static_assert((AUDIO_BLOCK & (AUDIO_BLOCK - 1)) == 0, "FFT requires power-of-two AUDIO_BLOCK");

static constexpr float DB_SILENCE = -120.0f;

/*
 * =========================================================
 * 音频与可视化数据结构
 * =========================================================
 */

struct AudioBlock {
    float samples[AUDIO_BLOCK];
};

struct SpectrumFrame {
    float bands[SPECTRUM_BANDS];
};

struct WaveformFrame {
    float waveform[VISUAL_POINTS];
};

/*
 * =========================================================
 * 二阶 IIR 滤波器（Direct Form I）
 * =========================================================
 *
 * ⚠️ 有状态，历史样本 z1/z2 必须能 reset
 */
struct Biquad {
    float b0{}, b1{}, b2{};
    float a1{}, a2{};

    float z1 = 0.0f;
    float z2 = 0.0f;

    inline float process(float x) {
        if (!std::isfinite(x)) {
            x = 0.0f;
        }
        float y = b0 * x + z1;
        z1 = b1 * x - a1 * y + z2;
        z2 = b2 * x - a2 * y;

        // 数值发散 / NaN 保护：一处坏样本不能永久污染滤波器状态
        if (!std::isfinite(y) || !std::isfinite(z1) || !std::isfinite(z2)
            || std::fabs(y) > 1e6f
            || std::fabs(z1) > 1e6f || std::fabs(z2) > 1e6f) {
            z1 = 0.0f;
            z2 = 0.0f;
            return 0.0f;
        }

        // 静音时避免 denormal 拖慢
        if (std::fabs(z1) < 1e-20f) z1 = 0.0f;
        if (std::fabs(z2) < 1e-20f) z2 = 0.0f;
        return y;
    }

    // ⭐ reset 清空滤波器历史状态
    inline void reset() {
        z1 = 0.0f;
        z2 = 0.0f;
    }
};

/*
 * =========================================================
 * 四阶带通滤波器 = 两个 biquad 串联
 * =========================================================
 */
struct MultiBiquad {
    Biquad stages[2];

    inline float process(float x) {
        x = stages[0].process(x);
        x = stages[1].process(x);
        return x;
    }

    // ⭐ reset 清空两个二阶滤波器历史状态
    inline void reset() {
        stages[0].reset();
        stages[1].reset();
    }
};

/*
 * =========================================================
 * 包络跟随器（sample 域）
 * =========================================================
 */
struct Envelope {
    float value = 0.0f;
    float attack{};
    float release{};

    Envelope() = default;

    Envelope(float attackMs, float releaseMs) {
        attack = std::exp(-1.0f / (attackMs * 0.001f * SAMPLE_RATE));
        release = std::exp(-1.0f / (releaseMs * 0.001f * SAMPLE_RATE));
    }

    inline float process(float x) {
        float v = std::fabs(x);
        if (v > value)
            value = attack * value + (1.0f - attack) * v;
        else
            value = release * value + (1.0f - release) * v;
        return value;
    }

    // ⭐ reset = 清零包络历史
    inline void reset(float v = 0.0f) {
        value = v;
    }
};

/*
 * =========================================================
 * Frame-domain 平滑器（固定 dt）
 * =========================================================
 */
struct FrameSmoother {
    float value = 0.0f;
    float attackAlpha{};
    float releaseAlpha{};

    FrameSmoother() = default;

    FrameSmoother(float dtMs, float attackMs, float releaseMs) {
        float dt = dtMs * 0.001f;

        if (attackMs <= 0.0f)
            attackAlpha = 1.0f;
        else
            attackAlpha = 1.0f - std::exp(-dt / (attackMs * 0.001f));

        if (releaseMs <= 0.0f)
            releaseAlpha = 1.0f;
        else
            releaseAlpha = 1.0f - std::exp(-dt / (releaseMs * 0.001f));
    }

    inline float process(float x) {
        if (!std::isfinite(x)) {
            x = 0.0f;
        }
        if (x > value)
            value += attackAlpha * (x - value);
        else
            value += releaseAlpha * (x - value);

        if (!std::isfinite(value)) {
            value = 0.0f;
        } else if (std::fabs(value) < 1e-20f) {
            value = 0.0f;
        }
        return value;
    }

    // ⭐ reset 清空跨帧历史
    inline void reset(float v = 0.0f) {
        value = v;
    }
};

/*
 * =========================================================
 * 波形处理器（触发 + 采样）
 * =========================================================
 */
class WaveformProcessor {
public:
    float triggerLevel = 0.1f;
    float minAvailableRatio = 0.5f;

    void processBlock(const AudioBlock &blk) {
        int triggerPos = findTrigger(blk);
        int available = AUDIO_BLOCK - triggerPos;
        int minAvailable = (int) (AUDIO_BLOCK * minAvailableRatio);

        if (available < minAvailable)
            return;

        float step = (float) available / VISUAL_POINTS;

        auto *p = waveformSnapshot.beginWrite();
        if (!p) return;

        for (int i = 0; i < VISUAL_POINTS; i++) {
            int idx = triggerPos + (int) (i * step);
            if (idx >= AUDIO_BLOCK)
                idx = AUDIO_BLOCK - 1;
            p->waveform[i] = blk.samples[idx];
        }

        waveformSnapshot.endWrite(p);
    }

    // ⭐ reset 清空 waveform 输出，避免残影
    void reset() {
        if (auto *p = waveformSnapshot.beginWrite()) {
            std::memset(p->waveform, 0, sizeof(p->waveform));
            waveformSnapshot.endWrite(p);
        }
    }

    PinnedSnapshot<WaveformFrame> waveformSnapshot;

private:
    int findTrigger(const AudioBlock &blk) {
        for (int i = 1; i < AUDIO_BLOCK; i++) {
            if (blk.samples[i - 1] < triggerLevel &&
                blk.samples[i] >= triggerLevel)
                return i;
        }
        return 0;
    }
};


/*
 * =========================================================
 * VuMeterProcessor
 * =========================================================
 *
 * - 计算 RMS / Peak / PeakHold（dBFS）
 * - 复用 FrameSmoother 做平滑
 * - GUI 只读取 PinnedSnapshot
 * - 支持 reset
 */
struct VuLevel {
    float rmsDb = -60.0f;
    float peakDb = -60.0f;
    float peakHoldDb = -60.0f;
};

class VuMeterProcessor {
public:
    VuMeterProcessor() {
        rmsSmoother = FrameSmoother(EXTRACT_INTERVAL_MS, 10.f, 50.f);
        peakSmoother = FrameSmoother(EXTRACT_INTERVAL_MS, 10.f, 50.f);
    }

    /*
     * 处理每个音频 block
     */
    void processBlock(const AudioBlock &blk) {
        float sumSq = 0.0f;
        float peak = 0.0f;

        for (int i = 0; i < AUDIO_BLOCK; i++) {
            float s = blk.samples[i];
            if (!std::isfinite(s)) {
                s = 0.0f;
            }
            s = std::max(-16.0f, std::min(16.0f, s));
            sumSq += s * s;
            peak = std::max(peak, std::fabs(s));
        }

        // 线性 RMS / Peak 平滑（先夹住输入，避免 Inf 进入有状态的 smoother）
        float rmsRaw = std::sqrt(std::max(0.0f, sumSq) / (float) AUDIO_BLOCK);
        if (!std::isfinite(rmsRaw)) {
            rmsRaw = 0.0f;
        }
        float rmsLin = rmsSmoother.process(std::min(rmsRaw, 16.0f));
        float peakLin = peakSmoother.process(std::min(peak, 16.0f));

        float rmsDb = linearToDb(rmsLin);
        float peakDb = linearToDb(peakLin);

        uint64_t nowMs = getTimeMs();

        // Peak Hold
        if (peakDb >= peakHoldDb) {
            peakHoldDb = std::min(peakDb, 0.0f);
            lastPeakTimeMs = nowMs;
        } else if (nowMs - lastPeakTimeMs > PEAK_HOLD_MS) {
            peakHoldDb = std::max(DB_FLOOR, peakHoldDb - PEAK_FALL_DB);
            if (peakHoldDb < peakDb)
                peakHoldDb = peakDb;
        }

        // 写入 snapshot，GUI 直接读取
        auto *pFrame = snapshot.beginWrite();
        if (!pFrame) return;

        pFrame->rmsDb = rmsDb;
        pFrame->peakDb = peakDb;
        pFrame->peakHoldDb = peakHoldDb;

        snapshot.endWrite(pFrame);
    }

    /*
     * 重置所有状态
     */
    void reset() {
        rmsSmoother.reset(0.0f);
        peakSmoother.reset(0.0f);
        peakHoldDb = DB_FLOOR;
        lastPeakTimeMs = 0;

        if (auto *pFrame = snapshot.beginWrite()) {
            pFrame->rmsDb = DB_FLOOR;
            pFrame->peakDb = DB_FLOOR;
            pFrame->peakHoldDb = DB_FLOOR;
            snapshot.endWrite(pFrame);
        }
    }

    PinnedSnapshot<VuLevel> snapshot;

private:
    FrameSmoother rmsSmoother;
    FrameSmoother peakSmoother;

    float peakHoldDb = DB_FLOOR;
    uint64_t lastPeakTimeMs = 0;

    static constexpr float DB_FLOOR = -60.0f;
    static constexpr long PEAK_HOLD_MS = 600;   // ms
    static constexpr float PEAK_FALL_DB = 1.2f;

    inline float linearToDb(float x) {
        if (!std::isfinite(x) || x <= 1e-6f) {
            return DB_SILENCE;
        }
        float db = 20.0f * std::log10(x);
        if (!std::isfinite(db)) {
            return DB_SILENCE;
        }
        return std::max(DB_SILENCE, std::min(0.0f, db));
    }

    // 简单时间获取函数，可根据实际平台改
    inline uint64_t getTimeMs() {
        // C++11 chrono
        using namespace std::chrono;
        return duration_cast<milliseconds>(
                steady_clock::now().time_since_epoch()
        ).count();
    }
};


/*
 * =========================================================
 * FrameSpectrumProcessor4th（四阶 filterbank + RMS + frame smoother）
 * =========================================================
 */
class FrameSpectrumProcessor4th {
public:
    FrameSpectrumProcessor4th() {
        for (int b = 0; b < SPECTRUM_BANDS; b++) {
            for (int h = 0; h < HISTORY_FRAMES; h++) {
                history[h][b] = DB_SILENCE;
            }
            lastDb[b] = DB_SILENCE;
        }
        initFilters();
        for (int i = 0; i < SPECTRUM_BANDS; i++)
            smoothers[i] = FrameSmoother(EXTRACT_INTERVAL_MS, 20.f, 100.f);
    }

    const float *getFrequencies() const { return freqs; }

    void processBlock(const AudioBlock& blk) {
        float energy[SPECTRUM_BANDS] = {};

        // 样本级能量累加
        for (int i = 0; i < AUDIO_BLOCK; i++) {
            float x = blk.samples[i];
            if (!std::isfinite(x)) {
                x = 0.0f;
            }
            x = std::max(-16.0f, std::min(16.0f, x));
            for (int b = 0; b < SPECTRUM_BANDS; b++) {
                float y = filters[b].process(x);
                float e = y * y;
                if (std::isfinite(e) && e < 1e12f) {
                    energy[b] += e;
                } else {
                    filters[b].reset();
                }
            }
        }

        auto* pFrame = spectrumSnapshot.beginWrite();
        if (!pFrame) return;

        for (int b = 0; b < SPECTRUM_BANDS; b++) {
            float rms = std::sqrt(std::max(0.0f, energy[b]) / (float) AUDIO_BLOCK);
            if (!std::isfinite(rms)) {
                rms = 0.0f;
            }
            float lin = smoothers[b].process(std::min(rms, 16.0f));
            float db = 20.0f * std::log10f(std::max(lin, 1e-6f));
            if (!std::isfinite(db)) {
                db = DB_SILENCE;
            }
            db = std::max(DB_SILENCE, std::min(0.0f, db));

            // 单帧中值：拒绝瞬态 click 造成的“整屏闪一下”
            history[historyIndex][b] = db;
            float a = history[0][b];
            float c = history[1][b];
            float d = history[2][b];
            float med = std::max(std::min(a, c), std::min(std::max(a, c), d));

            // 斜率限制：上升 9dB/帧，下降 12dB/帧
            float prev = lastDb[b];
            if (med > prev + MAX_RISE_DB_PER_FRAME) {
                med = prev + MAX_RISE_DB_PER_FRAME;
            } else if (med < prev - MAX_FALL_DB_PER_FRAME) {
                med = prev - MAX_FALL_DB_PER_FRAME;
            }
            lastDb[b] = med;
            pFrame->bands[b] = med;
        }

        historyIndex = (historyIndex + 1) % HISTORY_FRAMES;
        spectrumSnapshot.endWrite(pFrame);
    }

    // ⭐ reset = 清空滤波历史 + 平滑历史 + GUI 输出
    void reset() {
        for (int b = 0; b < SPECTRUM_BANDS; b++) {
            filters[b].reset();
            smoothers[b].reset(0.0f);
            for (int h = 0; h < HISTORY_FRAMES; h++) {
                history[h][b] = DB_SILENCE;
            }
            lastDb[b] = DB_SILENCE;
        }
        historyIndex = 0;

        if (auto *pFrame = spectrumSnapshot.beginWrite()) {
            for (float &band : pFrame->bands) {
                band = DB_SILENCE;
            }
            spectrumSnapshot.endWrite(pFrame);
        }
    }

    PinnedSnapshot<SpectrumFrame> spectrumSnapshot;

private:
    static constexpr int HISTORY_FRAMES = 3;
    static constexpr float MAX_RISE_DB_PER_FRAME = 9.0f;
    static constexpr float MAX_FALL_DB_PER_FRAME = 12.0f;

    MultiBiquad filters[SPECTRUM_BANDS];
    FrameSmoother smoothers[SPECTRUM_BANDS];
    float freqs[SPECTRUM_BANDS]{};
    float history[HISTORY_FRAMES][SPECTRUM_BANDS]{};
    float lastDb[SPECTRUM_BANDS]{};
    int historyIndex = 0;

    void initFilters() {
        const float fMin = 50.0f;
        const float nyquist = 0.5f * (float) SAMPLE_RATE;
        const float fMax = std::min(12000.0f, nyquist * 0.9f);
        const float range = std::max(fMax / fMin, 1.01f);
        const float octaves = std::max(0.1f, std::log2(range));
        const float bandsPerOctave = (float) SPECTRUM_BANDS / octaves;

        float qDen = std::pow(2.0f, 1.0f / bandsPerOctave) - 1.0f;
        float q = (qDen > 1e-4f) ? (1.0f / qDen) : 12.0f;
        // 高 Q 会让瞬态长时间振铃，视觉频谱没有必要那么窄
        q = std::max(0.5f, std::min(12.0f, q));

        for (int i = 0; i < SPECTRUM_BANDS; i++) {
            float t = (float) i / (float) (SPECTRUM_BANDS - 1);
            float fc = fMin * std::pow(range, t);
            if (!(fc > 0.0f) || fc >= nyquist) {
                fc = nyquist * 0.5f;
            }
            freqs[i] = fc;

            for (int s = 0; s < 2; s++)
                makeBandpass(filters[i].stages[s], fc, q);
        }
    }

    void makeBandpass(Biquad& bq, float fc, float q) {
        float w0 = 2.0f * M_PI * fc / SAMPLE_RATE;
        float alpha = std::sinf(w0) / (2.0f * q);
        float a0 = 1.0f + alpha;

        // 不稳定/非法参数直接旁路，绝不让极点在单位圆外
        if (!std::isfinite(alpha) || !(alpha > 0.0f) || !(a0 > 1e-6f)
            || !(fc > 0.0f) || !(fc < 0.5f * SAMPLE_RATE)) {
            bq.b0 = 0.0f;
            bq.b1 = 0.0f;
            bq.b2 = 0.0f;
            bq.a1 = 0.0f;
            bq.a2 = 0.0f;
            bq.reset();
            return;
        }

        float b0 = alpha;
        float b1 = 0.0f;
        float b2 = -alpha;
        float a1 = -2.0f * std::cosf(w0);
        float a2 = 1.0f - alpha;

        bq.b0 = b0 / a0;
        bq.b1 = b1 / a0;
        bq.b2 = b2 / a0;
        bq.a1 = a1 / a0;
        bq.a2 = a2 / a0;
        bq.reset();
    }
};

/*
 * =========================================================
 * SpectrumProcessorFFT（Hann window + FFT + frame smoother）
 * =========================================================
 */
class SpectrumProcessorFFT {
public:
    SpectrumProcessorFFT() {
        N = AUDIO_BLOCK;
        fftBuffer.resize(N);
        window.resize(N);
        for (int i = 0; i < N; i++) {
            window[i] = 0.5f * (1.0f - std::cos(2.0f * M_PI * i / (N - 1)));
        }

        const float nyquist = 0.5f * (float) SAMPLE_RATE;

        for (int b = 0; b < SPECTRUM_BANDS; b++) {
            // FFT 使用线性频率轴：0 ~ Nyquist
            float f0 = nyquist * (float) b / (float) SPECTRUM_BANDS;
            float f1 = nyquist * (float) (b + 1) / (float) SPECTRUM_BANDS;

            int bin0 = (int) (f0 * (float) N / (float) SAMPLE_RATE);
            int bin1 = (int) (f1 * (float) N / (float) SAMPLE_RATE);
            bin0 = std::max(1, std::min(N / 2 - 1, bin0));
            bin1 = std::max(bin0, std::min(N / 2 - 1, bin1));

            bandStart[b] = bin0;
            bandEnd[b] = bin1;
            smoothers[b] = FrameSmoother(EXTRACT_INTERVAL_MS, 30.f, 120.f);
        }
    }

    void processBlock(const AudioBlock& blk) {
        for (int i = 0; i < N; i++) {
            float s = blk.samples[i];
            if (!std::isfinite(s)) {
                s = 0.0f;
            }
            s = std::max(-16.0f, std::min(16.0f, s));
            fftBuffer[i] = std::complex<float>(s * window[i], 0.0f);
        }

        fft(fftBuffer);

        auto* pFrame = spectrumSnapshot.beginWrite();
        if (!pFrame) return;

        for (int b = 0; b < SPECTRUM_BANDS; b++) {
            float mag = 0.0f;
            for (int bin = bandStart[b]; bin <= bandEnd[b]; bin++) {
                float m = std::abs(fftBuffer[bin]) * 2.0f / (float) N;
                if (std::isfinite(m)) {
                    mag = std::max(mag, m);
                }
            }

            float lin = smoothers[b].process(std::min(mag, 16.0f));
            float db = 20.0f * std::log10f(std::max(lin, 1e-6f));
            if (!std::isfinite(db)) {
                db = DB_SILENCE;
            }
            pFrame->bands[b] = std::max(DB_SILENCE, std::min(0.0f, db));
        }

        spectrumSnapshot.endWrite(pFrame);
    }

    // 清空 frame smoother 历史 + GUI 输出
    void reset() {
        for (int b = 0; b < SPECTRUM_BANDS; b++) {
            smoothers[b].reset(0.0f);
        }

        if (auto *pFrame = spectrumSnapshot.beginWrite()) {
            for (float &band : pFrame->bands) {
                band = DB_SILENCE;
            }
            spectrumSnapshot.endWrite(pFrame);
        }
    }

    PinnedSnapshot<SpectrumFrame> spectrumSnapshot;

private:
    int N{};
    int bandStart[SPECTRUM_BANDS]{};
    int bandEnd[SPECTRUM_BANDS]{};
    FrameSmoother smoothers[SPECTRUM_BANDS];
    std::vector<float> window;
    std::vector<std::complex<float>> fftBuffer;

    void fft(std::vector<std::complex<float>>& a) {
        const int n = (int) a.size();

        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; j & bit; bit >>= 1) {
                j ^= bit;
            }
            j ^= bit;
            if (i < j) {
                std::swap(a[i], a[j]);
            }
        }

        for (int len = 2; len <= n; len <<= 1) {
            const float ang = -2.0f * (float) M_PI / (float) len;
            const std::complex<float> wlen(std::cos(ang), std::sin(ang));

            for (int i = 0; i < n; i += len) {
                std::complex<float> w(1.0f, 0.0f);
                for (int j = 0; j < len / 2; j++) {
                    std::complex<float> u = a[i + j];
                    std::complex<float> v = a[i + j + len / 2] * w;
                    a[i + j] = u + v;
                    a[i + j + len / 2] = u - v;
                    w *= wlen;
                }
            }
        }
    }
};
