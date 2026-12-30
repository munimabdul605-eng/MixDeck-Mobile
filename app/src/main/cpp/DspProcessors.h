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
 * Channel EQ: HPF + LPF + 3-Band Parametric EQ (Low 100Hz, Mid 1000Hz, High 8000Hz).
 */
class ChannelEq {
public:
    void prepare(float sampleRate) {
        sampleRate_ = std::max(8000.0f, sampleRate);
        updateCoeffs();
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
        hpfEnabled_ = hpfEnabled;
        hpfFreq_ = clampFloat(hpfFreq, 20.0f, 500.0f);
        lpfEnabled_ = lpfEnabled;
        lpfFreq_ = clampFloat(lpfFreq, 2000.0f, 20000.0f);
        updateFilterCoeffs();
    }

    void setEq(bool enabled, float lowDb, float midDb, float highDb) {
        eqEnabled_ = enabled;
        lowDb_ = clampFloat(lowDb, -12.0f, 12.0f);
        midDb_ = clampFloat(midDb, -12.0f, 12.0f);
        highDb_ = clampFloat(highDb, -12.0f, 12.0f);
        updateEqCoeffs();
    }

    inline void processStereo(float* interleaved, int32_t numFrames) {
        for (int32_t i = 0; i < numFrames; ++i) {
            float l = interleaved[i * 2];
            float r = interleaved[i * 2 + 1];
            if (hpfEnabled_) hpf_.processSample(l, r);
            if (lpfEnabled_) lpf_.processSample(l, r);
            if (eqEnabled_) {
                if (std::fabs(lowDb_) > 0.05f) low_.processSample(l, r);
                if (std::fabs(midDb_) > 0.05f) mid_.processSample(l, r);
                if (std::fabs(highDb_) > 0.05f) high_.processSample(l, r);
            }
            interleaved[i * 2] = l;
            interleaved[i * 2 + 1] = r;
        }
    }

private:
    void updateCoeffs() {
        updateFilterCoeffs();
        updateEqCoeffs();
    }

    void updateFilterCoeffs() {
        hpf_.setParams(StereoBiquad::Type::HighPass, sampleRate_, hpfFreq_, 0.707f, 0.0f);
        lpf_.setParams(StereoBiquad::Type::LowPass, sampleRate_, lpfFreq_, 0.707f, 0.0f);
    }

    void updateEqCoeffs() {
        low_.setParams(StereoBiquad::Type::LowShelf, sampleRate_, 100.0f, 0.707f, lowDb_);
        mid_.setParams(StereoBiquad::Type::Peaking, sampleRate_, 1000.0f, 0.9f, midDb_);
        high_.setParams(StereoBiquad::Type::HighShelf, sampleRate_, 8000.0f, 0.707f, highDb_);
    }

    float sampleRate_ = 48000.0f;
    bool hpfEnabled_ = false;
    float hpfFreq_ = 80.0f;
    bool lpfEnabled_ = false;
    float lpfFreq_ = 16000.0f;
    bool eqEnabled_ = true;
    float lowDb_ = 0.0f;
    float midDb_ = 0.0f;
    float highDb_ = 0.0f;

    StereoBiquad hpf_, lpf_, low_, mid_, high_;
};

/**
 * Real-time Noise Gate with smooth attack, hold, and release.
 */
class NoiseGate {
public:
    void prepare(float sampleRate) {
        sampleRate_ = std::max(8000.0f, sampleRate);
        attackCoeff_ = std::exp(-1.0f / (0.002f * sampleRate_));
        releaseCoeff_ = std::exp(-1.0f / (0.080f * sampleRate_));
        holdSamples_ = static_cast<int32_t>(0.040f * sampleRate_);
        gain_ = 1.0f;
        holdCounter_ = 0;
    }

    void setParams(bool enabled, float thresholdDb) {
        enabled_ = enabled;
        thresholdLin_ = dbToLinear(clampFloat(thresholdDb, -60.0f, 0.0f));
    }

    inline void processStereo(float* interleaved, int32_t numFrames) {
        if (!enabled_) {
            gain_ = 1.0f;
            return;
        }
        for (int32_t i = 0; i < numFrames; ++i) {
            float l = interleaved[i * 2];
            float r = interleaved[i * 2 + 1];
            float level = std::max(std::fabs(l), std::fabs(r));

            float target = 0.001f;
            if (level >= thresholdLin_) {
                target = 1.0f;
                holdCounter_ = holdSamples_;
            } else if (holdCounter_ > 0) {
                target = 1.0f;
                --holdCounter_;
            }

            float coeff = (target > gain_) ? attackCoeff_ : releaseCoeff_;
            gain_ = coeff * gain_ + (1.0f - coeff) * target;

            interleaved[i * 2] = sanitizeSample(l * gain_);
            interleaved[i * 2 + 1] = sanitizeSample(r * gain_);
        }
    }

private:
    float sampleRate_ = 48000.0f;
    bool enabled_ = false;
    float thresholdLin_ = 0.01f;
    float attackCoeff_ = 0.9f;
    float releaseCoeff_ = 0.999f;
    int32_t holdSamples_ = 1920;
    int32_t holdCounter_ = 0;
    float gain_ = 1.0f;
};

/**
 * Feed-forward Stereo RMS/Peak Compressor with Makeup Gain and GR telemetry.
 */
class Compressor {
public:
    void prepare(float sampleRate) {
        sampleRate_ = std::max(8000.0f, sampleRate);
        envAttackCoeff_ = std::exp(-1.0f / (0.005f * sampleRate_));
        envReleaseCoeff_ = std::exp(-1.0f / (0.090f * sampleRate_));
        envDb_ = kMinDb;
        lastGainReductionDb_.store(0.0f);
    }

    void setParams(bool enabled, float thresholdDb, float ratio, float makeupDb) {
        enabled_ = enabled;
        thresholdDb_ = clampFloat(thresholdDb, -40.0f, 0.0f);
        ratio_ = clampFloat(ratio, 1.0f, 12.0f);
        makeupLin_ = dbToLinear(clampFloat(makeupDb, 0.0f, 18.0f));
    }

    inline void processStereo(float* interleaved, int32_t numFrames) {
        if (!enabled_) {
            lastGainReductionDb_.store(0.0f);
            return;
        }
        float maxGr = 0.0f;
        for (int32_t i = 0; i < numFrames; ++i) {
            float l = interleaved[i * 2];
            float r = interleaved[i * 2 + 1];
            float peak = std::max(std::fabs(l), std::fabs(r));
            float inDb = linearToDb(peak);

            float coeff = (inDb > envDb_) ? envAttackCoeff_ : envReleaseCoeff_;
            envDb_ = coeff * envDb_ + (1.0f - coeff) * inDb;

            float grDb = 0.0f;
            if (envDb_ > thresholdDb_) {
                float over = envDb_ - thresholdDb_;
                float compressedOver = over / ratio_;
                grDb = over - compressedOver;
            }
            if (grDb > maxGr) maxGr = grDb;

            float gain = dbToLinear(-grDb) * makeupLin_;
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
    bool enabled_ = false;
    float thresholdDb_ = -18.0f;
    float ratio_ = 3.0f;
    float makeupLin_ = 1.0f;
    float envAttackCoeff_ = 0.9f;
    float envReleaseCoeff_ = 0.999f;
    float envDb_ = kMinDb;
    std::atomic<float> lastGainReductionDb_{0.0f};
};

/**
 * Master safety soft limiter preventing digital clipping above -0.3 dBFS.
 */
class SoftLimiter {
public:
    void processStereo(float* interleaved, int32_t numFrames) {
        const float ceiling = 0.966f; // -0.3 dBFS
        for (int32_t i = 0; i < numFrames * 2; ++i) {
            float x = sanitizeSample(interleaved[i]);
            float ax = std::fabs(x);
            if (ax > ceiling) {
                float sign = (x >= 0.0f) ? 1.0f : -1.0f;
                float excess = ax - ceiling;
                x = sign * (ceiling + std::tanh(excess) * (0.994f - ceiling));
            }
            interleaved[i] = clampFloat(x, -0.995f, 0.995f);
        }
    }
};

/**
 * Pre-allocated Early-Reflections + 8-Comb + 4-Unitary-Allpass Stereo Reverb
 * with 180Hz wet-path HPF and wet-only FX Bus mode (zero callback allocations).
 */
class StereoReverb {
public:
    static constexpr int kErBufSize = 2048; // ~42ms @ 48kHz

    void prepare(float sampleRate) {
        sampleRate_ = std::max(8000.0f, sampleRate);
        float scale = sampleRate_ / 44100.0f;
        const int combLens[8] = {1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617};
        const int apLens[4] = {556, 441, 341, 225};
        const int stereoSpread = 23;

        erBufL_.assign(kErBufSize, 0.0f);
        erBufR_.assign(kErBufSize, 0.0f);
        erWriteIdx_ = 0;

        const float erMsL[6] = {3.7f, 7.3f, 11.9f, 16.3f, 21.1f, 26.8f};
        const float erMsR[6] = {4.3f, 8.1f, 12.7f, 17.9f, 22.7f, 28.3f};
        for (int t = 0; t < 6; ++t) {
            erTapSamplesL_[t] = std::max(1, std::min(kErBufSize - 2, static_cast<int>(erMsL[t] * 0.001f * sampleRate_)));
            erTapSamplesR_[t] = std::max(1, std::min(kErBufSize - 2, static_cast<int>(erMsR[t] * 0.001f * sampleRate_)));
        }

        // 1-pole 180Hz DC/low-mud block on wet path
        wetHpAlpha_ = std::exp(-2.0f * kPi * 180.0f / sampleRate_);
        wetHpPrevInL_ = wetHpPrevInR_ = 0.0f;
        wetHpOutL_ = wetHpOutR_ = 0.0f;

        for (int c = 0; c < 8; ++c) {
            int lenL = std::max(64, static_cast<int>(combLens[c] * scale));
            int lenR = std::max(64, static_cast<int>((combLens[c] + stereoSpread) * scale));
            combBufL_[c].assign(lenL, 0.0f);
            combBufR_[c].assign(lenR, 0.0f);
            combIdxL_[c] = 0;
            combIdxR_[c] = 0;
            combFilterL_[c] = 0.0f;
            combFilterR_[c] = 0.0f;
        }
        for (int a = 0; a < 4; ++a) {
            int lenL = std::max(32, static_cast<int>(apLens[a] * scale));
            int lenR = std::max(32, static_cast<int>((apLens[a] + stereoSpread) * scale));
            apBufL_[a].assign(lenL, 0.0f);
            apBufR_[a].assign(lenR, 0.0f);
            apIdxL_[a] = 0;
            apIdxR_[a] = 0;
        }
    }

    void setWetOnly(bool wetOnly) {
        wetOnly_ = wetOnly;
    }

    bool isEnabled() const {
        return enabled_ && wetMix_ > 0.001f;
    }

    void setParams(bool enabled, float roomSize, float damping, float wetMix) {
        enabled_ = enabled;
        roomSize_ = clampFloat(roomSize, 0.05f, 0.96f);
        damping_ = clampFloat(damping, 0.05f, 0.95f);
        wetMix_ = clampFloat(wetMix, 0.0f, 1.0f);
    }

    inline void processStereo(float* interleaved, int32_t numFrames) {
        if (combBufL_[0].empty() || erBufL_.empty()) return;
        if (!enabled_ || wetMix_ <= 0.001f) {
            if (wetOnly_) {
                std::fill(interleaved, interleaved + numFrames * 2, 0.0f);
            }
            return;
        }

        const float erGains[6] = {0.42f, -0.34f, 0.27f, -0.22f, 0.17f, -0.13f};
        float feedback = 0.72f + roomSize_ * 0.245f; // 0.73..0.955 (< 1.0)
        float damp1 = damping_ * 0.55f;
        float damp2 = 1.0f - damp1;
        float dryGain = std::cos(wetMix_ * kPi * 0.5f);
        float wetGain = std::sin(wetMix_ * kPi * 0.5f) * 1.15f;

        for (int32_t i = 0; i < numFrames; ++i) {
            float inL = interleaved[i * 2];
            float inR = interleaved[i * 2 + 1];
            float mono = (inL + inR) * 0.5f;

            // Early reflections (3.7ms - 28.3ms stereo density)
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

            // Late tail: 8 parallel damped combs
            float outL = 0.0f;
            float outR = 0.0f;
            for (int c = 0; c < 8; ++c) {
                auto& bL = combBufL_[c];
                int idxL = combIdxL_[c];
                float yL = bL[idxL];
                combFilterL_[c] = yL * damp2 + combFilterL_[c] * damp1;
                bL[idxL] = sanitizeSample(mono + combFilterL_[c] * feedback);
                combIdxL_[c] = (idxL + 1) % static_cast<int>(bL.size());
                outL += yL;

                auto& bR = combBufR_[c];
                int idxR = combIdxR_[c];
                float yR = bR[idxR];
                combFilterR_[c] = yR * damp2 + combFilterR_[c] * damp1;
                bR[idxR] = sanitizeSample(mono + combFilterR_[c] * feedback);
                combIdxR_[c] = (idxR + 1) % static_cast<int>(bR.size());
                outR += yR;
            }

            // 4 Unitary Schroeder allpass diffusers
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

            float rawWetL = erL * 0.38f + outL * 0.26f;
            float rawWetR = erR * 0.38f + outR * 0.26f;

            // 180Hz high-pass on wet signal to keep vocal reverb clean and non-muddy
            float hpL = wetHpAlpha_ * (wetHpOutL_ + rawWetL - wetHpPrevInL_);
            wetHpPrevInL_ = rawWetL;
            wetHpOutL_ = sanitizeSample(hpL);

            float hpR = wetHpAlpha_ * (wetHpOutR_ + rawWetR - wetHpPrevInR_);
            wetHpPrevInR_ = rawWetR;
            wetHpOutR_ = sanitizeSample(hpR);

            float wetL = (std::fabs(hpL) > 1.2f) ? std::tanh(hpL) * 1.2f : hpL;
            float wetR = (std::fabs(hpR) > 1.2f) ? std::tanh(hpR) * 1.2f : hpR;

            if (wetOnly_) {
                interleaved[i * 2] = sanitizeSample(wetL * wetMix_ * 1.35f);
                interleaved[i * 2 + 1] = sanitizeSample(wetR * wetMix_ * 1.35f);
            } else {
                interleaved[i * 2] = sanitizeSample(inL * dryGain + wetL * wetGain);
                interleaved[i * 2 + 1] = sanitizeSample(inR * dryGain + wetR * wetGain);
            }
        }
    }

private:
    float sampleRate_ = 48000.0f;
    bool enabled_ = false;
    bool wetOnly_ = false;
    float roomSize_ = 0.68f;
    float damping_ = 0.35f;
    float wetMix_ = 0.36f;

    std::vector<float> erBufL_, erBufR_;
    std::array<int, 6> erTapSamplesL_{}, erTapSamplesR_{};
    int erWriteIdx_ = 0;

    float wetHpAlpha_ = 0.976f;
    float wetHpPrevInL_ = 0.0f, wetHpPrevInR_ = 0.0f;
    float wetHpOutL_ = 0.0f, wetHpOutR_ = 0.0f;

    std::array<std::vector<float>, 8> combBufL_, combBufR_;
    std::array<int, 8> combIdxL_{}, combIdxR_{};
    std::array<float, 8> combFilterL_{}, combFilterR_{};

    std::array<std::vector<float>, 4> apBufL_, apBufR_;
    std::array<int, 4> apIdxL_{}, apIdxR_{};
};

/**
 * Pre-allocated Stereo Delay with optional Ping-Pong cross-feedback and wet-only FX Bus mode.
 */
class StereoDelay {
public:
    static constexpr int kMaxDelaySamples = 96000; // 2 sec at 48kHz (or up to 1s at 96kHz)

    void prepare(float sampleRate) {
        sampleRate_ = std::max(8000.0f, sampleRate);
        bufL_.assign(kMaxDelaySamples, 0.0f);
        bufR_.assign(kMaxDelaySamples, 0.0f);
        writeIdx_ = 0;
    }

    void setWetOnly(bool wetOnly) {
        wetOnly_ = wetOnly;
    }

    bool isEnabled() const {
        return enabled_ && wetMix_ > 0.001f;
    }

    void setParams(bool enabled, float timeMs, float feedback, bool pingPong, float wetMix) {
        enabled_ = enabled;
        timeMs_ = clampFloat(timeMs, 30.0f, 1000.0f);
        feedback_ = clampFloat(feedback, 0.0f, 0.85f);
        pingPong_ = pingPong;
        wetMix_ = clampFloat(wetMix, 0.0f, 1.0f);
    }

    inline void processStereo(float* interleaved, int32_t numFrames) {
        if (bufL_.empty()) return;
        if (!enabled_ || wetMix_ <= 0.001f) {
            if (wetOnly_) {
                std::fill(interleaved, interleaved + numFrames * 2, 0.0f);
            }
            return;
        }

        int delaySamples = static_cast<int>((timeMs_ * 0.001f) * sampleRate_);
        delaySamples = std::max(1, std::min(delaySamples, kMaxDelaySamples - 2));

        for (int32_t i = 0; i < numFrames; ++i) {
            int readIdx = writeIdx_ - delaySamples;
            if (readIdx < 0) readIdx += kMaxDelaySamples;

            float dL = bufL_[readIdx];
            float dR = bufR_[readIdx];

            float inL = interleaved[i * 2];
            float inR = interleaved[i * 2 + 1];

            if (pingPong_) {
                bufL_[writeIdx_] = sanitizeSample(inL + dR * feedback_);
                bufR_[writeIdx_] = sanitizeSample(dL * feedback_);
            } else {
                bufL_[writeIdx_] = sanitizeSample(inL + dL * feedback_);
                bufR_[writeIdx_] = sanitizeSample(inR + dR * feedback_);
            }

            if (wetOnly_) {
                interleaved[i * 2] = sanitizeSample(dL * wetMix_);
                interleaved[i * 2 + 1] = sanitizeSample(dR * wetMix_);
            } else {
                interleaved[i * 2] = sanitizeSample(inL + dL * wetMix_);
                interleaved[i * 2 + 1] = sanitizeSample(inR + dR * wetMix_);
            }

            writeIdx_ = (writeIdx_ + 1) % kMaxDelaySamples;
        }
    }

private:
    float sampleRate_ = 48000.0f;
    bool enabled_ = false;
    bool wetOnly_ = false;
    float timeMs_ = 280.0f;
    float feedback_ = 0.35f;
    bool pingPong_ = true;
    float wetMix_ = 0.25f;

    std::vector<float> bufL_, bufR_;
    int writeIdx_ = 0;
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
        floorTrackCoeff_ = std::exp(-1.0f / (2.0f * sampleRate_));
        learnTotalSamples_ = std::max(1, static_cast<int32_t>(1.5f * sampleRate_));
        learning_ = false;
        learnSamplesLeft_ = 0;
        learnProgress_.store(-1.0f);
    }

    void setParams(bool enabled, float amount, float rangeDb) {
        enabled_ = enabled;
        amount_ = clampFloat(amount, 0.0f, 1.0f);
        rangeDb_ = clampFloat(rangeDb, -40.0f, -6.0f);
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

        if (!enabled_ && !learning_) {
            return;
        }

        float minGain = dbToLinear(rangeDb_ * amount_);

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

                if (enabled_ && !learning_) {
                    if (bandEnv_[b] > 1e-6f && bandEnv_[b] < noiseFloor_[b] * 1.15f) {
                        noiseFloor_[b] = floorTrackCoeff_ * noiseFloor_[b] + (1.0f - floorTrackCoeff_) * bandEnv_[b];
                    }
                    float thresh = std::max(1e-5f, noiseFloor_[b]) * (1.35f + amount_ * 1.65f);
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
                    learnProgress_.store(2.0f);
                } else {
                    float prog = 1.0f - (static_cast<float>(learnSamplesLeft_) / learnTotalSamples_);
                    learnProgress_.store(clampFloat(prog, 0.0f, 0.99f));
                }
            }

            if (enabled_ && !learning_) {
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
    bool enabled_ = false;
    float amount_ = 0.65f;
    float rangeDb_ = -24.0f;

    std::array<StereoBiquad, kNumBands> bands_;
    std::array<float, kNumBands> bandEnv_{};
    std::array<float, kNumBands> bandGain_{};
    std::array<float, kNumBands> noiseFloor_{};
    std::array<double, kNumBands> learnSumSq_{};

    float envAttack_ = 0.9f, envRelease_ = 0.999f;
    float gainOpenCoeff_ = 0.9f, gainCloseCoeff_ = 0.999f;
    float floorTrackCoeff_ = 0.9999f;

    bool learning_ = false;
    int32_t learnTotalSamples_ = 72000;
    int32_t learnSamplesLeft_ = 0;
    std::atomic<bool> learnRequest_{false};
    std::atomic<float> learnProgress_{-1.0f};
};

/**
 * Lock-free SPSC ring buffer bridging Android AudioPlaybackCapture thread -> Oboe audio thread.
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
