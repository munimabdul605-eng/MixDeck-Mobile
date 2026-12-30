import assert from 'node:assert/strict';
import {
  ChannelId,
  PadPlayMode,
  ReverbType,
  MixDeckDspEngine,
  ChannelEq,
  VoiceDenoiser,
  NoiseGate,
  Compressor,
  StereoReverb,
  StereoDelay,
  SoftLimiter,
  SampleEngine,
  dbToLinear,
  linearToDb,
  faderPosToDb,
  dbToFaderPos,
  equalPowerPanL,
  equalPowerPanR,
  resolveEffectiveMute,
  formatDb,
  formatTimeSec
} from '../dsp/core.js';
import { BUILT_IN_MIXER_PRESETS } from '../state/store.js';

const SR = 48000;

function rms(buf) {
  let sum = 0;
  for (let i = 0; i < buf.length; i++) sum += buf[i] * buf[i];
  return Math.sqrt(sum / Math.max(1, buf.length));
}

function peak(buf) {
  let m = 0;
  for (let i = 0; i < buf.length; i++) {
    const a = Math.abs(buf[i]);
    if (a > m) m = a;
  }
  return m;
}

// 1. Math helpers parity
assert.equal(dbToLinear(-60), 0);
assert.ok(Math.abs(dbToLinear(0) - 1) < 1e-6);
assert.ok(Math.abs(linearToDb(0.5) - (-6.0206)) < 0.01);
assert.ok(Math.abs(faderPosToDb(dbToFaderPos(-12)) - (-12)) < 0.15);
assert.ok(Math.abs(faderPosToDb(dbToFaderPos(6)) - 6) < 0.15);
assert.ok(Math.abs(equalPowerPanL(0) - 1) < 1e-5);
assert.ok(Math.abs(equalPowerPanR(0) - 1) < 1e-5);
assert.equal(equalPowerPanL(1) < 0.01, true);
assert.equal(equalPowerPanR(-1) < 0.01, true);
assert.equal(resolveEffectiveMute({ id: ChannelId.MIC, mute: false, solo: false }, true), true);
assert.equal(resolveEffectiveMute({ id: ChannelId.MIC, mute: false, solo: true }, true), false);
assert.equal(resolveEffectiveMute({ id: ChannelId.MASTER, mute: false, solo: false }, true), false);
assert.equal(formatDb(-60), '-inf');
assert.equal(formatDb(3.5), '+3.5');
assert.equal(formatTimeSec(125), '02:05');

// 2. ChannelEq HPF cuts 40Hz rumble when set to 120Hz
{
  const eq = new ChannelEq();
  eq.prepare(SR);
  eq.setFilter(true, 120, false, 16000);
  eq.setEq(true, 0, 0, 0);
  const n = 4096;
  const L = new Float32Array(n);
  const R = new Float32Array(n);
  for (let i = 0; i < n; i++) {
    const s = Math.sin((2 * Math.PI * 40 * i) / SR) * 0.5;
    L[i] = s;
    R[i] = s;
  }
  const inRms = rms(L);
  eq.processStereo(L, R, n);
  const outRms = rms(L.subarray(1024));
  assert.ok(outRms < inRms * 0.3, `Expected HPF 120Hz to attenuate 40Hz: ${outRms} vs ${inRms}`);
}

// 3. VoiceDenoiser learn progress (0 -> 2.0) and steady noise attenuation
{
  const den = new VoiceDenoiser();
  den.prepare(SR);
  den.setParams(true, 0.9, -30);
  den.startLearn();
  const block = 512;
  const L = new Float32Array(block);
  const R = new Float32Array(block);
  let sawMid = false;
  for (let b = 0; b < 160; b++) {
    for (let i = 0; i < block; i++) {
      const s = Math.sin((2 * Math.PI * 300 * (b * block + i)) / SR) * 0.02;
      L[i] = s;
      R[i] = s;
    }
    den.processStereo(L, R, block);
    if (den.getLearnProgress() > 0 && den.getLearnProgress() < 1) sawMid = true;
  }
  assert.ok(sawMid, 'Expected mid learn progress between 0 and 1');
  assert.equal(den.getLearnProgress(), 2.0, 'Expected learn to complete with 2.0');

  const n = 8192;
  const nL = new Float32Array(n);
  const nR = new Float32Array(n);
  for (let i = 0; i < n; i++) {
    const s = Math.sin((2 * Math.PI * 300 * i) / SR) * 0.015;
    nL[i] = s;
    nR[i] = s;
  }
  const before = rms(nL);
  den.processStereo(nL, nR, n);
  const after = rms(nL.subarray(n / 2));
  assert.ok(after < before * 0.5, `Expected denoiser to attenuate learned noise: ${after} vs ${before}`);
}

// 4. NoiseGate hysteresis open/close
{
  const gate = new NoiseGate();
  gate.prepare(SR);
  gate.setParams(true, -20);
  const n = 16384;
  const L = new Float32Array(n).fill(0.01); // -40 dB below threshold
  const R = new Float32Array(n).fill(0.01);
  gate.processStereo(L, R, n);
  assert.ok(rms(L.subarray(12000)) < 0.001, 'Expected gate closed on quiet signal');

  const loudL = new Float32Array(2048).fill(0.5);
  const loudR = new Float32Array(2048).fill(0.5);
  gate.processStereo(loudL, loudR, 2048);
  assert.ok(rms(loudL.subarray(1024)) > 0.4, 'Expected gate open on loud signal');
}

// 5. Compressor soft-knee gain reduction
{
  const comp = new Compressor();
  comp.prepare(SR);
  comp.setParams(true, -18, 4, 0);
  const n = 4096;
  const L = new Float32Array(n);
  const R = new Float32Array(n);
  for (let i = 0; i < n; i++) {
    const s = Math.sin((2 * Math.PI * 440 * i) / SR) * 0.8;
    L[i] = s;
    R[i] = s;
  }
  comp.processStereo(L, R, n);
  assert.ok(comp.getLastGainReductionDb() > 2.0, `Expected GR > 2dB, got ${comp.getLastGainReductionDb()}`);
}

// 6. StereoReverb all 4 modes produce non-zero stereo tails and Cathedral > Room
{
  const measureTailEnergy = (mode) => {
    const rev = new StereoReverb();
    rev.prepare(SR);
    rev.setParams(true, mode, 0.8, 0.28, 0.8);
    const total = SR; // 1 second
    const L = new Float32Array(total);
    const R = new Float32Array(total);
    L[0] = 0.9;
    R[0] = 0.9;
    rev.processStereo(L, R, total);
    assert.ok(L.every(Number.isFinite) && R.every(Number.isFinite));
    return rms(L.subarray(SR / 2));
  };
  const roomTail = measureTailEnergy(ReverbType.ROOM);
  const plateTail = measureTailEnergy(ReverbType.PLATE);
  const hallTail = measureTailEnergy(ReverbType.HALL);
  const cathTail = measureTailEnergy(ReverbType.CATHEDRAL);
  assert.ok(roomTail > 1e-4 && plateTail > 1e-4 && hallTail > 1e-4 && cathTail > 1e-4);
  assert.ok(cathTail > roomTail, `Expected Cathedral tail (${cathTail}) > Room tail (${roomTail})`);
}

// 7. StereoDelay Ping-Pong separation
{
  const dly = new StereoDelay();
  dly.prepare(SR);
  dly.setWetOnly(true);
  dly.setParams(true, 100, 0.5, true, 1.0);
  const total = Math.trunc(SR * 0.35);
  const L = new Float32Array(total);
  const R = new Float32Array(total);
  L[0] = 1.0;
  dly.processStereo(L, R, total);
  assert.ok(peak(L.subarray(4700, 5200)) > 0.2, 'Expected first tap on L');
  assert.ok(peak(R.subarray(9500, 10200)) > 0.05, 'Expected ping-pong second tap on R');
}

// 8. SoftLimiter clamps loud peaks safely
{
  const lim = new SoftLimiter();
  lim.prepare(SR);
  const L = new Float32Array(1024).fill(4.0);
  const R = new Float32Array(1024).fill(-4.0);
  lim.processStereo(L, R, 1024);
  assert.ok(peak(L) < 0.996 && peak(R) < 0.996);
}

// 9. SampleEngine starter kit + choke + loop toggle + hold release
{
  const se = new SampleEngine();
  se.prepare(SR);
  const outL = new Float32Array(4096);
  const outR = new Float32Array(4096);
  for (let i = 0; i < 8; i++) {
    se.triggerPad(i);
    se.render(outL, outR, 4096);
    assert.ok(peak(outL) > 0.05, `Starter pad ${i} should be non-silent (peak=${peak(outL)})`);
    se.stopAll();
    se.render(outL, outR, 512);
  }

  // Loop toggle
  se.setPadParams(7, 1.0, PadPlayMode.LOOP, 0);
  se.triggerPad(7);
  se.render(outL, outR, 512);
  assert.ok(se.getActiveIndices().includes(7));
  se.triggerPad(7); // toggle off (fadeout)
  se.render(outL, outR, 512);
  assert.ok(!se.getActiveIndices().includes(7));

  // Choke group: triggering pad 4 (group 1) cuts pad 0 (group 1)
  se.setPadParams(0, 1.0, PadPlayMode.ONE_SHOT, 1);
  se.setPadParams(4, 1.0, PadPlayMode.ONE_SHOT, 1);
  se.triggerPad(0);
  se.render(outL, outR, 512);
  assert.ok(se.getActiveIndices().includes(0));
  se.triggerPad(4);
  se.render(outL, outR, 512);
  assert.ok(se.getActiveIndices().includes(4));
  assert.ok(!se.getActiveIndices().includes(0), 'Choke group 1 should stop pad 0');

  // Hold mode release
  se.setPadParams(3, 1.0, PadPlayMode.HOLD, 0);
  se.triggerPad(3);
  se.render(outL, outR, 512);
  assert.ok(se.getActiveIndices().includes(3));
  se.releasePad(3);
  se.render(outL, outR, 512);
  assert.ok(!se.getActiveIndices().includes(3), 'Hold release should stop pad 3');
}

// 10. MixDeckDspEngine NO MON isolation and MON ON routing
{
  const eng = new MixDeckDspEngine(512);
  eng.prepare(SR);
  eng.applyChannelConfig({ id: ChannelId.MIC, faderDb: 0, gainDb: 0, sendLevel: 0 });
  eng.applyChannelConfig({ id: ChannelId.FX_BUS, faderDb: -60, reverbEnabled: false, delayEnabled: false });
  eng.applyChannelConfig({ id: ChannelId.MASTER, faderDb: 0 });

  const mic = new Float32Array(512).fill(0.5);
  const outL = new Float32Array(512);
  const outR = new Float32Array(512);

  eng.setMicMonitorEnabled(false);
  eng.processBlock({ micL: mic, micR: mic, outL, outR, numFrames: 512 });
  assert.ok(peak(outL) < 1e-5, `NO MON should mute MIC from master, got ${peak(outL)}`);

  eng.setMicMonitorEnabled(true);
  eng.processBlock({ micL: mic, micR: mic, outL, outR, numFrames: 512 });
  assert.ok(peak(outL) > 0.3, `MON ON should route MIC to master, got ${peak(outL)}`);
}

// 11. Built-in presets integrity
assert.equal(BUILT_IN_MIXER_PRESETS.length, 6);
for (const p of BUILT_IN_MIXER_PRESETS) {
  assert.equal(p.channels.length, 6, `Preset ${p.id} must have 6 channels`);
  assert.ok(p.name && p.summary);
}

// 12. ChannelEq skips redundant coeff recalculation on unchanged parameters
{
  const eq = new ChannelEq();
  eq.prepare(SR);
  let filterUpdates = 0;
  let eqUpdates = 0;
  const origFilter = eq.updateFilterCoeffs.bind(eq);
  const origEq = eq.updateEqCoeffs.bind(eq);
  eq.updateFilterCoeffs = () => { filterUpdates++; origFilter(); };
  eq.updateEqCoeffs = () => { eqUpdates++; origEq(); };

  eq.setFilter(false, 80, false, 16000);
  eq.setEq(true, 0, 0, 0);
  assert.equal(filterUpdates, 0);
  assert.equal(eqUpdates, 0);

  eq.setFilter(true, 100, false, 16000);
  eq.setEq(true, 2.5, 0, -1.0);
  assert.equal(filterUpdates, 1);
  assert.equal(eqUpdates, 1);

  eq.setFilter(true, 100, false, 16000);
  eq.setEq(true, 2.5, 0, -1.0);
  assert.equal(filterUpdates, 1);
  assert.equal(eqUpdates, 1);
}

console.log('MixDeck Web DSP self-test PASSED (12 suites)');
