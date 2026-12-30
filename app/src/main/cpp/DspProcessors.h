#pragma once

#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <vector>

namespace mixdeck {

constexpr float kPi = 3.14159265358979323846f;
constexpr float kMinDb = -60.0f;

inline float clampFloat(float v, float lo, float hi) {
    return std::max(lo, std::min(hi, v));
}

inline float sanitizeSample(float v) {
    return std::isfinite(v) ? v : 0.0f;
}

inline float dbToLinear(float db) {
    if (db <= kMinDb) return 0.0f;
    return std::pow(10.0f, db / 20.0f);
}

inline float linearToDb(float lin) {
    float a = std::fabs(lin);
    if (a < 1e-6f) return kMinDb;
    float db = 20.0f * std::log10(a);
    return std::max(kMinDb, db);
}

inline int32_t computeTargetBufferFrames(
    int32_t burst, int32_t cap, int32_t profile, bool btMode) {
    const int32_t safeBurst = std::max(32, burst);
    const int32_t safeCap = std::max(safeBurst, cap);
    int32_t desired = safeBurst * 2;
    switch (profile) {
        case 1: desired = safeBurst; break;        // Ultra 1x
        case 2: desired = safeBurst * 2; break;    // Low 2x
        case 3: desired = safeBurst * 3; break;    // Balanced 3x
        case 4: desired = safeBurst * 4; break;    // Safe 4x
        default:                                   // Auto (0)
            if (btMode) {
                desired = (safeBurst >= 960) ? (safeBurst * 2) : std::max(safeBurst * 3, 512);
            } else {
                desired = (safeBurst >= 256) ? safeBurst : std::max(safeBurst * 2, 128);
            }
            break;
    }
    return std::max(safeBurst, std::min(safeCap, desired));
}

inline void applyMicContinuity(
    float* buf,
    int32_t numFrames,
    int32_t framesRead,
    bool spliceFromPrev,
    float& lastSample) {
    if (!buf || numFrames <= 0) return;
    int32_t valid = std::max(0, std::min(framesRead, numFrames));
    for (int32_t i = 0; i < valid; ++i) {
        buf[i] = sanitizeSample(buf[i]);
    }
    if (spliceFromPrev && valid > 0) {
        int32_t fade = std::min(valid, 32);
        for (int32_t i = 0; i < fade; ++i) {
            float t = static_cast<float>(i + 1) / static_cast<float>(fade);
            buf[i] = lastSample * (1.0f - t) + buf[i] * t;
        }
    }
    if (valid < numFrames) {
        float hold = (valid > 0) ? buf[valid - 1] : lastSample;
        for (int32_t i = valid; i < numFrames; ++i) {
            hold *= 0.90f;
            buf[i] = hold;
        }
    }
    lastSample = sanitizeSample(buf[numFrames - 1]);
}

/**
 * Stereo Biquad filter using RBJ Audio EQ Cookbook coefficients.
 */
class StereoBiquad {
public:
    enum class Type {
        HighPass,
        LowPass,
        BandPass,
        LowShelf,
        Peaking,
        HighShelf
    };

    void setParams(Type type, float sampleRate, float freqHz, float q, float gainDb) {
        float fs = std::max(8000.0f, sampleRate);
        float fc = clampFloat(freqHz, 20.0f, fs * 0.45f);
        float safeQ = std::max(0.1f, q);
        float w0 = 2.0f * kPi * fc / fs;
        float cosW0 = std::cos(w0);
        float sinW0 = std::sin(w0);
        float alpha = sinW0 / (2.0f * safeQ);
        float A = std::pow(10.0f, gainDb / 40.0f);

        double b0 = 1.0, b1 = 0.0, b2 = 0.0;
        double a0 = 1.0, a1 = 0.0, a2 = 0.0;

        switch (type) {
            case Type::HighPass: {
                b0 = (1.0 + cosW0) * 0.5;
                b1 = -(1.0 + cosW0);
                b2 = (1.0 + cosW0) * 0.5;
                a0 = 1.0 + alpha;
                a1 = -2.0 * cosW0;
                a2 = 1.0 - alpha;
                break;
            }
            case Type::LowPass: {
                b0 = (1.0 - cosW0) * 0.5;
                b1 = 1.0 - cosW0;
                b2 = (1.0 - cosW0) * 0.5;
                a0 = 1.0 + alpha;
                a1 = -2.0 * cosW0;
                a2 = 1.0 - alpha;
                break;
            }
            case Type::BandPass: {
                b0 = alpha;
                b1 = 0.0;
                b2 = -alpha;
                a0 = 1.0 + alpha;
                a1 = -2.0 * cosW0;
                a2 = 1.0 - alpha;
                break;
            }
            case Type::LowShelf: {
                double sqrtA = std::sqrt(static_cast<double>(A));
                double twoSqrtAAlpha = 2.0 * sqrtA * alpha;
                b0 = A * ((A + 1.0) - (A - 1.0) * cosW0 + twoSqrtAAlpha);
                b1 = 2.0 * A * ((A - 1.0) - (A + 1.0) * cosW0);
                b2 = A * ((A + 1.0) - (A - 1.0) * cosW0 - twoSqrtAAlpha);
                a0 = (A + 1.0) + (A - 1.0) * cosW0 + twoSqrtAAlpha;
                a1 = -2.0 * ((A - 1.0) + (A + 1.0) * cosW0);
                a2 = (A + 1.0) + (A - 1.0) * cosW0 - twoSqrtAAlpha;
                break;
            }
            case Type::Peaking: {
                b0 = 1.0 + alpha * A;
                b1 = -2.0 * cosW0;
                b2 = 1.0 - alpha * A;
                a0 = 1.0 + alpha / A;
                a1 = -2.0 * cosW0;
                a2 = 1.0 - alpha / A;
                break;
            }
            case Type::HighShelf: {
                double sqrtA = std::sqrt(static_cast<double>(A));
                double twoSqrtAAlpha = 2.0 * sqrtA * alpha;
                b0 = A * ((A + 1.0) + (A - 1.0) * cosW0 + twoSqrtAAlpha);
                b1 = -2.0 * A * ((A - 1.0) + (A + 1.0) * cosW0);
                b2 = A * ((A + 1.0) + (A - 1.0) * cosW0 - twoSqrtAAlpha);
                a0 = (A + 1.0) - (A - 1.0) * cosW0 + twoSqrtAAlpha;
                a1 = 2.0 * ((A - 1.0) - (A + 1.0) * cosW0);
                a2 = (A + 1.0) - (A - 1.0) * cosW0 - twoSqrtAAlpha;
                break;
            }
        }

        if (std::fabs(a0) < 1e-12) a0 = 1.0;
        b0_ = static_cast<float>(b0 / a0);
        b1_ = static_cast<float>(b1 / a0);
        b2_ = static_cast<float>(b2 / a0);
        a1_ = static_cast<float>(a1 / a0);
        a2_ = static_cast<float>(a2 / a0);
    }

    void reset() {
        z1L_ = z2L_ = z1R_ = z2R_ = 0.0f;
    }

    inline void processSample(float& l, float& r) {
        float yL = b0_ * l + z1L_;
        z1L_ = b1_ * l - a1_ * yL + z2L_;
        z2L_ = b2_ * l - a2_ * yL;

        float yR = b0_ * r + z1R_;
        z1R_ = b1_ * r - a1_ * yR + z2R_;
        z2R_ = b2_ * r - a2_ * yR;

        l = sanitizeSample(yL);
        r = sanitizeSample(yR);
    }

private:
    float b0_ = 1.0f, b1_ = 0.0f, b2_ = 0.0f;
    float a1_ = 0.0f, a2_ = 0.0f;
    float z1L_ = 0.0f, z2L_ = 0.0f;
    float z1R_ = 0.0f, z2R_ = 0.0f;
};

/**
 * Channel EQ: Lock-free atomic HPF + LPF + 3-Band Parametric EQ (Low 100Hz, Mid 1000Hz, High 8000Hz).
 */
class ChannelEq {
public:
    void prepare(float sampleRate) {
        sampleRate_ = std::max(8000.0f, sampleRate);
        updateFilterCoeffs();
        updateEqCoeffs();
        filterDirty_.store(false);
        eqDirty_.store(false);
        reset();
    }

    void reset() {
        hpf_.reset();
        lpf_.reset();
        low_.reset();
        mid_.reset();
        high_.reset();
    }

    void setFilter(bool hpfEnabled, float hpfFreq, bool lpfEnabled, float lpfFreq) {
        hpfEnabled_.store(hpfEnabled);
        hpfFreq_.store(clampFloat(hpfFreq, 20.0f, 500.0f));
        lpfEnabled_.store(lpfEnabled);
        lpfFreq_.store(clampFloat(lpfFreq, 2000.0f, 20000.0f));
        filterDirty_.store(true);
    }

    void setEq(bool enabled, float lowDb, float midDb, float highDb) {
        eqEnabled_.store(enabled);
        lowDb_.store(clampFloat(lowDb, -12.0f, 12.0f));
        midDb_.store(clampFloat(midDb, -12.0f, 12.0f));
        highDb_.store(clampFloat(highDb, -12.0f, 12.0f));
        eqDirty_.store(true);
    }

    inline void processStereo(float* interleaved, int32_t numFrames) {
        if (filterDirty_.exchange(false)) {
            updateFilterCoeffs();
        }
        if (eqDirty_.exchange(false)) {
            updateEqCoeffs();
        }

        const bool hpfOn = hpfEnabled_.load();
        const bool lpfOn = lpfEnabled_.load();
        const bool eqOn = eqEnabled_.load();
        const bool lowActive = eqOn && std::fabs(lowDb_.load()) > 0.05f;
        const bool midActive = eqOn && std::fabs(midDb_.load()) > 0.05f;
        const bool highActive = eqOn && std::fabs(highDb_.load()) > 0.05f;

        if (!hpfOn && !lpfOn && !lowActive && !midActive && !highActive) return;

        for (int32_t i = 0; i < numFrames; ++i) {
            float l = interleaved[i * 2];
            float r = interleaved[i * 2 + 1];
            if (hpfOn) hpf_.processSample(l, r);
            if (lpfOn) lpf_.processSample(l, r);
            if (lowActive) low_.processSample(l, r);
            if (midActive) mid_.processSample(l, r);
            if (highActive) high_.processSample(l, r);
            interleaved[i * 2] = l;
            interleaved[i * 2 + 1] = r;
        }
    }

private:
    void updateFilterCoeffs() {
        hpf_.setParams(StereoBiquad::Type::HighPass, sampleRate_, hpfFreq_.load(), 0.707f, 0.0f);
        lpf_.setParams(StereoBiquad::Type::LowPass, sampleRate_, lpfFreq_.load(), 0.707f, 0.0f);
    }

    void updateEqCoeffs() {
        low_.setParams(StereoBiquad::Type::LowShelf, sampleRate_, 100.0f, 0.707f, lowDb_.load());
        mid_.setParams(StereoBiquad::Type::Peaking, sampleRate_, 1000.0f, 0.9f, midDb_.load());
        high_.setParams(StereoBiquad::Type::HighShelf, sampleRate_, 8000.0f, 0.707f, highDb_.load());
    }

    float sampleRate_ = 48000.0f;
    std::atomic<bool> hpfEnabled_{false};
    std::atomic<float> hpfFreq_{80.0f};
    std::atomic<bool> lpfEnabled_{false};
    std::atomic<float> lpfFreq_{16000.0f};
    std::atomic<bool> eqEnabled_{true};
    std::atomic<float> lowDb_{0.0f};
    std::atomic<float> midDb_{0.0f};
    std::atomic<float> highDb_{0.0f};
    std::atomic<bool> filterDirty_{true};
    std::atomic<bool> eqDirty_{true};

    StereoBiquad hpf_, lpf_, low_, mid_, high_;
};

/**
 * Real-time Noise Gate with 4dB hysteresis, 45ms hold, and -36dB natural soft floor.
 */
class NoiseGate {
public:
    static constexpr float kSoftFloorGain = 0.01585f; // -36 dB natural room floor

    void prepare(float sampleRate) {
        sampleRate_ = std::max(8000.0f, sampleRate);
        attackCoeff_ = std::exp(-1.0f / (0.002f * sampleRate_));
        releaseCoeff_ = std::exp(-1.0f / (0.085f * sampleRate_));
        holdSamples_ = static_cast<int32_t>(0.045f * sampleRate_);
        gain_ = 1.0f;
        holdCounter_ = 0;
        gateOpen_ = false;
    }

    void setParams(bool enabled, float thresholdDb) {
        enabled_.store(enabled);
        thresholdDb_.store(clampFloat(thresholdDb, -60.0f, 0.0f));
    }

    inline void processStereo(float* interleaved, int32_t numFrames) {
        if (!enabled_.load()) {
            gain_ = 1.0f;
            gateOpen_ = false;
            return;
        }
        const float tDb = thresholdDb_.load();
        const float openThresh = dbToLinear(tDb);
        const float closeThresh = dbToLinear(clampFloat(tDb - 4.0f, -64.0f, 0.0f));

        for (int32_t i = 0; i < numFrames; ++i) {
            float l = interleaved[i * 2];
            float r = interleaved[i * 2 + 1];
            float level = std::max(std::fabs(l), std::fabs(r));

            if (level >= openThresh) {
                gateOpen_ = true;
                holdCounter_ = holdSamples_;
            } else if (gateOpen_) {
                if (level >= closeThresh) {
                    holdCounter_ = holdSamples_;
                } else if (holdCounter_ > 0) {
                    --holdCounter_;
                } else {
                    gateOpen_ = false;
                }
            }

            float target = gateOpen_ ? 1.0f : kSoftFloorGain;
            float coeff = (target > gain_) ? attackCoeff_ : releaseCoeff_;
            gain_ = coeff * gain_ + (1.0f - coeff) * target;

            interleaved[i * 2] = sanitizeSample(l * gain_);
            interleaved[i * 2 + 1] = sanitizeSample(r * gain_);
        }
    }

private:
    float sampleRate_ = 48000.0f;
    std::atomic<bool> enabled_{false};
    std::atomic<float> thresholdDb_{-42.0f};
    float attackCoeff_ = 0.9f;
    float releaseCoeff_ = 0.999f;
    int32_t holdSamples_ = 2160;
    int32_t holdCounter_ = 0;
    float gain_ = 1.0f;
    bool gateOpen_ = false;
};

/**
 * Feed-forward Stereo RMS/Peak Soft-Knee Compressor (6dB knee) with Makeup Gain and GR telemetry.
 */
class Compressor {
public:
    void prepare(float sampleRate) {
        sampleRate_ = std::max(8000.0f, sampleRate);
        envAttackCoeff_ = std::exp(-1.0f / (0.005f * sampleRate_));
        envReleaseCoeff_ = std::exp(-1.0f / (0.095f * sampleRate_));
        envDb_ = kMinDb;
        lastGainReductionDb_.store(0.0f);
    }

    void setParams(bool enabled, float thresholdDb, float ratio, float makeupDb) {
        enabled_.store(enabled);
        thresholdDb_.store(clampFloat(thresholdDb, -40.0f, 0.0f));
        ratio_.store(clampFloat(ratio, 1.0f, 12.0f));
        makeupDb_.store(clampFloat(makeupDb, 0.0f, 18.0f));
    }

    inline void processStereo(float* interleaved, int32_t numFrames) {
        if (!enabled_.load()) {
            lastGainReductionDb_.store(0.0f);
            return;
        }
        const float thresh = thresholdDb_.load();
        const float ratio = ratio_.load();
        const float makeupLin = dbToLinear(makeupDb_.load());
        constexpr float kKneeHalf = 3.0f; // 6 dB broadcast soft knee
        const float slope = 1.0f - (1.0f / ratio);

        float maxGr = 0.0f;
        for (int32_t i = 0; i < numFrames; ++i) {
            float l = interleaved[i * 2];
            float r = interleaved[i * 2 + 1];
            float peak = std::max(std::fabs(l), std::fabs(r));
            float inDb = linearToDb(peak);

            float coeff = (inDb > envDb_) ? envAttackCoeff_ : envReleaseCoeff_;
            envDb_ = coeff * envDb_ + (1.0f - coeff) * inDb;

            float over = envDb_ - thresh;
            float grDb = 0.0f;
            if (over > -kKneeHalf) {
                if (over < kKneeHalf) {
                    float t = over + kKneeHalf;
                    grDb = slope * (t * t) / (4.0f * kKneeHalf);
                } else {
                    grDb = slope * over;
                }
            }
            if (grDb > maxGr) maxGr = grDb;

            float gain = dbToLinear(-grDb) * makeupLin;
            interleaved[i * 2] = sanitizeSample(l * gain);
            interleaved[i * 2 + 1] = sanitizeSample(r * gain);
        }
        lastGainReductionDb_.store(maxGr);
    }

    float getLastGainReductionDb() const {
        return lastGainReductionDb_.load();
    }

private:
    float sampleRate_ = 48000.0f;
    std::atomic<bool> enabled_{false};
    std::atomic<float> thresholdDb_{-18.0f};
    std::atomic<float> ratio_{3.0f};
    std::atomic<float> makeupDb_{0.0f};
    float envAttackCoeff_ = 0.9f;
    float envReleaseCoeff_ = 0.999f;
    float envDb_ = kMinDb;
    std::atomic<float> lastGainReductionDb_{0.0f};
};

/**
 * Envelope-tracked Master safety limiter targeting -0.5 dBFS with -0.3 dBFS soft ceiling.
 */
class SoftLimiter {
public:
    void prepare(float sampleRate) {
        float sr = std::max(8000.0f, sampleRate);
        attackCoeff_ = std::exp(-1.0f / (0.0005f * sr));
        releaseCoeff_ = std::exp(-1.0f / (0.060f * sr));
        gain_ = 1.0f;
    }

    void processStereo(float* interleaved, int32_t numFrames) {
        constexpr float kTarget = 0.944f;  // -0.5 dBFS smooth envelope knee
        constexpr float kCeiling = 0.966f; // -0.3 dBFS hard safety clip

        for (int32_t i = 0; i < numFrames; ++i) {
            float l = sanitizeSample(interleaved[i * 2]);
            float r = sanitizeSample(interleaved[i * 2 + 1]);
            float peak = std::max(std::fabs(l), std::fabs(r));

            float targetGain = (peak > kTarget) ? (kTarget / peak) : 1.0f;
            float coeff = (targetGain < gain_) ? attackCoeff_ : releaseCoeff_;
            gain_ = coeff * gain_ + (1.0f - coeff) * targetGain;

            float outL = l * gain_;
            float outR = r * gain_;

            auto softClip = [](float x) -> float {
                float ax = std::fabs(x);
                if (ax > kCeiling) {
                    float sign = (x >= 0.0f) ? 1.0f : -1.0f;
                    x = sign * (kCeiling + std::tanh(ax - kCeiling) * (0.994f - kCeiling));
                }
                return clampFloat(x, -0.995f, 0.995f);
            };
            interleaved[i * 2] = softClip(outL);
            interleaved[i * 2 + 1] = softClip(outR);
        }
    }

private:
    float attackCoeff_ = 0.96f;
    float releaseCoeff_ = 0.9996f;
    float gain_ = 1.0f;
};

/**
 * Pre-allocated 4-Mode Studio Stereo Reverb (0=Room, 1=Plate, 2=Hall, 3=Cathedral)
 * with Early Reflections, 8 damped combs, 4 unitary allpasses, wet HPF, and wet-only mode.
 */
class StereoReverb {
public:
    static constexpr int kErBufSize = 4096; // ~85ms @ 48kHz

    void prepare(float sampleRate) {
        sampleRate_ = std::max(8000.0f, sampleRate);
        float maxScale = (sampleRate_ / 44100.0f) * 1.35f;
        const int baseCombLens[8] = {1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617};
        const int baseApLens[4] = {556, 441, 341, 225};
        const int stereoSpread = 23;

        erBufL_.assign(kErBufSize, 0.0f);
        erBufR_.assign(kErBufSize, 0.0f);
        erWriteIdx_ = 0;

        for (int c = 0; c < 8; ++c) {
            int maxLenL = std::max(64, static_cast<int>(baseCombLens[c] * maxScale) + 8);
            int maxLenR = std::max(64, static_cast<int>((baseCombLens[c] + stereoSpread) * maxScale) + 8);
            combBufL_[c].assign(maxLenL, 0.0f);
            combBufR_[c].assign(maxLenR, 0.0f);
            combIdxL_[c] = 0;
            combIdxR_[c] = 0;
            combFilterL_[c] = 0.0f;
            combFilterR_[c] = 0.0f;
        }
        float apScale = sampleRate_ / 44100.0f;
        for (int a = 0; a < 4; ++a) {
            int lenL = std::max(32, static_cast<int>(baseApLens[a] * apScale));
            int lenR = std::max(32, static_cast<int>((baseApLens[a] + stereoSpread) * apScale));
            apBufL_[a].assign(lenL, 0.0f);
            apBufR_[a].assign(lenR, 0.0f);
            apIdxL_[a] = 0;
            apIdxR_[a] = 0;
        }

        wetHpPrevInL_ = wetHpPrevInR_ = 0.0f;
        wetHpOutL_ = wetHpOutR_ = 0.0f;
        applyModeGeometry(mode_.load());
    }

    void setWetOnly(bool wetOnly) {
        wetOnly_ = wetOnly;
    }

    bool isEnabled() const {
        return enabled_.load() && wetMix_.load() > 0.001f;
    }

    void setParams(bool enabled, int mode, float roomSize, float damping, float wetMix) {
        int clampedMode = std::max(0, std::min(3, mode));
        enabled_.store(enabled);
        if (mode_.exchange(clampedMode) != clampedMode) {
            modeDirty_.store(true);
        }
        roomSize_.store(clampFloat(roomSize, 0.05f, 0.96f));
        damping_.store(clampFloat(damping, 0.05f, 0.95f));
        wetMix_.store(clampFloat(wetMix, 0.0f, 1.0f));
    }

    void setParams(bool enabled, float roomSize, float damping, float wetMix) {
        setParams(enabled, 2, roomSize, damping, wetMix);
    }

    inline void processStereo(float* interleaved, int32_t numFrames) {
        if (combBufL_[0].empty() || erBufL_.empty()) return;
        const bool isOn = enabled_.load();
        const float wet = wetMix_.load();
        if (!isOn || wet <= 0.001f) {
            if (wetOnly_) {
                std::fill(interleaved, interleaved + numFrames * 2, 0.0f);
            }
            return;
        }

        if (modeDirty_.exchange(false)) {
            applyModeGeometry(mode_.load());
        }

        const int curMode = mode_.load();
        const float rSize = roomSize_.load();
        const float damp = damping_.load();

        float baseFb = 0.72f;
        float rangeFb = 0.245f;
        float dampScale = 0.55f;
        float erScale = 0.38f;
        float tankScale = 0.26f;
        if (curMode == 0) { // Room: intimate & tight early reflections
            baseFb = 0.65f; rangeFb = 0.25f; dampScale = 0.62f; erScale = 0.48f; tankScale = 0.20f;
        } else if (curMode == 1) { // Plate: dense shimmering vocal sheen
            baseFb = 0.71f; rangeFb = 0.24f; dampScale = 0.38f; erScale = 0.24f; tankScale = 0.30f;
        } else if (curMode == 3) { // Cathedral: lush long airy decay
            baseFb = 0.78f; rangeFb = 0.20f; dampScale = 0.44f; erScale = 0.34f; tankScale = 0.28f;
        }

        const float feedback = std::min(0.974f, baseFb + rSize * rangeFb);
        const float damp1 = damp * dampScale;
        const float damp2 = 1.0f - damp1;
        const float dryGain = std::cos(wet * kPi * 0.5f);
        const float wetGain = std::sin(wet * kPi * 0.5f) * 1.15f;
        const float erGains[6] = {0.42f, -0.34f, 0.27f, -0.22f, 0.17f, -0.13f};

        for (int32_t i = 0; i < numFrames; ++i) {
            float inL = interleaved[i * 2];
            float inR = interleaved[i * 2 + 1];
            float mono = (inL + inR) * 0.5f;

            erBufL_[erWriteIdx_] = sanitizeSample(inL);
            erBufR_[erWriteIdx_] = sanitizeSample(inR);
            float erL = 0.0f;
            float erR = 0.0f;
            for (int t = 0; t < 6; ++t) {
                int rL = (erWriteIdx_ - erTapSamplesL_[t] + kErBufSize) & (kErBufSize - 1);
                int rR = (erWriteIdx_ - erTapSamplesR_[t] + kErBufSize) & (kErBufSize - 1);
                erL += erBufL_[rL] * erGains[t];
                erR += erBufR_[rR] * erGains[t];
            }
            erWriteIdx_ = (erWriteIdx_ + 1) & (kErBufSize - 1);

            float outL = 0.0f;
            float outR = 0.0f;
            for (int c = 0; c < 8; ++c) {
                auto& bL = combBufL_[c];
                int lenL = activeCombLenL_[c];
                int idxL = combIdxL_[c] % lenL;
                float yL = bL[idxL];
                combFilterL_[c] = yL * damp2 + combFilterL_[c] * damp1;
                bL[idxL] = sanitizeSample(mono + combFilterL_[c] * feedback);
                combIdxL_[c] = (idxL + 1) % lenL;
                outL += yL;

                auto& bR = combBufR_[c];
                int lenR = activeCombLenR_[c];
                int idxR = combIdxR_[c] % lenR;
                float yR = bR[idxR];
                combFilterR_[c] = yR * damp2 + combFilterR_[c] * damp1;
                bR[idxR] = sanitizeSample(mono + combFilterR_[c] * feedback);
                combIdxR_[c] = (idxR + 1) % lenR;
                outR += yR;
            }

            for (int a = 0; a < 4; ++a) {
                auto& aL = apBufL_[a];
                int iL = apIdxL_[a];
                float dL = aL[iL];
                float vL = outL + 0.5f * dL;
                outL = dL - 0.5f * vL;
                aL[iL] = sanitizeSample(vL);
                apIdxL_[a] = (iL + 1) % static_cast<int>(aL.size());

                auto& aR = apBufR_[a];
                int iR = apIdxR_[a];
                float dR = aR[iR];
                float vR = outR + 0.5f * dR;
                outR = dR - 0.5f * vR;
                aR[iR] = sanitizeSample(vR);
                apIdxR_[a] = (iR + 1) % static_cast<int>(aR.size());
            }

            float rawWetL = erL * erScale + outL * tankScale;
            float rawWetR = erR * erScale + outR * tankScale;

            float hpL = wetHpAlpha_ * (wetHpOutL_ + rawWetL - wetHpPrevInL_);
            wetHpPrevInL_ = rawWetL;
            wetHpOutL_ = sanitizeSample(hpL);

            float hpR = wetHpAlpha_ * (wetHpOutR_ + rawWetR - wetHpPrevInR_);
            wetHpPrevInR_ = rawWetR;
            wetHpOutR_ = sanitizeSample(hpR);

            float wetL = (std::fabs(hpL) > 1.2f) ? std::tanh(hpL) * 1.2f : hpL;
            float wetR = (std::fabs(hpR) > 1.2f) ? std::tanh(hpR) * 1.2f : hpR;

            if (wetOnly_) {
                interleaved[i * 2] = sanitizeSample(wetL * wet * 1.35f);
                interleaved[i * 2 + 1] = sanitizeSample(wetR * wet * 1.35f);
            } else {
                interleaved[i * 2] = sanitizeSample(inL * dryGain + wetL * wetGain);
                interleaved[i * 2 + 1] = sanitizeSample(inR * dryGain + wetR * wetGain);
            }
        }
    }

private:
    void applyModeGeometry(int mode) {
        const int baseCombLens[8] = {1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617};
        const int stereoSpread = 23;
        float sizeScale = 1.0f;
        float erScaleMs = 1.0f;
        float hpHz = 175.0f;
        if (mode == 0) { // Room
            sizeScale = 0.78f; erScaleMs = 0.72f; hpHz = 220.0f;
        } else if (mode == 1) { // Plate
            sizeScale = 0.92f; erScaleMs = 0.55f; hpHz = 250.0f;
        } else if (mode == 3) { // Cathedral
            sizeScale = 1.28f; erScaleMs = 1.55f; hpHz = 150.0f;
        }
        float scale = (sampleRate_ / 44100.0f) * sizeScale;
        for (int c = 0; c < 8; ++c) {
            int capL = static_cast<int>(combBufL_[c].size());
            int capR = static_cast<int>(combBufR_[c].size());
            activeCombLenL_[c] = std::max(64, std::min(capL, static_cast<int>(baseCombLens[c] * scale)));
            activeCombLenR_[c] = std::max(64, std::min(capR, static_cast<int>((baseCombLens[c] + stereoSpread) * scale)));
            combIdxL_[c] %= activeCombLenL_[c];
            combIdxR_[c] %= activeCombLenR_[c];
        }
        const float erMsL[6] = {3.7f, 7.3f, 11.9f, 16.3f, 21.1f, 26.8f};
        const float erMsR[6] = {4.3f, 8.1f, 12.7f, 17.9f, 22.7f, 28.3f};
        for (int t = 0; t < 6; ++t) {
            erTapSamplesL_[t] = std::max(1, std::min(kErBufSize - 2, static_cast<int>(erMsL[t] * erScaleMs * 0.001f * sampleRate_)));
            erTapSamplesR_[t] = std::max(1, std::min(kErBufSize - 2, static_cast<int>(erMsR[t] * erScaleMs * 0.001f * sampleRate_)));
        }
        wetHpAlpha_ = std::exp(-2.0f * kPi * hpHz / sampleRate_);
    }

    float sampleRate_ = 48000.0f;
    std::atomic<bool> enabled_{false};
    std::atomic<int> mode_{2};
    std::atomic<bool> modeDirty_{false};
    bool wetOnly_ = false;
    std::atomic<float> roomSize_{0.68f};
    std::atomic<float> damping_{0.35f};
    std::atomic<float> wetMix_{0.36f};

    std::vector<float> erBufL_, erBufR_;
    std::array<int, 6> erTapSamplesL_{}, erTapSamplesR_{};
    int erWriteIdx_ = 0;

    float wetHpAlpha_ = 0.976f;
    float wetHpPrevInL_ = 0.0f, wetHpPrevInR_ = 0.0f;
    float wetHpOutL_ = 0.0f, wetHpOutR_ = 0.0f;

    std::array<std::vector<float>, 8> combBufL_, combBufR_;
    std::array<int, 8> activeCombLenL_{}, activeCombLenR_{};
    std::array<int, 8> combIdxL_{}, combIdxR_{};
    std::array<float, 8> combFilterL_{}, combFilterR_{};

    std::array<std::vector<float>, 4> apBufL_, apBufR_;
    std::array<int, 4> apIdxL_{}, apIdxR_{};
};

/**
 * Pre-allocated Stereo Delay with fractional delay smoothing, warm 250Hz-4.5kHz feedback shaping,
 * optional Ping-Pong cross-feedback, and wet-only FX Bus mode.
 */
class StereoDelay {
public:
    static constexpr int kMaxDelaySamples = 96000;

    void prepare(float sampleRate) {
        sampleRate_ = std::max(8000.0f, sampleRate);
        bufL_.assign(kMaxDelaySamples, 0.0f);
        bufR_.assign(kMaxDelaySamples, 0.0f);
        writeIdx_ = 0;
        smoothedDelaySamples_ = clampFloat((timeMs_.load() * 0.001f) * sampleRate_, 1.0f, static_cast<float>(kMaxDelaySamples - 4));
        delaySmoothCoeff_ = std::exp(-1.0f / (0.025f * sampleRate_));
        snapDelayRequested_.store(false);
        fbLpAlpha_ = 1.0f - std::exp(-2.0f * kPi * 4500.0f / sampleRate_);
        fbHpAlpha_ = std::exp(-2.0f * kPi * 250.0f / sampleRate_);
        fbLpL_ = fbLpR_ = 0.0f;
        fbHpPrevL_ = fbHpPrevR_ = fbHpOutL_ = fbHpOutR_ = 0.0f;
    }

    void setWetOnly(bool wetOnly) {
        wetOnly_ = wetOnly;
    }

    bool isEnabled() const {
        return enabled_.load() && wetMix_.load() > 0.001f;
    }

    void setParams(bool enabled, float timeMs, float feedback, bool pingPong, float wetMix) {
        bool wasEnabled = enabled_.exchange(enabled);
        timeMs_.store(clampFloat(timeMs, 30.0f, 1000.0f));
        feedback_.store(clampFloat(feedback, 0.0f, 0.85f));
        pingPong_.store(pingPong);
        wetMix_.store(clampFloat(wetMix, 0.0f, 1.0f));
        if (!wasEnabled && enabled) {
            snapDelayRequested_.store(true);
        }
    }

    inline void processStereo(float* interleaved, int32_t numFrames) {
        if (bufL_.empty()) return;
        const float wet = wetMix_.load();
        if (!enabled_.load() || wet <= 0.001f) {
            if (wetOnly_) {
                std::fill(interleaved, interleaved + numFrames * 2, 0.0f);
            }
            return;
        }

        const float targetDelaySamples = clampFloat((timeMs_.load() * 0.001f) * sampleRate_, 1.0f, static_cast<float>(kMaxDelaySamples - 4));
        if (snapDelayRequested_.exchange(false)) {
            smoothedDelaySamples_ = targetDelaySamples;
        }
        const float fb = feedback_.load();
        const bool pp = pingPong_.load();

        for (int32_t i = 0; i < numFrames; ++i) {
            smoothedDelaySamples_ = delaySmoothCoeff_ * smoothedDelaySamples_ + (1.0f - delaySmoothCoeff_) * targetDelaySamples;
            float readPos = static_cast<float>(writeIdx_) - smoothedDelaySamples_;
            while (readPos < 0.0f) readPos += kMaxDelaySamples;

            int i0 = static_cast<int>(readPos) % kMaxDelaySamples;
            int i1 = (i0 + 1) % kMaxDelaySamples;
            float frac = readPos - static_cast<float>(static_cast<int>(readPos));

            float dL = bufL_[i0] + (bufL_[i1] - bufL_[i0]) * frac;
            float dR = bufR_[i0] + (bufR_[i1] - bufR_[i0]) * frac;

            // Warm feedback loop: 4.5kHz LPF + 250Hz HPF stops harsh sibilant buildup
            fbLpL_ += fbLpAlpha_ * (dL - fbLpL_);
            fbLpR_ += fbLpAlpha_ * (dR - fbLpR_);
            float shapedL = fbHpAlpha_ * (fbHpOutL_ + fbLpL_ - fbHpPrevL_);
            fbHpPrevL_ = fbLpL_;
            fbHpOutL_ = sanitizeSample(shapedL);
            float shapedR = fbHpAlpha_ * (fbHpOutR_ + fbLpR_ - fbHpPrevR_);
            fbHpPrevR_ = fbLpR_;
            fbHpOutR_ = sanitizeSample(shapedR);

            float inL = interleaved[i * 2];
            float inR = interleaved[i * 2 + 1];

            if (pp) {
                bufL_[writeIdx_] = sanitizeSample(inL + shapedR * fb);
                bufR_[writeIdx_] = sanitizeSample(shapedL * fb);
            } else {
                bufL_[writeIdx_] = sanitizeSample(inL + shapedL * fb);
                bufR_[writeIdx_] = sanitizeSample(inR + shapedR * fb);
            }

            if (wetOnly_) {
                interleaved[i * 2] = sanitizeSample(dL * wet);
                interleaved[i * 2 + 1] = sanitizeSample(dR * wet);
            } else {
                interleaved[i * 2] = sanitizeSample(inL + dL * wet);
                interleaved[i * 2 + 1] = sanitizeSample(inR + dR * wet);
            }

            writeIdx_ = (writeIdx_ + 1) % kMaxDelaySamples;
        }
    }

private:
    float sampleRate_ = 48000.0f;
    std::atomic<bool> enabled_{false};
    bool wetOnly_ = false;
    std::atomic<float> timeMs_{280.0f};
    std::atomic<float> feedback_{0.35f};
    std::atomic<bool> pingPong_{true};
    std::atomic<float> wetMix_{0.25f};

    std::vector<float> bufL_, bufR_;
    int writeIdx_ = 0;
    float smoothedDelaySamples_ = 13440.0f;
    float delaySmoothCoeff_ = 0.999f;
    std::atomic<bool> snapDelayRequested_{false};
    float fbLpAlpha_ = 0.45f, fbHpAlpha_ = 0.968f;
    float fbLpL_ = 0.0f, fbLpR_ = 0.0f;
    float fbHpPrevL_ = 0.0f, fbHpPrevR_ = 0.0f;
    float fbHpOutL_ = 0.0f, fbHpOutR_ = 0.0f;
};

/**
 * Atomic stereo meter tracking Peak, RMS, Peak Hold, and Clip latch.
 */
class ChannelMeter {
public:
    void prepare(float sampleRate) {
        sampleRate_ = std::max(8000.0f, sampleRate);
        holdLimitSamples_ = static_cast<int32_t>(1.5f * sampleRate_);
        rmsAlpha_ = 1.0f - std::exp(-1.0f / (0.050f * sampleRate_));
        holdDecayPerSample_ = 1.0f - std::exp(-1.0f / (0.400f * sampleRate_));
        reset();
    }

    void reset() {
        peakL_.store(0.0f);
        peakR_.store(0.0f);
        rmsL_.store(0.0f);
        rmsR_.store(0.0f);
        holdL_.store(0.0f);
        holdR_.store(0.0f);
        clip_.store(false);
        rmsSqL_ = rmsSqR_ = 0.0f;
        holdCounterL_ = holdCounterR_ = 0;
        heldL_ = heldR_ = 0.0f;
    }

    void resetClipAndHold() {
        clip_.store(false);
        heldL_ = heldR_ = 0.0f;
        holdL_.store(0.0f);
        holdR_.store(0.0f);
    }

    inline void processStereo(const float* interleaved, int32_t numFrames) {
        float blockPeakL = 0.0f;
        float blockPeakR = 0.0f;
        bool clipped = false;

        for (int32_t i = 0; i < numFrames; ++i) {
            float al = std::fabs(sanitizeSample(interleaved[i * 2]));
            float ar = std::fabs(sanitizeSample(interleaved[i * 2 + 1]));

            if (al > blockPeakL) blockPeakL = al;
            if (ar > blockPeakR) blockPeakR = ar;
            if (al >= 0.995f || ar >= 0.995f) clipped = true;

            rmsSqL_ += rmsAlpha_ * (al * al - rmsSqL_);
            rmsSqR_ += rmsAlpha_ * (ar * ar - rmsSqR_);

            if (al >= heldL_) {
                heldL_ = al;
                holdCounterL_ = holdLimitSamples_;
            } else if (holdCounterL_ > 0) {
                --holdCounterL_;
            } else {
                heldL_ = std::max(al, heldL_ * (1.0f - holdDecayPerSample_));
            }

            if (ar >= heldR_) {
                heldR_ = ar;
                holdCounterR_ = holdLimitSamples_;
            } else if (holdCounterR_ > 0) {
                --holdCounterR_;
            } else {
                heldR_ = std::max(ar, heldR_ * (1.0f - holdDecayPerSample_));
            }
        }

        // Smooth decay on instantaneous peak readout between UI polls
        float prevL = peakL_.load() * 0.72f;
        float prevR = peakR_.load() * 0.72f;
        peakL_.store(std::max(blockPeakL, prevL));
        peakR_.store(std::max(blockPeakR, prevR));
        rmsL_.store(std::sqrt(std::max(0.0f, rmsSqL_)));
        rmsR_.store(std::sqrt(std::max(0.0f, rmsSqR_)));
        holdL_.store(heldL_);
        holdR_.store(heldR_);
        if (clipped) clip_.store(true);
    }

    float getPeakL() const { return peakL_.load(); }
    float getPeakR() const { return peakR_.load(); }
    float getRmsL() const { return rmsL_.load(); }
    float getRmsR() const { return rmsR_.load(); }
    float getHoldL() const { return holdL_.load(); }
    float getHoldR() const { return holdR_.load(); }
    bool isClipped() const { return clip_.load(); }

private:
    float sampleRate_ = 48000.0f;
    int32_t holdLimitSamples_ = 72000;
    float rmsAlpha_ = 0.001f;
    float holdDecayPerSample_ = 0.0001f;
    float rmsSqL_ = 0.0f, rmsSqR_ = 0.0f;
    float heldL_ = 0.0f, heldR_ = 0.0f;
    int32_t holdCounterL_ = 0, holdCounterR_ = 0;

    std::atomic<float> peakL_{0.0f}, peakR_{0.0f};
    std::atomic<float> rmsL_{0.0f}, rmsR_{0.0f};
    std::atomic<float> holdL_{0.0f}, holdR_{0.0f};
    std::atomic<bool> clip_{false};
};

/**
 * Zero-latency 6-band adaptive Voice Denoiser with 1.5s room-noise Learn profiler.
 * Zero allocations inside processStereo().
 */
class VoiceDenoiser {
public:
    static constexpr int kNumBands = 6;

    void prepare(float sampleRate) {
        sampleRate_ = std::max(8000.0f, sampleRate);
        const float freqs[kNumBands] = {120.0f, 300.0f, 700.0f, 1600.0f, 3800.0f, 7500.0f};
        for (int b = 0; b < kNumBands; ++b) {
            bands_[b].setParams(StereoBiquad::Type::BandPass, sampleRate_, freqs[b], 1.0f, 0.0f);
            bands_[b].reset();
            bandEnv_[b] = 0.0f;
            bandGain_[b] = 1.0f;
            noiseFloor_[b] = 0.004f;
            learnSumSq_[b] = 0.0;
        }
        envAttack_ = std::exp(-1.0f / (0.002f * sampleRate_));
        envRelease_ = std::exp(-1.0f / (0.045f * sampleRate_));
        gainOpenCoeff_ = std::exp(-1.0f / (0.003f * sampleRate_));
        gainCloseCoeff_ = std::exp(-1.0f / (0.065f * sampleRate_));
        floorTrackCoeff_ = std::exp(-1.0f / (1.8f * sampleRate_));
        floorRiseCoeff_ = std::exp(-1.0f / (1.5f * sampleRate_));
        learnTotalSamples_ = std::max(1, static_cast<int32_t>(1.5f * sampleRate_));
        learning_ = false;
        hasLearnedFloor_ = false;
        learnSamplesLeft_ = 0;
        learnProgress_.store(-1.0f);
    }

    void setParams(bool enabled, float amount, float rangeDb) {
        enabled_.store(enabled);
        amount_.store(clampFloat(amount, 0.0f, 1.0f));
        rangeDb_.store(clampFloat(rangeDb, -40.0f, -6.0f));
    }

    void startLearn() {
        learnRequest_.store(true);
    }

    float getLearnProgress() const {
        return learnProgress_.load();
    }

    inline void processStereo(float* interleaved, int32_t numFrames) {
        if (learnRequest_.exchange(false)) {
            learning_ = true;
            learnSamplesLeft_ = learnTotalSamples_;
            for (int b = 0; b < kNumBands; ++b) learnSumSq_[b] = 0.0;
            learnProgress_.store(0.0f);
        }

        const bool isOn = enabled_.load();
        if (!isOn && !learning_) {
            return;
        }

        const float amt = amount_.load();
        const float rDb = rangeDb_.load();
        const float minGain = dbToLinear(rDb * amt);

        for (int32_t i = 0; i < numFrames; ++i) {
            float inL = sanitizeSample(interleaved[i * 2]);
            float inR = sanitizeSample(interleaved[i * 2 + 1]);

            float sumRawL = 0.0f;
            float sumRawR = 0.0f;
            float sumWetL = 0.0f;
            float sumWetR = 0.0f;
            float gainSum = 0.0f;

            for (int b = 0; b < kNumBands; ++b) {
                float bL = inL;
                float bR = inR;
                bands_[b].processSample(bL, bR);

                if (learning_) {
                    learnSumSq_[b] += 0.5 * (static_cast<double>(bL) * bL + static_cast<double>(bR) * bR);
                }

                float level = std::max(std::fabs(bL), std::fabs(bR));
                float eCoeff = (level > bandEnv_[b]) ? envAttack_ : envRelease_;
                bandEnv_[b] = eCoeff * bandEnv_[b] + (1.0f - eCoeff) * level;

                if (isOn && !learning_) {
                    if (bandEnv_[b] > 1e-6f && bandEnv_[b] < noiseFloor_[b] * 1.15f) {
                        noiseFloor_[b] = floorTrackCoeff_ * noiseFloor_[b] + (1.0f - floorTrackCoeff_) * bandEnv_[b];
                    } else if (!hasLearnedFloor_ && bandEnv_[b] > noiseFloor_[b] && bandEnv_[b] < 0.06f) {
                        // Gently adapt floor upward before user presses Learn for louder room fans/AC
                        noiseFloor_[b] = std::min(0.06f, floorRiseCoeff_ * noiseFloor_[b] + (1.0f - floorRiseCoeff_) * bandEnv_[b]);
                    }
                    float thresh = std::max(1e-5f, noiseFloor_[b]) * (1.35f + amt * 1.65f);
                    float upper = thresh * 2.4f;
                    float target = 1.0f;
                    if (bandEnv_[b] <= thresh) {
                        target = minGain;
                    } else if (bandEnv_[b] < upper) {
                        float t = (bandEnv_[b] - thresh) / std::max(1e-6f, upper - thresh);
                        target = minGain + t * (1.0f - minGain);
                    }
                    float gCoeff = (target > bandGain_[b]) ? gainOpenCoeff_ : gainCloseCoeff_;
                    bandGain_[b] = gCoeff * bandGain_[b] + (1.0f - gCoeff) * target;

                    sumRawL += bL;
                    sumRawR += bR;
                    sumWetL += bL * bandGain_[b];
                    sumWetR += bR * bandGain_[b];
                    gainSum += bandGain_[b];
                }
            }

            if (learning_) {
                --learnSamplesLeft_;
                if (learnSamplesLeft_ <= 0) {
                    for (int b = 0; b < kNumBands; ++b) {
                        float rms = static_cast<float>(std::sqrt(learnSumSq_[b] / learnTotalSamples_));
                        noiseFloor_[b] = std::max(1e-5f, rms);
                    }
                    learning_ = false;
                    hasLearnedFloor_ = true;
                    learnProgress_.store(2.0f);
                } else {
                    float prog = 1.0f - (static_cast<float>(learnSamplesLeft_) / learnTotalSamples_);
                    learnProgress_.store(clampFloat(prog, 0.0f, 0.99f));
                }
            }

            if (isOn && !learning_) {
                float avgGain = gainSum / static_cast<float>(kNumBands);
                float finalL = sumWetL + (inL - sumRawL) * avgGain;
                float finalR = sumWetR + (inR - sumRawR) * avgGain;
                interleaved[i * 2] = sanitizeSample(finalL);
                interleaved[i * 2 + 1] = sanitizeSample(finalR);
            }
        }
    }

private:
    float sampleRate_ = 48000.0f;
    std::atomic<bool> enabled_{false};
    std::atomic<float> amount_{0.65f};
    std::atomic<float> rangeDb_{-24.0f};

    std::array<StereoBiquad, kNumBands> bands_;
    std::array<float, kNumBands> bandEnv_{};
    std::array<float, kNumBands> bandGain_{};
    std::array<float, kNumBands> noiseFloor_{};
    std::array<double, kNumBands> learnSumSq_{};

    float envAttack_ = 0.9f, envRelease_ = 0.999f;
    float gainOpenCoeff_ = 0.9f, gainCloseCoeff_ = 0.999f;
    float floorTrackCoeff_ = 0.9999f;
    float floorRiseCoeff_ = 0.99999f;

    bool learning_ = false;
    bool hasLearnedFloor_ = false;
    int32_t learnTotalSamples_ = 72000;
    int32_t learnSamplesLeft_ = 0;
    std::atomic<bool> learnRequest_{false};
    std::atomic<float> learnProgress_{-1.0f};
};

/**
 * Lock-free SPSC ring buffer bridging Android AudioPlaybackCapture thread -> Oboe audio thread
 * with active lag clamping (max ~42ms backlog) so captured YouTube audio stays synced to video.
 */
class AppCaptureRingBuffer {
public:
    static constexpr size_t kCapacity = 32768; // power of 2 (~340ms stereo @ 48kHz)
    static constexpr size_t kMask = kCapacity - 1;

    void clear() {
        readPos_.store(0, std::memory_order_relaxed);
        writePos_.store(0, std::memory_order_relaxed);
        framesSinceWrite_.store(48000, std::memory_order_relaxed);
    }

    void push(const float* data, size_t count) {
        if (!data || count == 0) return;
        size_t w = writePos_.load(std::memory_order_relaxed);
        size_t r = readPos_.load(std::memory_order_acquire);
        size_t freeSpace = (kCapacity - 1) - (w - r);
        size_t toWrite = std::min(count, freeSpace);
        for (size_t i = 0; i < toWrite; ++i) {
            buffer_[(w + i) & kMask] = sanitizeSample(data[i]);
        }
        writePos_.store(w + toWrite, std::memory_order_release);
        if (toWrite > 0) {
            framesSinceWrite_.store(0, std::memory_order_relaxed);
        }
    }

    void pop(float* out, size_t count) {
        size_t w = writePos_.load(std::memory_order_acquire);
        size_t r = readPos_.load(std::memory_order_relaxed);
        size_t avail = w - r;
        const size_t maxBacklog = std::max<size_t>(count * 2, 1536); // ~16ms stereo @ 48kHz
        const size_t keepFresh = std::max<size_t>(count, 768);       // ~8ms stereo @ 48kHz
        if (avail > maxBacklog) {
            r = w - keepFresh;
            avail = keepFresh;
        }
        size_t toRead = std::min(count, avail);
        for (size_t i = 0; i < toRead; ++i) {
            out[i] = buffer_[(r + i) & kMask];
        }
        for (size_t i = toRead; i < count; ++i) {
            out[i] = 0.0f;
        }
        readPos_.store(r + toRead, std::memory_order_release);
        if (toRead > 0) {
            framesSinceWrite_.store(0, std::memory_order_relaxed);
        } else {
            int32_t prev = framesSinceWrite_.load(std::memory_order_relaxed);
            if (prev < 48000) {
                framesSinceWrite_.store(prev + static_cast<int32_t>(count / 2), std::memory_order_relaxed);
            }
        }
    }

    bool isActive() const {
        return framesSinceWrite_.load(std::memory_order_relaxed) < 24000;
    }

private:
    std::array<float, kCapacity> buffer_{};
    std::atomic<size_t> writePos_{0};
    std::atomic<size_t> readPos_{0};
    std::atomic<int32_t> framesSinceWrite_{48000};
};

} // namespace mixdeck
