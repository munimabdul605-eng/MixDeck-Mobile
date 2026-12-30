export const kPi = Math.PI;
export const kMinDb = -60.0;
export const kMaxFaderDb = 12.0;

export const ChannelId = Object.freeze({
  MIC: 0,
  PADS: 1,
  BGM: 2,
  APP: 3,
  FX_BUS: 4,
  MASTER: 5
});

export const PadPlayMode = Object.freeze({
  ONE_SHOT: 0,
  LOOP: 1,
  HOLD: 2
});

export const ReverbType = Object.freeze({
  ROOM: 0,
  PLATE: 1,
  HALL: 2,
  CATHEDRAL: 3
});

export function clampFloat(v, lo, hi) {
  return Math.max(lo, Math.min(hi, v));
}

export function sanitizeSample(v) {
  return Number.isFinite(v) ? v : 0.0;
}

export function dbToLinear(db) {
  if (db <= kMinDb) return 0.0;
  return Math.pow(10.0, db / 20.0);
}

export function linearToDb(lin) {
  const a = Math.abs(lin);
  if (a < 1e-6) return kMinDb;
  return Math.max(kMinDb, 20.0 * Math.log10(a));
}

export function faderPosToDb(pos) {
  const p = clampFloat(pos, 0.0, 1.0);
  if (p <= 0.001) return kMinDb;
  if (p <= 0.78) {
    const norm = p / 0.78;
    return kMinDb * (1.0 - Math.pow(norm, 1.45));
  }
  return ((p - 0.78) / 0.22) * kMaxFaderDb;
}

export function dbToFaderPos(db) {
  const clamped = clampFloat(db, kMinDb, kMaxFaderDb);
  if (clamped <= kMinDb + 0.01) return 0.0;
  if (clamped <= 0.0) {
    const norm = Math.pow(clampFloat(1.0 - clamped / kMinDb, 0.0, 1.0), 1.0 / 1.45);
    return norm * 0.78;
  }
  return 0.78 + (clamped / kMaxFaderDb) * 0.22;
}

export function equalPowerPanL(pan) {
  const angle = (clampFloat(pan, -1.0, 1.0) + 1.0) * 0.25 * kPi;
  return Math.cos(angle) * 1.41421356;
}

export function equalPowerPanR(pan) {
  const angle = (clampFloat(pan, -1.0, 1.0) + 1.0) * 0.25 * kPi;
  return Math.sin(angle) * 1.41421356;
}

export function resolveEffectiveMute(channel, anySoloActive) {
  if (channel.id === ChannelId.MASTER) return Boolean(channel.mute);
  return Boolean(channel.mute || (anySoloActive && !channel.solo));
}

export function formatDb(db) {
  if (db <= kMinDb + 0.2) return '-inf';
  const rounded = Math.trunc(db * 10.0) / 10.0;
  return rounded > 0 ? `+${rounded.toFixed(1)}` : rounded.toFixed(1);
}

export function formatTimeSec(sec) {
  const total = Math.max(0, Math.floor(sec));
  const m = Math.floor(total / 60);
  const s = total % 60;
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
}

function hashNoise(idx) {
  let x = (idx * 747796405 + 2891336453) | 0;
  x = Math.imul(((x >>> ((x >>> 28) + 4)) ^ x), 277803737);
  x = (x >>> 22) ^ x;
  return ((x >>> 0) / 4294967295.0) * 2.0 - 1.0;
}

export class StereoBiquad {
  constructor() {
    this.b0 = 1.0;
    this.b1 = 0.0;
    this.b2 = 0.0;
    this.a1 = 0.0;
    this.a2 = 0.0;
    this.z1L = 0.0;
    this.z2L = 0.0;
    this.z1R = 0.0;
    this.z2R = 0.0;
  }

  setParams(type, sampleRate, freqHz, q, gainDb) {
    const fs = Math.max(8000.0, sampleRate);
    const fc = clampFloat(freqHz, 20.0, fs * 0.45);
    const safeQ = Math.max(0.1, q);
    const w0 = (2.0 * kPi * fc) / fs;
    const cosW0 = Math.cos(w0);
    const sinW0 = Math.sin(w0);
    const alpha = sinW0 / (2.0 * safeQ);
    const A = Math.pow(10.0, gainDb / 40.0);

    let b0 = 1.0;
    let b1 = 0.0;
    let b2 = 0.0;
    let a0 = 1.0;
    let a1 = 0.0;
    let a2 = 0.0;

    if (type === 'highpass') {
      b0 = (1.0 + cosW0) * 0.5;
      b1 = -(1.0 + cosW0);
      b2 = (1.0 + cosW0) * 0.5;
      a0 = 1.0 + alpha;
      a1 = -2.0 * cosW0;
      a2 = 1.0 - alpha;
    } else if (type === 'lowpass') {
      b0 = (1.0 - cosW0) * 0.5;
      b1 = 1.0 - cosW0;
      b2 = (1.0 - cosW0) * 0.5;
      a0 = 1.0 + alpha;
      a1 = -2.0 * cosW0;
      a2 = 1.0 - alpha;
    } else if (type === 'bandpass') {
      b0 = alpha;
      b1 = 0.0;
      b2 = -alpha;
      a0 = 1.0 + alpha;
      a1 = -2.0 * cosW0;
      a2 = 1.0 - alpha;
    } else if (type === 'lowshelf') {
      const sqrtA = Math.sqrt(A);
      const twoSqrtAAlpha = 2.0 * sqrtA * alpha;
      b0 = A * ((A + 1.0) - (A - 1.0) * cosW0 + twoSqrtAAlpha);
      b1 = 2.0 * A * ((A - 1.0) - (A + 1.0) * cosW0);
      b2 = A * ((A + 1.0) - (A - 1.0) * cosW0 - twoSqrtAAlpha);
      a0 = (A + 1.0) + (A - 1.0) * cosW0 + twoSqrtAAlpha;
      a1 = -2.0 * ((A - 1.0) + (A + 1.0) * cosW0);
      a2 = (A + 1.0) + (A - 1.0) * cosW0 - twoSqrtAAlpha;
    } else if (type === 'peaking') {
      b0 = 1.0 + alpha * A;
      b1 = -2.0 * cosW0;
      b2 = 1.0 - alpha * A;
      a0 = 1.0 + alpha / A;
      a1 = -2.0 * cosW0;
      a2 = 1.0 - alpha / A;
    } else if (type === 'highshelf') {
      const sqrtA = Math.sqrt(A);
      const twoSqrtAAlpha = 2.0 * sqrtA * alpha;
      b0 = A * ((A + 1.0) + (A - 1.0) * cosW0 + twoSqrtAAlpha);
      b1 = -2.0 * A * ((A - 1.0) + (A + 1.0) * cosW0);
      b2 = A * ((A + 1.0) + (A - 1.0) * cosW0 - twoSqrtAAlpha);
      a0 = (A + 1.0) - (A - 1.0) * cosW0 + twoSqrtAAlpha;
      a1 = 2.0 * ((A - 1.0) - (A + 1.0) * cosW0);
      a2 = (A + 1.0) - (A - 1.0) * cosW0 - twoSqrtAAlpha;
    }

    if (Math.abs(a0) < 1e-12) a0 = 1.0;
    this.b0 = b0 / a0;
    this.b1 = b1 / a0;
    this.b2 = b2 / a0;
    this.a1 = a1 / a0;
    this.a2 = a2 / a0;
  }

  reset() {
    this.z1L = 0.0;
    this.z2L = 0.0;
    this.z1R = 0.0;
    this.z2R = 0.0;
  }

  processFrame(l, r) {
    const yL = this.b0 * l + this.z1L;
    this.z1L = this.b1 * l - this.a1 * yL + this.z2L;
    this.z2L = this.b2 * l - this.a2 * yL;

    const yR = this.b0 * r + this.z1R;
    this.z1R = this.b1 * r - this.a1 * yR + this.z2R;
    this.z2R = this.b2 * r - this.a2 * yR;

    return [sanitizeSample(yL), sanitizeSample(yR)];
  }

  processBufferSample(bufL, bufR, i) {
    const l = bufL[i];
    const r = bufR[i];
    const yL = this.b0 * l + this.z1L;
    this.z1L = this.b1 * l - this.a1 * yL + this.z2L;
    this.z2L = this.b2 * l - this.a2 * yL;

    const yR = this.b0 * r + this.z1R;
    this.z1R = this.b1 * r - this.a1 * yR + this.z2R;
    this.z2R = this.b2 * r - this.a2 * yR;

    bufL[i] = sanitizeSample(yL);
    bufR[i] = sanitizeSample(yR);
  }
}

export class ChannelEq {
  constructor() {
    this.sampleRate = 48000.0;
    this.hpfEnabled = false;
    this.hpfFreq = 80.0;
    this.lpfEnabled = false;
    this.lpfFreq = 16000.0;
    this.eqEnabled = true;
    this.lowDb = 0.0;
    this.midDb = 0.0;
    this.highDb = 0.0;
    this.hpf = new StereoBiquad();
    this.lpf = new StereoBiquad();
    this.low = new StereoBiquad();
    this.mid = new StereoBiquad();
    this.high = new StereoBiquad();
  }

  prepare(sampleRate) {
    this.sampleRate = Math.max(8000.0, sampleRate);
    this.updateFilterCoeffs();
    this.updateEqCoeffs();
    this.reset();
  }

  reset() {
    this.hpf.reset();
    this.lpf.reset();
    this.low.reset();
    this.mid.reset();
    this.high.reset();
  }

  setFilter(hpfEnabled, hpfFreq, lpfEnabled, lpfFreq) {
    const nextHpfOn = Boolean(hpfEnabled);
    const nextHpfFreq = clampFloat(hpfFreq, 20.0, 500.0);
    const nextLpfOn = Boolean(lpfEnabled);
    const nextLpfFreq = clampFloat(lpfFreq, 2000.0, 20000.0);
    if (
      nextHpfOn === this.hpfEnabled &&
      Math.abs(nextHpfFreq - this.hpfFreq) < 1e-4 &&
      nextLpfOn === this.lpfEnabled &&
      Math.abs(nextLpfFreq - this.lpfFreq) < 1e-4
    ) {
      return;
    }
    this.hpfEnabled = nextHpfOn;
    this.hpfFreq = nextHpfFreq;
    this.lpfEnabled = nextLpfOn;
    this.lpfFreq = nextLpfFreq;
    this.updateFilterCoeffs();
  }

  setEq(enabled, lowDb, midDb, highDb) {
    const nextEnabled = Boolean(enabled);
    const nextLow = clampFloat(lowDb, -12.0, 12.0);
    const nextMid = clampFloat(midDb, -12.0, 12.0);
    const nextHigh = clampFloat(highDb, -12.0, 12.0);
    if (
      nextEnabled === this.eqEnabled &&
      Math.abs(nextLow - this.lowDb) < 1e-4 &&
      Math.abs(nextMid - this.midDb) < 1e-4 &&
      Math.abs(nextHigh - this.highDb) < 1e-4
    ) {
      return;
    }
    this.eqEnabled = nextEnabled;
    this.lowDb = nextLow;
    this.midDb = nextMid;
    this.highDb = nextHigh;
    this.updateEqCoeffs();
  }

  updateFilterCoeffs() {
    this.hpf.setParams('highpass', this.sampleRate, this.hpfFreq, 0.707, 0.0);
    this.lpf.setParams('lowpass', this.sampleRate, this.lpfFreq, 0.707, 0.0);
  }

  updateEqCoeffs() {
    this.low.setParams('lowshelf', this.sampleRate, 100.0, 0.707, this.lowDb);
    this.mid.setParams('peaking', this.sampleRate, 1000.0, 0.9, this.midDb);
    this.high.setParams('highshelf', this.sampleRate, 8000.0, 0.707, this.highDb);
  }

  processStereo(bufL, bufR, numFrames) {
    const lowActive = this.eqEnabled && Math.abs(this.lowDb) > 0.05;
    const midActive = this.eqEnabled && Math.abs(this.midDb) > 0.05;
    const highActive = this.eqEnabled && Math.abs(this.highDb) > 0.05;
    if (!this.hpfEnabled && !this.lpfEnabled && !lowActive && !midActive && !highActive) return;

    for (let i = 0; i < numFrames; i++) {
      if (this.hpfEnabled) this.hpf.processBufferSample(bufL, bufR, i);
      if (this.lpfEnabled) this.lpf.processBufferSample(bufL, bufR, i);
      if (lowActive) this.low.processBufferSample(bufL, bufR, i);
      if (midActive) this.mid.processBufferSample(bufL, bufR, i);
      if (highActive) this.high.processBufferSample(bufL, bufR, i);
    }
  }
}

export class NoiseGate {
  constructor() {
    this.sampleRate = 48000.0;
    this.enabled = false;
    this.thresholdDb = -42.0;
    this.attackCoeff = 0.9;
    this.releaseCoeff = 0.999;
    this.holdSamples = 2160;
    this.holdCounter = 0;
    this.gain = 1.0;
    this.gateOpen = false;
  }

  prepare(sampleRate) {
    this.sampleRate = Math.max(8000.0, sampleRate);
    this.attackCoeff = Math.exp(-1.0 / (0.002 * this.sampleRate));
    this.releaseCoeff = Math.exp(-1.0 / (0.085 * this.sampleRate));
    this.holdSamples = Math.trunc(0.045 * this.sampleRate);
    this.gain = 1.0;
    this.holdCounter = 0;
    this.gateOpen = false;
  }

  setParams(enabled, thresholdDb) {
    this.enabled = Boolean(enabled);
    this.thresholdDb = clampFloat(thresholdDb, -60.0, 0.0);
  }

  processStereo(bufL, bufR, numFrames) {
    if (!this.enabled) {
      this.gain = 1.0;
      this.gateOpen = false;
      return;
    }
    const openThresh = dbToLinear(this.thresholdDb);
    const closeThresh = dbToLinear(clampFloat(this.thresholdDb - 4.0, -64.0, 0.0));
    const softFloor = 0.01585; // -36 dB

    for (let i = 0; i < numFrames; i++) {
      const l = bufL[i];
      const r = bufR[i];
      const level = Math.max(Math.abs(l), Math.abs(r));

      if (level >= openThresh) {
        this.gateOpen = true;
        this.holdCounter = this.holdSamples;
      } else if (this.gateOpen) {
        if (level >= closeThresh) {
          this.holdCounter = this.holdSamples;
        } else if (this.holdCounter > 0) {
          this.holdCounter--;
        } else {
          this.gateOpen = false;
        }
      }

      const target = this.gateOpen ? 1.0 : softFloor;
      const coeff = target > this.gain ? this.attackCoeff : this.releaseCoeff;
      this.gain = coeff * this.gain + (1.0 - coeff) * target;
      bufL[i] = sanitizeSample(l * this.gain);
      bufR[i] = sanitizeSample(r * this.gain);
    }
  }
}

export class Compressor {
  constructor() {
    this.sampleRate = 48000.0;
    this.enabled = false;
    this.thresholdDb = -18.0;
    this.ratio = 3.0;
    this.makeupDb = 0.0;
    this.envAttackCoeff = 0.9;
    this.envReleaseCoeff = 0.999;
    this.envDb = kMinDb;
    this.lastGainReductionDb = 0.0;
  }

  prepare(sampleRate) {
    this.sampleRate = Math.max(8000.0, sampleRate);
    this.envAttackCoeff = Math.exp(-1.0 / (0.005 * this.sampleRate));
    this.envReleaseCoeff = Math.exp(-1.0 / (0.095 * this.sampleRate));
    this.envDb = kMinDb;
    this.lastGainReductionDb = 0.0;
  }

  setParams(enabled, thresholdDb, ratio, makeupDb) {
    this.enabled = Boolean(enabled);
    this.thresholdDb = clampFloat(thresholdDb, -40.0, 0.0);
    this.ratio = clampFloat(ratio, 1.0, 12.0);
    this.makeupDb = clampFloat(makeupDb, 0.0, 18.0);
  }

  processStereo(bufL, bufR, numFrames) {
    if (!this.enabled) {
      this.lastGainReductionDb = 0.0;
      return;
    }
    const thresh = this.thresholdDb;
    const slope = 1.0 - 1.0 / this.ratio;
    const makeupLin = dbToLinear(this.makeupDb);
    const kneeHalf = 3.0;
    let maxGr = 0.0;

    for (let i = 0; i < numFrames; i++) {
      const l = bufL[i];
      const r = bufR[i];
      const peak = Math.max(Math.abs(l), Math.abs(r));
      const inDb = linearToDb(peak);
      const coeff = inDb > this.envDb ? this.envAttackCoeff : this.envReleaseCoeff;
      this.envDb = coeff * this.envDb + (1.0 - coeff) * inDb;

      const over = this.envDb - thresh;
      let grDb = 0.0;
      if (over > -kneeHalf) {
        if (over < kneeHalf) {
          const t = over + kneeHalf;
          grDb = (slope * (t * t)) / (4.0 * kneeHalf);
        } else {
          grDb = slope * over;
        }
      }
      if (grDb > maxGr) maxGr = grDb;
      const gain = dbToLinear(-grDb) * makeupLin;
      bufL[i] = sanitizeSample(l * gain);
      bufR[i] = sanitizeSample(r * gain);
    }
    this.lastGainReductionDb = maxGr;
  }

  getLastGainReductionDb() {
    return this.lastGainReductionDb;
  }
}

export class SoftLimiter {
  constructor() {
    this.attackCoeff = 0.96;
    this.releaseCoeff = 0.9996;
    this.gain = 1.0;
  }

  prepare(sampleRate) {
    const sr = Math.max(8000.0, sampleRate);
    this.attackCoeff = Math.exp(-1.0 / (0.0005 * sr));
    this.releaseCoeff = Math.exp(-1.0 / (0.06 * sr));
    this.gain = 1.0;
  }

  processStereo(bufL, bufR, numFrames) {
    const kTarget = 0.944;
    const kCeiling = 0.966;

    for (let i = 0; i < numFrames; i++) {
      const l = sanitizeSample(bufL[i]);
      const r = sanitizeSample(bufR[i]);
      const peak = Math.max(Math.abs(l), Math.abs(r));
      const targetGain = peak > kTarget ? kTarget / peak : 1.0;
      const coeff = targetGain < this.gain ? this.attackCoeff : this.releaseCoeff;
      this.gain = coeff * this.gain + (1.0 - coeff) * targetGain;

      let outL = l * this.gain;
      let outR = r * this.gain;

      if (Math.abs(outL) > kCeiling) {
        const s = outL >= 0 ? 1.0 : -1.0;
        outL = s * (kCeiling + Math.tanh(Math.abs(outL) - kCeiling) * (0.994 - kCeiling));
      }
      if (Math.abs(outR) > kCeiling) {
        const s = outR >= 0 ? 1.0 : -1.0;
        outR = s * (kCeiling + Math.tanh(Math.abs(outR) - kCeiling) * (0.994 - kCeiling));
      }
      bufL[i] = clampFloat(outL, -0.995, 0.995);
      bufR[i] = clampFloat(outR, -0.995, 0.995);
    }
  }
}

export class StereoReverb {
  static get kErBufSize() {
    return 4096;
  }

  constructor() {
    this.sampleRate = 48000.0;
    this.enabled = false;
    this.mode = ReverbType.HALL;
    this.wetOnly = false;
    this.roomSize = 0.68;
    this.damping = 0.35;
    this.wetMix = 0.36;

    this.erBufL = new Float32Array(StereoReverb.kErBufSize);
    this.erBufR = new Float32Array(StereoReverb.kErBufSize);
    this.erTapSamplesL = new Int32Array(6);
    this.erTapSamplesR = new Int32Array(6);
    this.erWriteIdx = 0;

    this.wetHpAlpha = 0.976;
    this.wetHpPrevInL = 0.0;
    this.wetHpPrevInR = 0.0;
    this.wetHpOutL = 0.0;
    this.wetHpOutR = 0.0;

    this.combBufL = [];
    this.combBufR = [];
    this.activeCombLenL = new Int32Array(8);
    this.activeCombLenR = new Int32Array(8);
    this.combIdxL = new Int32Array(8);
    this.combIdxR = new Int32Array(8);
    this.combFilterL = new Float32Array(8);
    this.combFilterR = new Float32Array(8);

    this.apBufL = [];
    this.apBufR = [];
    this.apIdxL = new Int32Array(4);
    this.apIdxR = new Int32Array(4);
  }

  prepare(sampleRate) {
    this.sampleRate = Math.max(8000.0, sampleRate);
    const maxScale = (this.sampleRate / 44100.0) * 1.35;
    const baseCombLens = [1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617];
    const baseApLens = [556, 441, 341, 225];
    const stereoSpread = 23;

    this.erBufL.fill(0.0);
    this.erBufR.fill(0.0);
    this.erWriteIdx = 0;

    this.combBufL = [];
    this.combBufR = [];
    for (let c = 0; c < 8; c++) {
      const maxLenL = Math.max(64, Math.trunc(baseCombLens[c] * maxScale) + 8);
      const maxLenR = Math.max(64, Math.trunc((baseCombLens[c] + stereoSpread) * maxScale) + 8);
      this.combBufL.push(new Float32Array(maxLenL));
      this.combBufR.push(new Float32Array(maxLenR));
      this.combIdxL[c] = 0;
      this.combIdxR[c] = 0;
      this.combFilterL[c] = 0.0;
      this.combFilterR[c] = 0.0;
    }

    const apScale = this.sampleRate / 44100.0;
    this.apBufL = [];
    this.apBufR = [];
    for (let a = 0; a < 4; a++) {
      const lenL = Math.max(32, Math.trunc(baseApLens[a] * apScale));
      const lenR = Math.max(32, Math.trunc((baseApLens[a] + stereoSpread) * apScale));
      this.apBufL.push(new Float32Array(lenL));
      this.apBufR.push(new Float32Array(lenR));
      this.apIdxL[a] = 0;
      this.apIdxR[a] = 0;
    }

    this.wetHpPrevInL = 0.0;
    this.wetHpPrevInR = 0.0;
    this.wetHpOutL = 0.0;
    this.wetHpOutR = 0.0;
    this.applyModeGeometry(this.mode);
  }

  setWetOnly(wetOnly) {
    this.wetOnly = Boolean(wetOnly);
  }

  isEnabled() {
    return this.enabled && this.wetMix > 0.001;
  }

  setParams(enabled, mode, roomSize, damping, wetMix) {
    const clampedMode = Math.max(0, Math.min(3, Math.trunc(mode)));
    this.enabled = Boolean(enabled);
    if (clampedMode !== this.mode) {
      this.mode = clampedMode;
      if (this.combBufL.length === 8) {
        this.applyModeGeometry(clampedMode);
      }
    }
    this.roomSize = clampFloat(roomSize, 0.05, 0.96);
    this.damping = clampFloat(damping, 0.05, 0.95);
    this.wetMix = clampFloat(wetMix, 0.0, 1.0);
  }

  applyModeGeometry(mode) {
    const baseCombLens = [1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617];
    const stereoSpread = 23;
    let sizeScale = 1.0;
    let erScaleMs = 1.0;
    let hpHz = 175.0;
    if (mode === 0) {
      sizeScale = 0.78;
      erScaleMs = 0.72;
      hpHz = 220.0;
    } else if (mode === 1) {
      sizeScale = 0.92;
      erScaleMs = 0.55;
      hpHz = 250.0;
    } else if (mode === 3) {
      sizeScale = 1.28;
      erScaleMs = 1.55;
      hpHz = 150.0;
    }

    const scale = (this.sampleRate / 44100.0) * sizeScale;
    for (let c = 0; c < 8; c++) {
      const capL = this.combBufL[c].length;
      const capR = this.combBufR[c].length;
      this.activeCombLenL[c] = Math.max(64, Math.min(capL, Math.trunc(baseCombLens[c] * scale)));
      this.activeCombLenR[c] = Math.max(64, Math.min(capR, Math.trunc((baseCombLens[c] + stereoSpread) * scale)));
      this.combIdxL[c] %= this.activeCombLenL[c];
      this.combIdxR[c] %= this.activeCombLenR[c];
    }

    const erMsL = [3.7, 7.3, 11.9, 16.3, 21.1, 26.8];
    const erMsR = [4.3, 8.1, 12.7, 17.9, 22.7, 28.3];
    for (let t = 0; t < 6; t++) {
      this.erTapSamplesL[t] = Math.max(
        1,
        Math.min(StereoReverb.kErBufSize - 2, Math.trunc(erMsL[t] * erScaleMs * 0.001 * this.sampleRate))
      );
      this.erTapSamplesR[t] = Math.max(
        1,
        Math.min(StereoReverb.kErBufSize - 2, Math.trunc(erMsR[t] * erScaleMs * 0.001 * this.sampleRate))
      );
    }
    this.wetHpAlpha = Math.exp((-2.0 * kPi * hpHz) / this.sampleRate);
  }

  processStereo(bufL, bufR, numFrames) {
    if (this.combBufL.length === 0) return;
    if (!this.enabled || this.wetMix <= 0.001) {
      if (this.wetOnly) {
        bufL.fill(0.0, 0, numFrames);
        bufR.fill(0.0, 0, numFrames);
      }
      return;
    }

    let baseFb = 0.72;
    let rangeFb = 0.245;
    let dampScale = 0.55;
    let erScale = 0.38;
    let tankScale = 0.26;
    if (this.mode === 0) {
      baseFb = 0.65;
      rangeFb = 0.25;
      dampScale = 0.62;
      erScale = 0.48;
      tankScale = 0.20;
    } else if (this.mode === 1) {
      baseFb = 0.71;
      rangeFb = 0.24;
      dampScale = 0.38;
      erScale = 0.24;
      tankScale = 0.30;
    } else if (this.mode === 3) {
      baseFb = 0.78;
      rangeFb = 0.20;
      dampScale = 0.44;
      erScale = 0.34;
      tankScale = 0.28;
    }

    const feedback = Math.min(0.974, baseFb + this.roomSize * rangeFb);
    const damp1 = this.damping * dampScale;
    const damp2 = 1.0 - damp1;
    const wet = this.wetMix;
    const dryGain = Math.cos(wet * kPi * 0.5);
    const wetGain = Math.sin(wet * kPi * 0.5) * 1.15;
    const erGains = [0.42, -0.34, 0.27, -0.22, 0.17, -0.13];
    const erMask = StereoReverb.kErBufSize - 1;

    for (let i = 0; i < numFrames; i++) {
      const inL = bufL[i];
      const inR = bufR[i];
      const mono = (inL + inR) * 0.5;

      this.erBufL[this.erWriteIdx] = sanitizeSample(inL);
      this.erBufR[this.erWriteIdx] = sanitizeSample(inR);
      let erL = 0.0;
      let erR = 0.0;
      for (let t = 0; t < 6; t++) {
        const rL = (this.erWriteIdx - this.erTapSamplesL[t] + StereoReverb.kErBufSize) & erMask;
        const rR = (this.erWriteIdx - this.erTapSamplesR[t] + StereoReverb.kErBufSize) & erMask;
        erL += this.erBufL[rL] * erGains[t];
        erR += this.erBufR[rR] * erGains[t];
      }
      this.erWriteIdx = (this.erWriteIdx + 1) & erMask;

      let outL = 0.0;
      let outR = 0.0;
      for (let c = 0; c < 8; c++) {
        const bL = this.combBufL[c];
        const lenL = this.activeCombLenL[c];
        const idxL = this.combIdxL[c] % lenL;
        const yL = bL[idxL];
        this.combFilterL[c] = yL * damp2 + this.combFilterL[c] * damp1;
        bL[idxL] = sanitizeSample(mono + this.combFilterL[c] * feedback);
        this.combIdxL[c] = (idxL + 1) % lenL;
        outL += yL;

        const bR = this.combBufR[c];
        const lenR = this.activeCombLenR[c];
        const idxR = this.combIdxR[c] % lenR;
        const yR = bR[idxR];
        this.combFilterR[c] = yR * damp2 + this.combFilterR[c] * damp1;
        bR[idxR] = sanitizeSample(mono + this.combFilterR[c] * feedback);
        this.combIdxR[c] = (idxR + 1) % lenR;
        outR += yR;
      }

      for (let a = 0; a < 4; a++) {
        const aL = this.apBufL[a];
        const iL = this.apIdxL[a];
        const dL = aL[iL];
        const vL = outL + 0.5 * dL;
        outL = dL - 0.5 * vL;
        aL[iL] = sanitizeSample(vL);
        this.apIdxL[a] = (iL + 1) % aL.length;

        const aR = this.apBufR[a];
        const iR = this.apIdxR[a];
        const dR = aR[iR];
        const vR = outR + 0.5 * dR;
        outR = dR - 0.5 * vR;
        aR[iR] = sanitizeSample(vR);
        this.apIdxR[a] = (iR + 1) % aR.length;
      }

      const rawWetL = erL * erScale + outL * tankScale;
      const rawWetR = erR * erScale + outR * tankScale;

      const hpL = this.wetHpAlpha * (this.wetHpOutL + rawWetL - this.wetHpPrevInL);
      this.wetHpPrevInL = rawWetL;
      this.wetHpOutL = sanitizeSample(hpL);

      const hpR = this.wetHpAlpha * (this.wetHpOutR + rawWetR - this.wetHpPrevInR);
      this.wetHpPrevInR = rawWetR;
      this.wetHpOutR = sanitizeSample(hpR);

      const wetL = Math.abs(hpL) > 1.2 ? Math.tanh(hpL) * 1.2 : hpL;
      const wetR = Math.abs(hpR) > 1.2 ? Math.tanh(hpR) * 1.2 : hpR;

      if (this.wetOnly) {
        bufL[i] = sanitizeSample(wetL * wet * 1.35);
        bufR[i] = sanitizeSample(wetR * wet * 1.35);
      } else {
        bufL[i] = sanitizeSample(inL * dryGain + wetL * wetGain);
        bufR[i] = sanitizeSample(inR * dryGain + wetR * wetGain);
      }
    }
  }
}

export class StereoDelay {
  static get kMaxDelaySamples() {
    return 96000;
  }

  constructor() {
    this.sampleRate = 48000.0;
    this.enabled = false;
    this.wetOnly = false;
    this.timeMs = 280.0;
    this.feedback = 0.35;
    this.pingPong = true;
    this.wetMix = 0.25;
    this.bufL = new Float32Array(StereoDelay.kMaxDelaySamples);
    this.bufR = new Float32Array(StereoDelay.kMaxDelaySamples);
    this.writeIdx = 0;
    this.smoothedDelaySamples = 13440.0;
    this.delaySmoothCoeff = 0.999;
    this.snapDelayRequested = false;
    this.fbLpAlpha = 0.45;
    this.fbHpAlpha = 0.968;
    this.fbLpL = 0.0;
    this.fbLpR = 0.0;
    this.fbHpPrevL = 0.0;
    this.fbHpPrevR = 0.0;
    this.fbHpOutL = 0.0;
    this.fbHpOutR = 0.0;
  }

  prepare(sampleRate) {
    this.sampleRate = Math.max(8000.0, sampleRate);
    this.bufL.fill(0.0);
    this.bufR.fill(0.0);
    this.writeIdx = 0;
    this.smoothedDelaySamples = clampFloat(this.timeMs * 0.001 * this.sampleRate, 1.0, StereoDelay.kMaxDelaySamples - 4);
    this.delaySmoothCoeff = Math.exp(-1.0 / (0.025 * this.sampleRate));
    this.snapDelayRequested = false;
    this.fbLpAlpha = 1.0 - Math.exp((-2.0 * kPi * 4500.0) / this.sampleRate);
    this.fbHpAlpha = Math.exp((-2.0 * kPi * 250.0) / this.sampleRate);
    this.fbLpL = 0.0;
    this.fbLpR = 0.0;
    this.fbHpPrevL = 0.0;
    this.fbHpPrevR = 0.0;
    this.fbHpOutL = 0.0;
    this.fbHpOutR = 0.0;
  }

  setWetOnly(wetOnly) {
    this.wetOnly = Boolean(wetOnly);
  }

  isEnabled() {
    return this.enabled && this.wetMix > 0.001;
  }

  setParams(enabled, timeMs, feedback, pingPong, wetMix) {
    const wasEnabled = this.enabled;
    this.enabled = Boolean(enabled);
    this.timeMs = clampFloat(timeMs, 30.0, 1000.0);
    this.feedback = clampFloat(feedback, 0.0, 0.85);
    this.pingPong = Boolean(pingPong);
    this.wetMix = clampFloat(wetMix, 0.0, 1.0);
    if (!wasEnabled && this.enabled) {
      this.snapDelayRequested = true;
    }
  }

  processStereo(bufL, bufR, numFrames) {
    if (!this.enabled || this.wetMix <= 0.001) {
      if (this.wetOnly) {
        bufL.fill(0.0, 0, numFrames);
        bufR.fill(0.0, 0, numFrames);
      }
      return;
    }

    const maxDelay = StereoDelay.kMaxDelaySamples;
    const targetDelaySamples = clampFloat(this.timeMs * 0.001 * this.sampleRate, 1.0, maxDelay - 4);
    if (this.snapDelayRequested) {
      this.smoothedDelaySamples = targetDelaySamples;
      this.snapDelayRequested = false;
    }
    const fb = this.feedback;
    const pp = this.pingPong;
    const wet = this.wetMix;

    for (let i = 0; i < numFrames; i++) {
      this.smoothedDelaySamples =
        this.delaySmoothCoeff * this.smoothedDelaySamples +
        (1.0 - this.delaySmoothCoeff) * targetDelaySamples;
      let readPos = this.writeIdx - this.smoothedDelaySamples;
      while (readPos < 0.0) readPos += maxDelay;

      const i0 = Math.trunc(readPos) % maxDelay;
      const i1 = (i0 + 1) % maxDelay;
      const frac = readPos - Math.trunc(readPos);

      const dL = this.bufL[i0] + (this.bufL[i1] - this.bufL[i0]) * frac;
      const dR = this.bufR[i0] + (this.bufR[i1] - this.bufR[i0]) * frac;

      this.fbLpL += this.fbLpAlpha * (dL - this.fbLpL);
      this.fbLpR += this.fbLpAlpha * (dR - this.fbLpR);
      const shapedL = this.fbHpAlpha * (this.fbHpOutL + this.fbLpL - this.fbHpPrevL);
      this.fbHpPrevL = this.fbLpL;
      this.fbHpOutL = sanitizeSample(shapedL);
      const shapedR = this.fbHpAlpha * (this.fbHpOutR + this.fbLpR - this.fbHpPrevR);
      this.fbHpPrevR = this.fbLpR;
      this.fbHpOutR = sanitizeSample(shapedR);

      const inL = bufL[i];
      const inR = bufR[i];
      if (pp) {
        this.bufL[this.writeIdx] = sanitizeSample(inL + shapedR * fb);
        this.bufR[this.writeIdx] = sanitizeSample(shapedL * fb);
      } else {
        this.bufL[this.writeIdx] = sanitizeSample(inL + shapedL * fb);
        this.bufR[this.writeIdx] = sanitizeSample(inR + shapedR * fb);
      }

      if (this.wetOnly) {
        bufL[i] = sanitizeSample(dL * wet);
        bufR[i] = sanitizeSample(dR * wet);
      } else {
        bufL[i] = sanitizeSample(inL + dL * wet);
        bufR[i] = sanitizeSample(inR + dR * wet);
      }
      this.writeIdx = (this.writeIdx + 1) % maxDelay;
    }
  }
}

export class VoiceDenoiser {
  static get kNumBands() {
    return 6;
  }

  constructor() {
    this.sampleRate = 48000.0;
    this.enabled = false;
    this.amount = 0.65;
    this.rangeDb = -24.0;
    this.bands = [];
    for (let b = 0; b < 6; b++) this.bands.push(new StereoBiquad());
    this.bandEnv = new Float32Array(6);
    this.bandGain = new Float32Array(6).fill(1.0);
    this.noiseFloor = new Float32Array(6).fill(0.004);
    this.learnSumSq = new Float64Array(6);
    this.envAttack = 0.9;
    this.envRelease = 0.999;
    this.gainOpenCoeff = 0.9;
    this.gainCloseCoeff = 0.999;
    this.floorTrackCoeff = 0.9999;
    this.floorRiseCoeff = 0.99999;
    this.learning = false;
    this.hasLearnedFloor = false;
    this.learnTotalSamples = 72000;
    this.learnSamplesLeft = 0;
    this.learnProgress = -1.0;
  }

  prepare(sampleRate) {
    this.sampleRate = Math.max(8000.0, sampleRate);
    const freqs = [120.0, 300.0, 700.0, 1600.0, 3800.0, 7500.0];
    for (let b = 0; b < 6; b++) {
      this.bands[b].setParams('bandpass', this.sampleRate, freqs[b], 1.0, 0.0);
      this.bands[b].reset();
      this.bandEnv[b] = 0.0;
      this.bandGain[b] = 1.0;
      this.noiseFloor[b] = 0.004;
      this.learnSumSq[b] = 0.0;
    }
    this.envAttack = Math.exp(-1.0 / (0.002 * this.sampleRate));
    this.envRelease = Math.exp(-1.0 / (0.045 * this.sampleRate));
    this.gainOpenCoeff = Math.exp(-1.0 / (0.003 * this.sampleRate));
    this.gainCloseCoeff = Math.exp(-1.0 / (0.065 * this.sampleRate));
    this.floorTrackCoeff = Math.exp(-1.0 / (1.8 * this.sampleRate));
    this.floorRiseCoeff = Math.exp(-1.0 / (1.5 * this.sampleRate));
    this.learnTotalSamples = Math.max(1, Math.trunc(1.5 * this.sampleRate));
    this.learning = false;
    this.hasLearnedFloor = false;
    this.learnSamplesLeft = 0;
    this.learnProgress = -1.0;
  }

  setParams(enabled, amount, rangeDb) {
    this.enabled = Boolean(enabled);
    this.amount = clampFloat(amount, 0.0, 1.0);
    this.rangeDb = clampFloat(rangeDb, -40.0, -6.0);
  }

  startLearn() {
    this.learning = true;
    this.learnSamplesLeft = this.learnTotalSamples;
    this.learnSumSq.fill(0.0);
    this.learnProgress = 0.0;
  }

  getLearnProgress() {
    return this.learnProgress;
  }

  processStereo(bufL, bufR, numFrames) {
    if (!this.enabled && !this.learning) return;
    const minGain = dbToLinear(this.rangeDb * this.amount);

    for (let i = 0; i < numFrames; i++) {
      const inL = sanitizeSample(bufL[i]);
      const inR = sanitizeSample(bufR[i]);
      let sumRawL = 0.0;
      let sumRawR = 0.0;
      let sumWetL = 0.0;
      let sumWetR = 0.0;
      let gainSum = 0.0;

      for (let b = 0; b < 6; b++) {
        const [bL, bR] = this.bands[b].processFrame(inL, inR);
        if (this.learning) {
          this.learnSumSq[b] += 0.5 * (bL * bL + bR * bR);
        }

        const level = Math.max(Math.abs(bL), Math.abs(bR));
        const eCoeff = level > this.bandEnv[b] ? this.envAttack : this.envRelease;
        this.bandEnv[b] = eCoeff * this.bandEnv[b] + (1.0 - eCoeff) * level;

        if (this.enabled && !this.learning) {
          if (this.bandEnv[b] > 1e-6 && this.bandEnv[b] < this.noiseFloor[b] * 1.15) {
            this.noiseFloor[b] =
              this.floorTrackCoeff * this.noiseFloor[b] + (1.0 - this.floorTrackCoeff) * this.bandEnv[b];
          } else if (!this.hasLearnedFloor && this.bandEnv[b] > this.noiseFloor[b] && this.bandEnv[b] < 0.06) {
            this.noiseFloor[b] = Math.min(
              0.06,
              this.floorRiseCoeff * this.noiseFloor[b] + (1.0 - this.floorRiseCoeff) * this.bandEnv[b]
            );
          }
          const thresh = Math.max(1e-5, this.noiseFloor[b]) * (1.35 + this.amount * 1.65);
          const upper = thresh * 2.4;
          let target = 1.0;
          if (this.bandEnv[b] <= thresh) {
            target = minGain;
          } else if (this.bandEnv[b] < upper) {
            const t = (this.bandEnv[b] - thresh) / Math.max(1e-6, upper - thresh);
            target = minGain + t * (1.0 - minGain);
          }
          const gCoeff = target > this.bandGain[b] ? this.gainOpenCoeff : this.gainCloseCoeff;
          this.bandGain[b] = gCoeff * this.bandGain[b] + (1.0 - gCoeff) * target;

          sumRawL += bL;
          sumRawR += bR;
          sumWetL += bL * this.bandGain[b];
          sumWetR += bR * this.bandGain[b];
          gainSum += this.bandGain[b];
        }
      }

      if (this.learning) {
        this.learnSamplesLeft--;
        if (this.learnSamplesLeft <= 0) {
          for (let b = 0; b < 6; b++) {
            const rms = Math.sqrt(this.learnSumSq[b] / this.learnTotalSamples);
            this.noiseFloor[b] = Math.max(1e-5, rms);
          }
          this.learning = false;
          this.hasLearnedFloor = true;
          this.learnProgress = 2.0;
        } else {
          const prog = 1.0 - this.learnSamplesLeft / this.learnTotalSamples;
          this.learnProgress = clampFloat(prog, 0.0, 0.99);
        }
      }

      if (this.enabled && !this.learning) {
        const avgGain = gainSum / 6.0;
        bufL[i] = sanitizeSample(sumWetL + (inL - sumRawL) * avgGain);
        bufR[i] = sanitizeSample(sumWetR + (inR - sumRawR) * avgGain);
      }
    }
  }
}

export class ChannelMeter {
  constructor() {
    this.sampleRate = 48000.0;
    this.holdLimitSamples = 72000;
    this.rmsAlpha = 0.001;
    this.holdDecayPerSample = 0.0001;
    this.rmsSqL = 0.0;
    this.rmsSqR = 0.0;
    this.heldL = 0.0;
    this.heldR = 0.0;
    this.holdCounterL = 0;
    this.holdCounterR = 0;
    this.peakL = 0.0;
    this.peakR = 0.0;
    this.rmsL = 0.0;
    this.rmsR = 0.0;
    this.holdL = 0.0;
    this.holdR = 0.0;
    this.clipped = false;
  }

  prepare(sampleRate) {
    this.sampleRate = Math.max(8000.0, sampleRate);
    this.holdLimitSamples = Math.trunc(1.5 * this.sampleRate);
    this.rmsAlpha = 1.0 - Math.exp(-1.0 / (0.05 * this.sampleRate));
    this.holdDecayPerSample = 1.0 - Math.exp(-1.0 / (0.4 * this.sampleRate));
    this.reset();
  }

  reset() {
    this.peakL = 0.0;
    this.peakR = 0.0;
    this.rmsL = 0.0;
    this.rmsR = 0.0;
    this.holdL = 0.0;
    this.holdR = 0.0;
    this.clipped = false;
    this.rmsSqL = 0.0;
    this.rmsSqR = 0.0;
    this.holdCounterL = 0;
    this.holdCounterR = 0;
    this.heldL = 0.0;
    this.heldR = 0.0;
  }

  resetClipAndHold() {
    this.clipped = false;
    this.heldL = 0.0;
    this.heldR = 0.0;
    this.holdL = 0.0;
    this.holdR = 0.0;
  }

  processStereo(bufL, bufR, numFrames) {
    let blockPeakL = 0.0;
    let blockPeakR = 0.0;
    let blockClip = false;

    for (let i = 0; i < numFrames; i++) {
      const al = Math.abs(sanitizeSample(bufL[i]));
      const ar = Math.abs(sanitizeSample(bufR[i]));
      if (al > blockPeakL) blockPeakL = al;
      if (ar > blockPeakR) blockPeakR = ar;
      if (al >= 0.995 || ar >= 0.995) blockClip = true;

      this.rmsSqL += this.rmsAlpha * (al * al - this.rmsSqL);
      this.rmsSqR += this.rmsAlpha * (ar * ar - this.rmsSqR);

      if (al >= this.heldL) {
        this.heldL = al;
        this.holdCounterL = this.holdLimitSamples;
      } else if (this.holdCounterL > 0) {
        this.holdCounterL--;
      } else {
        this.heldL = Math.max(al, this.heldL * (1.0 - this.holdDecayPerSample));
      }

      if (ar >= this.heldR) {
        this.heldR = ar;
        this.holdCounterR = this.holdLimitSamples;
      } else if (this.holdCounterR > 0) {
        this.holdCounterR--;
      } else {
        this.heldR = Math.max(ar, this.heldR * (1.0 - this.holdDecayPerSample));
      }
    }

    this.peakL = Math.max(blockPeakL, this.peakL * 0.72);
    this.peakR = Math.max(blockPeakR, this.peakR * 0.72);
    this.rmsL = Math.sqrt(Math.max(0.0, this.rmsSqL));
    this.rmsR = Math.sqrt(Math.max(0.0, this.rmsSqR));
    this.holdL = this.heldL;
    this.holdR = this.heldR;
    if (blockClip) this.clipped = true;
  }
}

export class SampleEngine {
  static get kNumPads() {
    return 64;
  }
  static get kMaxVoices() {
    return 16;
  }

  constructor() {
    this.sampleRate = 48000;
    this.fadeLength = 240;
    this.starterInitialized = false;
    this.slots = [];
    for (let i = 0; i < 64; i++) {
      this.slots.push({ pcmL: null, pcmR: null, frames: 0, volume: 1.0, mode: 0, chokeGroup: 0 });
    }
    this.voices = [];
    for (let v = 0; v < 16; v++) {
      this.voices.push({
        active: false,
        padIndex: -1,
        cursor: 0,
        fadingOut: false,
        fadeLeft: 0,
        fadeTotal: 240,
        pcmL: null,
        pcmR: null,
        frames: 0,
        volume: 1.0,
        mode: 0,
        chokeGroup: 0
      });
    }
    this.activePadSet = new Set();
  }

  prepare(sampleRate) {
    this.sampleRate = Math.max(8000, Math.trunc(sampleRate));
    this.fadeLength = Math.max(32, Math.trunc(0.005 * this.sampleRate));
    if (!this.starterInitialized) {
      this.initStarterKit(this.sampleRate);
      this.starterInitialized = true;
    }
  }

  setPadPcm(index, pcmL, pcmR) {
    if (index < 0 || index >= 64 || !pcmL || !pcmR || pcmL.length === 0) return;
    const len = Math.min(pcmL.length, pcmR.length);
    this.slots[index].pcmL = pcmL instanceof Float32Array ? pcmL : new Float32Array(pcmL);
    this.slots[index].pcmR = pcmR instanceof Float32Array ? pcmR : new Float32Array(pcmR);
    this.slots[index].frames = len;
  }

  clearPad(index) {
    if (index < 0 || index >= 64) return;
    this.slots[index].pcmL = null;
    this.slots[index].pcmR = null;
    this.slots[index].frames = 0;
    this.releasePad(index);
  }

  setPadParams(index, volume, mode, chokeGroup) {
    if (index < 0 || index >= 64) return;
    const slot = this.slots[index];
    slot.volume = clampFloat(volume, 0.0, 1.5);
    slot.mode = Math.max(0, Math.min(2, Math.trunc(mode)));
    slot.chokeGroup = Math.max(0, Math.min(4, Math.trunc(chokeGroup)));
  }

  triggerPad(index) {
    if (index < 0 || index >= 64) return;
    const slot = this.slots[index];
    if (!slot.pcmL || slot.frames <= 0) return;

    if (slot.mode === PadPlayMode.LOOP) {
      let alreadyLooping = false;
      for (const v of this.voices) {
        if (v.active && !v.fadingOut && v.padIndex === index) {
          v.fadingOut = true;
          v.fadeLeft = this.fadeLength;
          v.fadeTotal = this.fadeLength;
          alreadyLooping = true;
        }
      }
      if (alreadyLooping) return;
    }

    for (const v of this.voices) {
      if (!v.active || v.fadingOut) continue;
      if (v.padIndex === index || (slot.chokeGroup > 0 && v.chokeGroup === slot.chokeGroup)) {
        v.fadingOut = true;
        v.fadeLeft = this.fadeLength;
        v.fadeTotal = this.fadeLength;
      }
    }

    let target = this.voices.find((v) => !v.active) || this.voices[0];
    target.active = true;
    target.padIndex = index;
    target.cursor = 0;
    target.fadingOut = false;
    target.fadeLeft = 0;
    target.fadeTotal = this.fadeLength;
    target.pcmL = slot.pcmL;
    target.pcmR = slot.pcmR;
    target.frames = slot.frames;
    target.volume = slot.volume;
    target.mode = slot.mode;
    target.chokeGroup = slot.chokeGroup;
  }

  releasePad(index) {
    if (index < 0 || index >= 64) return;
    for (const v of this.voices) {
      if (v.active && !v.fadingOut && v.padIndex === index) {
        v.fadingOut = true;
        v.fadeLeft = this.fadeLength;
        v.fadeTotal = this.fadeLength;
      }
    }
  }

  stopAll() {
    for (const v of this.voices) {
      if (v.active && !v.fadingOut) {
        v.fadingOut = true;
        v.fadeLeft = this.fadeLength;
        v.fadeTotal = this.fadeLength;
      }
    }
  }

  restoreStarterKit() {
    for (const slot of this.slots) {
      slot.pcmL = null;
      slot.pcmR = null;
      slot.frames = 0;
      slot.volume = 1.0;
      slot.mode = 0;
      slot.chokeGroup = 0;
    }
    this.stopAll();
    this.activePadSet.clear();
    this.initStarterKit(this.sampleRate);
    this.starterInitialized = true;
  }

  getActiveIndices() {
    return Array.from(this.activePadSet);
  }

  storeSynthPad(index, sr, durationSec, gen) {
    const total = Math.max(64, Math.trunc(sr * durationSec));
    const L = new Float32Array(total);
    const R = new Float32Array(total);
    for (let i = 0; i < total; i++) {
      const [sL, sR] = gen(i, total, sr);
      L[i] = clampFloat(sL, -0.98, 0.98);
      R[i] = clampFloat(sR, -0.98, 0.98);
    }
    this.slots[index].pcmL = L;
    this.slots[index].pcmR = R;
    this.slots[index].frames = total;
  }

  initStarterKit(sampleRate) {
    const sr = Math.max(8000, sampleRate);
    // 0: Air Horn
    this.storeSynthPad(0, sr, 0.55, (i, total, s) => {
      const t = i / s;
      const env = Math.min(1.0, t / 0.01) * Math.exp(-t * 2.2);
      const f1 = 440.0 * (1.0 + 0.04 * Math.exp(-t * 25.0));
      const f2 = 554.37 * (1.0 + 0.04 * Math.exp(-t * 25.0));
      const s1 = 2.0 * ((t * f1) % 1.0) - 1.0;
      const s2 = 2.0 * ((t * f2) % 1.0) - 1.0;
      const v = (s1 * 0.5 + s2 * 0.45) * env * 0.45;
      return [v, v];
    });
    // 1: Rimshot
    this.storeSynthPad(1, sr, 0.18, (i, total, s) => {
      const t = i / s;
      const tone = Math.sin(2.0 * kPi * 1650.0 * t) * Math.exp(-t * 48.0);
      const body = Math.sin(2.0 * kPi * 420.0 * t) * Math.exp(-t * 32.0);
      const noise = hashNoise(i) * Math.exp(-t * 60.0);
      const v = (tone * 0.5 + body * 0.45 + noise * 0.35) * 0.7;
      return [v, v];
    });
    // 2: Applause
    this.storeSynthPad(2, sr, 1.4, (i, total, s) => {
      const t = i / s;
      const dur = total / s;
      const env = Math.min(1.0, t / 0.08) * Math.min(1.0, (dur - t) / 0.35);
      let clapsL = 0.0;
      let clapsR = 0.0;
      for (let k = 0; k < 5; k++) {
        const rate = 7.0 + k * 2.3;
        const phase = (t * rate + k * 0.19) % 1.0;
        const burst = Math.exp(-phase * 14.0);
        clapsL += hashNoise(i * 3 + k) * burst;
        clapsR += hashNoise(i * 5 + k + 17) * burst;
      }
      return [clapsL * env * 0.16, clapsR * env * 0.16];
    });
    // 3: Bell Ding
    this.storeSynthPad(3, sr, 0.9, (i, total, s) => {
      const t = i / s;
      const v =
        (Math.sin(2.0 * kPi * 1318.5 * t) * Math.exp(-t * 4.5) +
          0.4 * Math.sin(2.0 * kPi * 2637.0 * t) * Math.exp(-t * 7.5) +
          0.2 * Math.sin(2.0 * kPi * 3951.0 * t) * Math.exp(-t * 10.0)) *
        0.45;
      return [v, v];
    });
    // 4: Buzzer
    this.storeSynthPad(4, sr, 0.45, (i, total, s) => {
      const t = i / s;
      const dur = total / s;
      const env = Math.min(1.0, t / 0.01) * Math.min(1.0, (dur - t) / 0.04);
      const sq1 = Math.sin(2.0 * kPi * 145.0 * t) >= 0.0 ? 1.0 : -1.0;
      const sq2 = Math.sin(2.0 * kPi * 151.0 * t) >= 0.0 ? 1.0 : -1.0;
      const v = (sq1 + sq2) * 0.22 * env;
      return [v, v];
    });
    // 5: Whoosh
    this.storeSynthPad(5, sr, 0.7, (i, total, s) => {
      const p = i / Math.max(1, total);
      const env = Math.sin(kPi * p);
      const tone = Math.sin(2.0 * kPi * (180.0 + 950.0 * p * p) * (i / s));
      const v = (hashNoise(i) * 0.55 + tone * 0.35) * env * 0.42;
      return [v * (0.8 + 0.2 * p), v * (1.0 - 0.2 * p)];
    });
    // 6: Sub Drop
    this.storeSynthPad(6, sr, 0.75, (i, total, s) => {
      const t = i / s;
      const phase = 2.0 * kPi * (42.0 * t - (135.0 / 11.0) * Math.exp(-t * 11.0));
      const env = Math.min(1.0, t / 0.004) * Math.exp(-t * 3.8);
      const v = Math.sin(phase) * env * 0.75;
      return [v, v];
    });
    // 7: Click Cue
    this.storeSynthPad(7, sr, 0.08, (i, total, s) => {
      const t = i / s;
      const v = Math.sin(2.0 * kPi * 1000.0 * t) * Math.exp(-t * 75.0) * 0.65;
      return [v, v];
    });
  }

  render(outL, outR, numFrames) {
    outL.fill(0.0, 0, numFrames);
    outR.fill(0.0, 0, numFrames);
    this.activePadSet.clear();

    for (const v of this.voices) {
      if (!v.active || !v.pcmL || v.frames === 0) continue;

      for (let i = 0; i < numFrames; i++) {
        if (v.cursor >= v.frames) {
          if (v.mode === PadPlayMode.LOOP && !v.fadingOut) {
            v.cursor = 0;
          } else {
            v.active = false;
            break;
          }
        }
        let sL = v.pcmL[v.cursor] * v.volume;
        let sR = v.pcmR[v.cursor] * v.volume;
        v.cursor++;

        if (v.fadingOut) {
          const g = v.fadeLeft / Math.max(1, v.fadeTotal);
          sL *= g;
          sR *= g;
          v.fadeLeft--;
          if (v.fadeLeft <= 0) {
            v.active = false;
            break;
          }
        }
        outL[i] += sL;
        outR[i] += sR;
      }
      if (v.active && v.padIndex >= 0) this.activePadSet.add(v.padIndex);
    }
  }
}

function createChannelRuntime(chIdx, sr) {
  const eq = new ChannelEq();
  eq.prepare(sr);
  const denoise = new VoiceDenoiser();
  denoise.prepare(sr);
  const gate = new NoiseGate();
  gate.prepare(sr);
  const comp = new Compressor();
  comp.prepare(sr);
  const reverb = new StereoReverb();
  reverb.prepare(sr);
  reverb.setWetOnly(chIdx === ChannelId.FX_BUS);
  const delay = new StereoDelay();
  delay.prepare(sr);
  delay.setWetOnly(chIdx === ChannelId.FX_BUS);
  const meter = new ChannelMeter();
  meter.prepare(sr);

  return {
    id: chIdx,
    gainDb: 0.0,
    faderDb: 0.0,
    pan: 0.0,
    mute: false,
    solo: false,
    phaseInvert: false,
    sendLevel: 0.0,
    sendPreFader: false,
    sendMute: false,
    eq,
    denoise,
    gate,
    comp,
    reverb,
    delay,
    meter
  };
}

export class MixDeckDspEngine {
  constructor(maxBlockFrames = 512) {
    this.sampleRate = 48000;
    this.maxBlockFrames = maxBlockFrames;
    this.micMonitorEnabled = false;
    this.appAudioActive = false;
    this.limiter = new SoftLimiter();
    this.sampleEngine = new SampleEngine();
    this.channels = [];
    this.bufsL = [];
    this.bufsR = [];
    this.reverbTmpL = new Float32Array(maxBlockFrames);
    this.reverbTmpR = new Float32Array(maxBlockFrames);
    this.delayTmpL = new Float32Array(maxBlockFrames);
    this.delayTmpR = new Float32Array(maxBlockFrames);

    for (let i = 0; i < 6; i++) {
      this.channels.push(createChannelRuntime(i, 48000));
      this.bufsL.push(new Float32Array(maxBlockFrames));
      this.bufsR.push(new Float32Array(maxBlockFrames));
    }
    this.prepare(48000);
  }

  prepare(sampleRate) {
    this.sampleRate = Math.max(8000, Math.trunc(sampleRate));
    this.limiter.prepare(this.sampleRate);
    this.sampleEngine.prepare(this.sampleRate);
    for (const ch of this.channels) {
      ch.eq.prepare(this.sampleRate);
      ch.denoise.prepare(this.sampleRate);
      ch.gate.prepare(this.sampleRate);
      ch.comp.prepare(this.sampleRate);
      ch.reverb.prepare(this.sampleRate);
      ch.delay.prepare(this.sampleRate);
      ch.meter.prepare(this.sampleRate);
    }
  }

  applyChannelConfig(cfg) {
    const ch = this.channels[cfg.id];
    if (!ch) return;
    ch.gainDb = clampFloat(cfg.gainDb ?? 0, -24, 24);
    ch.faderDb = clampFloat(cfg.faderDb ?? 0, -60, 12);
    ch.pan = clampFloat(cfg.pan ?? 0, -1, 1);
    ch.mute = Boolean(cfg.mute);
    ch.solo = Boolean(cfg.solo);
    ch.phaseInvert = Boolean(cfg.phaseInvert);
    ch.sendLevel = clampFloat(cfg.sendLevel ?? 0, 0, 1);
    ch.sendPreFader = Boolean(cfg.sendPreFader);
    ch.sendMute = Boolean(cfg.sendMute);
    ch.eq.setFilter(cfg.hpfEnabled, cfg.hpfFreqHz ?? 80, cfg.lpfEnabled, cfg.lpfFreqHz ?? 16000);
    ch.eq.setEq(cfg.eqEnabled ?? true, cfg.eqLowDb ?? 0, cfg.eqMidDb ?? 0, cfg.eqHighDb ?? 0);
    ch.denoise.setParams(cfg.denoiseEnabled, cfg.denoiseAmount ?? 0.65, cfg.denoiseRangeDb ?? -24);
    ch.gate.setParams(cfg.gateEnabled, cfg.gateThresholdDb ?? -42);
    ch.comp.setParams(
      cfg.compEnabled,
      cfg.compThresholdDb ?? -18,
      cfg.compRatio ?? 3,
      cfg.compMakeupDb ?? 0
    );
    ch.reverb.setParams(
      cfg.reverbEnabled,
      cfg.reverbType ?? ReverbType.HALL,
      cfg.reverbRoom ?? 0.68,
      cfg.reverbDamp ?? 0.35,
      cfg.reverbWet ?? 0.36
    );
    ch.delay.setParams(
      cfg.delayEnabled,
      cfg.delayTimeMs ?? 280,
      cfg.delayFeedback ?? 0.35,
      cfg.delayPingPong ?? true,
      cfg.delayWet ?? 0.25
    );
  }

  setMicMonitorEnabled(enabled) {
    this.micMonitorEnabled = Boolean(enabled);
  }

  resetAllClips() {
    for (const ch of this.channels) {
      ch.meter.resetClipAndHold();
    }
  }

  ensureCapacity(numFrames) {
    if (numFrames <= this.maxBlockFrames) return;
    this.maxBlockFrames = numFrames;
    for (let i = 0; i < 6; i++) {
      this.bufsL[i] = new Float32Array(numFrames);
      this.bufsR[i] = new Float32Array(numFrames);
    }
    this.reverbTmpL = new Float32Array(numFrames);
    this.reverbTmpR = new Float32Array(numFrames);
    this.delayTmpL = new Float32Array(numFrames);
    this.delayTmpR = new Float32Array(numFrames);
  }

  /**
   * Processes one audio block from optional micL/micR, bgmL/bgmR, appL/appR into outL/outR.
   */
  processBlock({ micL = null, micR = null, bgmL = null, bgmR = null, appL = null, appR = null, outL, outR, numFrames }) {
    this.ensureCapacity(numFrames);
    const n = numFrames;

    // 0: MIC
    const mL = this.bufsL[0];
    const mR = this.bufsR[0];
    if (micL) {
      for (let i = 0; i < n; i++) {
        mL[i] = sanitizeSample(micL[i]);
        mR[i] = micR ? sanitizeSample(micR[i]) : mL[i];
      }
    } else {
      mL.fill(0.0, 0, n);
      mR.fill(0.0, 0, n);
    }

    // 1: PADS
    this.sampleEngine.render(this.bufsL[1], this.bufsR[1], n);

    // 2: BGM
    const bL = this.bufsL[2];
    const bR = this.bufsR[2];
    if (bgmL) {
      for (let i = 0; i < n; i++) {
        bL[i] = sanitizeSample(bgmL[i]);
        bR[i] = bgmR ? sanitizeSample(bgmR[i]) : bL[i];
      }
    } else {
      bL.fill(0.0, 0, n);
      bR.fill(0.0, 0, n);
    }

    // 3: APP
    const aL = this.bufsL[3];
    const aR = this.bufsR[3];
    let appPeak = 0.0;
    if (appL) {
      for (let i = 0; i < n; i++) {
        const sL = sanitizeSample(appL[i]);
        const sR = appR ? sanitizeSample(appR[i]) : sL;
        aL[i] = sL;
        aR[i] = sR;
        const p = Math.max(Math.abs(sL), Math.abs(sR));
        if (p > appPeak) appPeak = p;
      }
    } else {
      aL.fill(0.0, 0, n);
      aR.fill(0.0, 0, n);
    }
    this.appAudioActive = appPeak > 1e-4;

    // Clear FX_BUS and MASTER accumulators
    this.bufsL[4].fill(0.0, 0, n);
    this.bufsR[4].fill(0.0, 0, n);
    this.bufsL[5].fill(0.0, 0, n);
    this.bufsR[5].fill(0.0, 0, n);

    let anySolo = false;
    for (let c = 0; c < 5; c++) {
      if (this.channels[c].solo) anySolo = true;
    }

    // Strip processing for CH 0..3 -> MASTER & FX_BUS
    for (let c = 0; c < 4; c++) {
      const ch = this.channels[c];
      const chL = this.bufsL[c];
      const chR = this.bufsR[c];
      const gainLin = dbToLinear(ch.gainDb) * (ch.phaseInvert ? -1.0 : 1.0);
      if (Math.abs(gainLin - 1.0) > 1e-5) {
        for (let i = 0; i < n; i++) {
          chL[i] *= gainLin;
          chR[i] *= gainLin;
        }
      }

      if (c === ChannelId.MIC) {
        ch.denoise.processStereo(chL, chR, n);
        ch.gate.processStereo(chL, chR, n);
      }
      ch.eq.processStereo(chL, chR, n);
      ch.comp.processStereo(chL, chR, n);
      if (c === ChannelId.MIC) {
        ch.reverb.processStereo(chL, chR, n);
        ch.delay.processStereo(chL, chR, n);
      }

      const faderLin = dbToLinear(ch.faderDb);
      const panL = equalPowerPanL(ch.pan);
      const panR = equalPowerPanR(ch.pan);
      const effMute = resolveEffectiveMute(ch, anySolo);

      // FX Send (pre or post fader)
      if (!ch.sendMute && ch.sendLevel > 0.001 && !effMute) {
        const sendScalar = ch.sendLevel * (ch.sendPreFader ? 1.0 : faderLin);
        const fxL = this.bufsL[4];
        const fxR = this.bufsR[4];
        for (let i = 0; i < n; i++) {
          fxL[i] += chL[i] * sendScalar;
          fxR[i] += chR[i] * sendScalar;
        }
      }

      // Apply fader + pan to post-fader strip buffers for metering
      for (let i = 0; i < n; i++) {
        chL[i] *= faderLin * panL;
        chR[i] *= faderLin * panR;
      }
      ch.meter.processStereo(chL, chR, n);

      if (effMute) continue;
      if (c === ChannelId.MIC && !this.micMonitorEnabled) continue;

      const mstL = this.bufsL[5];
      const mstR = this.bufsR[5];
      for (let i = 0; i < n; i++) {
        mstL[i] += chL[i];
        mstR[i] += chR[i];
      }
    }

    // CH 4 FX BUS wet return
    const fxCh = this.channels[ChannelId.FX_BUS];
    const fxL = this.bufsL[4];
    const fxR = this.bufsR[4];
    const revOn = fxCh.reverb.isEnabled();
    const dlyOn = fxCh.delay.isEnabled();

    if (revOn && dlyOn) {
      this.reverbTmpL.set(fxL.subarray(0, n));
      this.reverbTmpR.set(fxR.subarray(0, n));
      this.delayTmpL.set(fxL.subarray(0, n));
      this.delayTmpR.set(fxR.subarray(0, n));
      fxCh.reverb.processStereo(this.reverbTmpL, this.reverbTmpR, n);
      fxCh.delay.processStereo(this.delayTmpL, this.delayTmpR, n);
      for (let i = 0; i < n; i++) {
        fxL[i] = this.reverbTmpL[i] + this.delayTmpL[i];
        fxR[i] = this.reverbTmpR[i] + this.delayTmpR[i];
      }
    } else if (revOn) {
      fxCh.reverb.processStereo(fxL, fxR, n);
    } else if (dlyOn) {
      fxCh.delay.processStereo(fxL, fxR, n);
    } else {
      fxL.fill(0.0, 0, n);
      fxR.fill(0.0, 0, n);
    }

    fxCh.eq.processStereo(fxL, fxR, n);
    const fxFader = dbToLinear(fxCh.faderDb);
    const fxPanL = equalPowerPanL(fxCh.pan);
    const fxPanR = equalPowerPanR(fxCh.pan);
    for (let i = 0; i < n; i++) {
      fxL[i] *= fxFader * fxPanL;
      fxR[i] *= fxFader * fxPanR;
    }
    fxCh.meter.processStereo(fxL, fxR, n);

    const fxMute = resolveEffectiveMute(fxCh, anySolo);
    if (!fxMute && !(anySolo && !fxCh.solo)) {
      const mstL = this.bufsL[5];
      const mstR = this.bufsR[5];
      for (let i = 0; i < n; i++) {
        mstL[i] += fxL[i];
        mstR[i] += fxR[i];
      }
    }

    // CH 5 MASTER bus
    const mstCh = this.channels[ChannelId.MASTER];
    const mstL = this.bufsL[5];
    const mstR = this.bufsR[5];
    mstCh.eq.processStereo(mstL, mstR, n);
    mstCh.comp.processStereo(mstL, mstR, n);
    const mstGain = mstCh.mute ? 0.0 : dbToLinear(mstCh.faderDb);
    const mstPanL = equalPowerPanL(mstCh.pan);
    const mstPanR = equalPowerPanR(mstCh.pan);
    for (let i = 0; i < n; i++) {
      mstL[i] *= mstGain * mstPanL;
      mstR[i] *= mstGain * mstPanR;
    }
    this.limiter.processStereo(mstL, mstR, n);
    mstCh.meter.processStereo(mstL, mstR, n);

    for (let i = 0; i < n; i++) {
      outL[i] = mstL[i];
      outR[i] = mstR[i];
    }
  }

  getTelemetrySnapshot() {
    return {
      sampleRate: this.sampleRate,
      denoiseLearnProgress: this.channels[ChannelId.MIC].denoise.getLearnProgress(),
      appAudioActive: this.appAudioActive,
      activePads: this.sampleEngine.getActiveIndices(),
      channels: this.channels.map((ch) => ({
        peakL: ch.meter.peakL,
        peakR: ch.meter.peakR,
        rmsL: ch.meter.rmsL,
        rmsR: ch.meter.rmsR,
        holdL: ch.meter.holdL,
        holdR: ch.meter.holdR,
        clipped: ch.meter.clipped,
        compGrDb: ch.comp.getLastGainReductionDb()
      }))
    };
  }
}
