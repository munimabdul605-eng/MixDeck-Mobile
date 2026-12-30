import { MixDeckDspEngine } from '../dsp/core.js';

export class WebAudioEngineController {
  constructor({ onTelemetry, onBgmState, onStatus }) {
    this.onTelemetry = onTelemetry;
    this.onBgmState = onBgmState;
    this.onStatus = onStatus;

    this.ctx = null;
    this.workletNode = null;
    this.fallbackScriptNode = null;
    this.fallbackDsp = null;

    this.micStream = null;
    this.micSource = null;
    this.appCaptureStream = null;
    this.appCaptureSource = null;

    this.bgmAudio = new Audio();
    this.bgmAudio.crossOrigin = 'anonymous';
    this.bgmAudio.preload = 'metadata';
    this.bgmSource = null;
    this.bgmObjectUrl = null;

    this.appTrackAudio = new Audio();
    this.appTrackAudio.crossOrigin = 'anonymous';
    this.appTrackAudio.preload = 'metadata';
    this.appTrackSource = null;
    this.appTrackObjectUrl = null;

    this.isRunning = false;
    this.selectedInputId = 'default';
    this.selectedOutputId = 'default';
    this.telemetryTimer = null;

    this.bindMediaElements();
  }

  bindMediaElements() {
    const emitBgm = () => {
      this.onBgmState?.({
        isPlaying: !this.bgmAudio.paused && !this.bgmAudio.ended,
        isLooping: this.bgmAudio.loop,
        positionSec: Number.isFinite(this.bgmAudio.currentTime) ? this.bgmAudio.currentTime : 0,
        durationSec: Number.isFinite(this.bgmAudio.duration) ? this.bgmAudio.duration : 0
      });
    };
    this.bgmAudio.addEventListener('timeupdate', emitBgm);
    this.bgmAudio.addEventListener('play', emitBgm);
    this.bgmAudio.addEventListener('pause', emitBgm);
    this.bgmAudio.addEventListener('ended', emitBgm);
    this.bgmAudio.addEventListener('loadedmetadata', emitBgm);
  }

  async ensureStarted(channels, micMonitorEnabled, pads) {
    if (this.isRunning && this.ctx) {
      if (this.ctx.state === 'suspended') {
        await this.ctx.resume();
      }
      return this.getEngineTelemetryMeta();
    }

    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) {
      throw new Error('Browser tidak mendukung Web Audio API.');
    }

    if (!this.ctx) {
      this.ctx = new AudioCtx({ latencyHint: 'interactive', sampleRate: 48000 });
    }
    if (this.ctx.state === 'suspended') {
      await this.ctx.resume();
    }

    if (!this.workletNode && !this.fallbackScriptNode) {
      if (this.ctx.audioWorklet) {
        try {
          await this.ctx.audioWorklet.addModule('./audio/mixdeck-worklet.js');
          this.workletNode = new AudioWorkletNode(this.ctx, 'mixdeck-processor', {
            numberOfInputs: 3,
            numberOfOutputs: 1,
            outputChannelCount: [2],
            channelCount: 2,
            channelCountMode: 'explicit'
          });
          this.workletNode.port.onmessage = (e) => {
            if (e.data?.type === 'telemetry') {
              this.onTelemetry?.({
                ...e.data.data,
                ...this.getEngineTelemetryMeta()
              });
            }
          };
          this.workletNode.connect(this.ctx.destination);
        } catch (err) {
          this.initScriptProcessorFallback();
        }
      } else {
        this.initScriptProcessorFallback();
      }

      if (!this.bgmSource) {
        this.bgmSource = this.ctx.createMediaElementSource(this.bgmAudio);
      }
      this.connectToInput(this.bgmSource, 1);

      if (!this.appTrackSource) {
        this.appTrackSource = this.ctx.createMediaElementSource(this.appTrackAudio);
      }
      this.connectToInput(this.appTrackSource, 2);
    }

    this.isRunning = true;
    this.syncChannels(channels);
    this.setMicMonitor(micMonitorEnabled);
    if (Array.isArray(pads)) {
      for (const p of pads) {
        this.setPadParams(p.index, p.volume, p.mode, p.chokeGroup);
        if (p.pcmL && p.pcmR) {
          this.loadPadPcm(p.index, p.pcmL, p.pcmR);
        }
      }
    }

    await this.applyOutputDevice(this.selectedOutputId);
    return this.getEngineTelemetryMeta();
  }

  initScriptProcessorFallback() {
    this.fallbackDsp = new MixDeckDspEngine(512);
    this.fallbackDsp.prepare(this.ctx.sampleRate || 48000);
    const merger = this.ctx.createChannelMerger(6);
    const proc = this.ctx.createScriptProcessor(512, 6, 2);
    this.fallbackInputs = {
      merger,
      micGain: this.ctx.createGain(),
      bgmGain: this.ctx.createGain(),
      appGain: this.ctx.createGain()
    };
    const splitterMic = this.ctx.createChannelSplitter(2);
    const splitterBgm = this.ctx.createChannelSplitter(2);
    const splitterApp = this.ctx.createChannelSplitter(2);
    this.fallbackInputs.micGain.connect(splitterMic);
    splitterMic.connect(merger, 0, 0);
    splitterMic.connect(merger, 1, 1);
    this.fallbackInputs.bgmGain.connect(splitterBgm);
    splitterBgm.connect(merger, 0, 2);
    splitterBgm.connect(merger, 1, 3);
    this.fallbackInputs.appGain.connect(splitterApp);
    splitterApp.connect(merger, 0, 4);
    splitterApp.connect(merger, 1, 5);

    proc.onaudioprocess = (ev) => {
      const inp = ev.inputBuffer;
      const out = ev.outputBuffer;
      this.fallbackDsp.processBlock({
        micL: inp.getChannelData(0),
        micR: inp.getChannelData(1),
        bgmL: inp.getChannelData(2),
        bgmR: inp.getChannelData(3),
        appL: inp.getChannelData(4),
        appR: inp.getChannelData(5),
        outL: out.getChannelData(0),
        outR: out.getChannelData(1),
        numFrames: out.length
      });
    };
    merger.connect(proc);
    proc.connect(this.ctx.destination);
    this.fallbackScriptNode = proc;

    this.telemetryTimer = window.setInterval(() => {
      if (this.isRunning && this.fallbackDsp) {
        this.onTelemetry?.({
          ...this.fallbackDsp.getTelemetrySnapshot(),
          ...this.getEngineTelemetryMeta()
        });
      }
    }, 33);
  }

  connectToInput(sourceNode, inputIndex) {
    if (!sourceNode) return;
    if (this.workletNode) {
      sourceNode.connect(this.workletNode, 0, inputIndex);
    } else if (this.fallbackInputs) {
      if (inputIndex === 0) sourceNode.connect(this.fallbackInputs.micGain);
      if (inputIndex === 1) sourceNode.connect(this.fallbackInputs.bgmGain);
      if (inputIndex === 2) sourceNode.connect(this.fallbackInputs.appGain);
    }
  }

  getEngineTelemetryMeta() {
    if (!this.ctx) {
      return { isRunning: false, sampleRate: 48000, estimatedLatencyMs: 0 };
    }
    const sr = this.ctx.sampleRate || 48000;
    const baseMs = (this.ctx.baseLatency || 0.01) * 1000;
    const outMs = (this.ctx.outputLatency || 0.005) * 1000;
    return {
      isRunning: this.isRunning,
      sampleRate: sr,
      estimatedLatencyMs: Math.round((baseMs + outMs) * 10) / 10
    };
  }

  async stopEngine() {
    this.isRunning = false;
    this.stopMicStream();
    this.stopAppCapture();
    if (this.ctx && this.ctx.state === 'running') {
      await this.ctx.suspend();
    }
    if (this.telemetryTimer) {
      clearInterval(this.telemetryTimer);
      this.telemetryTimer = null;
    }
  }

  async enableMicrophone(deviceId = this.selectedInputId) {
    if (!navigator.mediaDevices?.getUserMedia) {
      throw new Error('Browser tidak mendukung akses mikrofon (butuh HTTPS).');
    }
    this.stopMicStream();
    const audioConstraint = {
      echoCancellation: false,
      noiseSuppression: false,
      autoGainControl: false
    };
    if (deviceId && deviceId !== 'default') {
      audioConstraint.deviceId = { exact: deviceId };
    }
    this.micStream = await navigator.mediaDevices.getUserMedia({ audio: audioConstraint, video: false });
    if (this.ctx) {
      this.micSource = this.ctx.createMediaStreamSource(this.micStream);
      this.connectToInput(this.micSource, 0);
    }
    this.selectedInputId = deviceId || 'default';
    return true;
  }

  stopMicStream() {
    if (this.micSource) {
      try {
        this.micSource.disconnect();
      } catch (_) {}
      this.micSource = null;
    }
    if (this.micStream) {
      for (const track of this.micStream.getTracks()) track.stop();
      this.micStream = null;
    }
  }

  async startTabOrSystemAudioCapture() {
    if (!navigator.mediaDevices?.getDisplayMedia) {
      throw new Error(
        'Tangkap audio tab/aplikasi tidak didukung di browser HP ini. Gunakan muat file audio ke CH 3 APP atau pakai aplikasi Android MixDeck.'
      );
    }
    this.stopAppCapture();
    const stream = await navigator.mediaDevices.getDisplayMedia({
      audio: {
        echoCancellation: false,
        noiseSuppression: false,
        autoGainControl: false
      },
      video: true
    });
    for (const vt of stream.getVideoTracks()) {
      vt.stop();
    }
    if (stream.getAudioTracks().length === 0) {
      throw new Error('Sumber yang dipilih tidak membagikan audio. Centang Share tab/system audio.');
    }
    this.appCaptureStream = stream;
    stream.getAudioTracks()[0].addEventListener('ended', () => {
      this.stopAppCapture();
      this.onStatus?.('app_capture_ended');
    });
    if (this.ctx) {
      this.appCaptureSource = this.ctx.createMediaStreamSource(stream);
      this.connectToInput(this.appCaptureSource, 2);
    }
    return true;
  }

  stopAppCapture() {
    if (this.appCaptureSource) {
      try {
        this.appCaptureSource.disconnect();
      } catch (_) {}
      this.appCaptureSource = null;
    }
    if (this.appCaptureStream) {
      for (const t of this.appCaptureStream.getTracks()) t.stop();
      this.appCaptureStream = null;
    }
  }

  async listDevices() {
    if (!navigator.mediaDevices?.enumerateDevices) {
      return { inputs: [], outputs: [] };
    }
    const list = await navigator.mediaDevices.enumerateDevices();
    const inputs = list
      .filter((d) => d.kind === 'audioinput')
      .map((d, i) => ({
        id: d.deviceId || `in_${i}`,
        name: d.label || `Mikrofon ${i + 1}`,
        typeLabel: classifyDeviceLabel(d.label)
      }));
    const outputs = list
      .filter((d) => d.kind === 'audiooutput')
      .map((d, i) => ({
        id: d.deviceId || `out_${i}`,
        name: d.label || `Output Audio ${i + 1}`,
        typeLabel: classifyDeviceLabel(d.label)
      }));
    return { inputs, outputs };
  }

  async applyOutputDevice(deviceId) {
    this.selectedOutputId = deviceId || 'default';
    if (this.ctx && typeof this.ctx.setSinkId === 'function' && deviceId && deviceId !== 'default') {
      try {
        await this.ctx.setSinkId(deviceId);
        return true;
      } catch (_) {
        return false;
      }
    }
    return false;
  }

  async decodeAudioFile(file) {
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    const decoderCtx = this.ctx || new AudioCtx({ sampleRate: 48000 });
    const raw = await file.arrayBuffer();
    const decoded = await decoderCtx.decodeAudioData(raw);
    const maxFrames = Math.min(decoded.length, decoded.sampleRate * 30);
    const left = decoded.getChannelData(0).slice(0, maxFrames);
    const right = decoded.numberOfChannels > 1 ? decoded.getChannelData(1).slice(0, maxFrames) : left.slice();
    if (!this.ctx) {
      decoderCtx.close().catch(() => {});
    }
    return { left, right, sampleRate: decoded.sampleRate, durationSec: maxFrames / decoded.sampleRate };
  }

  loadBgmFile(file) {
    if (this.bgmObjectUrl) URL.revokeObjectURL(this.bgmObjectUrl);
    this.bgmObjectUrl = URL.createObjectURL(file);
    this.bgmAudio.src = this.bgmObjectUrl;
    this.bgmAudio.load();
  }

  loadAppChannelFile(file) {
    if (this.appTrackObjectUrl) URL.revokeObjectURL(this.appTrackObjectUrl);
    this.appTrackObjectUrl = URL.createObjectURL(file);
    this.appTrackAudio.src = this.appTrackObjectUrl;
    this.appTrackAudio.load();
    this.appTrackAudio.play().catch(() => {});
  }

  toggleBgmPlay() {
    if (!this.bgmAudio.src) return false;
    if (this.bgmAudio.paused) {
      this.bgmAudio.play().catch(() => {});
      return true;
    }
    this.bgmAudio.pause();
    return false;
  }

  setBgmLoop(loop) {
    this.bgmAudio.loop = Boolean(loop);
  }

  seekBgm(norm) {
    if (!Number.isFinite(this.bgmAudio.duration) || this.bgmAudio.duration <= 0) return;
    this.bgmAudio.currentTime = Math.max(0, Math.min(1, norm)) * this.bgmAudio.duration;
  }

  postToWorklet(payload) {
    if (this.workletNode) {
      this.workletNode.port.postMessage(payload);
    }
  }

  syncChannels(channels) {
    this.postToWorklet({ type: 'syncChannels', channels });
    if (this.fallbackDsp) {
      for (const ch of channels) this.fallbackDsp.applyChannelConfig(ch);
    }
  }

  setChannel(channel) {
    this.postToWorklet({ type: 'setChannel', channel });
    if (this.fallbackDsp) this.fallbackDsp.applyChannelConfig(channel);
  }

  setMicMonitor(enabled) {
    this.postToWorklet({ type: 'setMicMonitor', enabled });
    if (this.fallbackDsp) this.fallbackDsp.setMicMonitorEnabled(enabled);
  }

  triggerPad(index) {
    this.postToWorklet({ type: 'triggerPad', index });
    if (this.fallbackDsp) this.fallbackDsp.sampleEngine.triggerPad(index);
  }

  releasePad(index) {
    this.postToWorklet({ type: 'releasePad', index });
    if (this.fallbackDsp) this.fallbackDsp.sampleEngine.releasePad(index);
  }

  stopAllPads() {
    this.postToWorklet({ type: 'stopAllPads' });
    if (this.fallbackDsp) this.fallbackDsp.sampleEngine.stopAll();
  }

  setPadParams(index, volume, mode, chokeGroup) {
    this.postToWorklet({ type: 'setPadParams', index, volume, mode, chokeGroup });
    if (this.fallbackDsp) this.fallbackDsp.sampleEngine.setPadParams(index, volume, mode, chokeGroup);
  }

  loadPadPcm(index, left, right) {
    this.postToWorklet({ type: 'loadPadPcm', index, left, right });
    if (this.fallbackDsp) this.fallbackDsp.sampleEngine.setPadPcm(index, left, right);
  }

  clearPad(index) {
    this.postToWorklet({ type: 'clearPad', index });
    if (this.fallbackDsp) this.fallbackDsp.sampleEngine.clearPad(index);
  }

  restoreStarterKit() {
    this.postToWorklet({ type: 'restoreStarterKit' });
    if (this.fallbackDsp) this.fallbackDsp.sampleEngine.restoreStarterKit();
  }

  startDenoiseLearn() {
    this.postToWorklet({ type: 'startDenoiseLearn' });
    if (this.fallbackDsp) this.fallbackDsp.channels[0]?.denoise.startLearn();
  }

  resetClips() {
    this.postToWorklet({ type: 'resetClips' });
    if (this.fallbackDsp) this.fallbackDsp.resetAllClips();
  }
}

function classifyDeviceLabel(label = '') {
  const low = label.toLowerCase();
  if (low.includes('usb') || low.includes('maono') || low.includes('focusrite') || low.includes('interface')) {
    return 'USB Audio / Mixer';
  }
  if (low.includes('bluetooth') || low.includes('airpods') || low.includes('tws')) {
    return 'Bluetooth';
  }
  if (low.includes('headset') || low.includes('headphone') || low.includes('wired')) {
    return 'Headset Kabel';
  }
  return 'Perangkat Sistem';
}
