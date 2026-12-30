import { MixDeckDspEngine } from '../dsp/core.js';

class MixDeckWorkletProcessor extends AudioWorkletProcessor {
  constructor(options) {
    super(options);
    this.engine = new MixDeckDspEngine(512);
    this.engine.prepare(sampleRate);
    this.framesSincePost = 0;
    this.postIntervalFrames = Math.max(128, Math.trunc(sampleRate / 30));

    this.port.onmessage = (event) => {
      const msg = event.data;
      if (!msg || !msg.type) return;
      switch (msg.type) {
        case 'syncChannels':
          if (Array.isArray(msg.channels)) {
            for (const cfg of msg.channels) {
              this.engine.applyChannelConfig(cfg);
            }
          }
          break;
        case 'setChannel':
          if (msg.channel) this.engine.applyChannelConfig(msg.channel);
          break;
        case 'setMicMonitor':
          this.engine.setMicMonitorEnabled(msg.enabled);
          break;
        case 'triggerPad':
          this.engine.sampleEngine.triggerPad(msg.index);
          break;
        case 'releasePad':
          this.engine.sampleEngine.releasePad(msg.index);
          break;
        case 'stopAllPads':
          this.engine.sampleEngine.stopAll();
          break;
        case 'setPadParams':
          this.engine.sampleEngine.setPadParams(msg.index, msg.volume, msg.mode, msg.chokeGroup);
          break;
        case 'loadPadPcm':
          this.engine.sampleEngine.setPadPcm(msg.index, msg.left, msg.right);
          break;
        case 'clearPad':
          this.engine.sampleEngine.clearPad(msg.index);
          break;
        case 'restoreStarterKit':
          this.engine.sampleEngine.restoreStarterKit();
          break;
        case 'startDenoiseLearn':
          this.engine.channels[0]?.denoise.startLearn();
          break;
        case 'resetClips':
          this.engine.resetAllClips();
          break;
      }
    };
  }

  process(inputs, outputs) {
    const out = outputs[0];
    if (!out || out.length === 0) return true;
    const outL = out[0];
    const outR = out[1] || out[0];
    const numFrames = outL.length;

    const micIn = inputs[0] || [];
    const bgmIn = inputs[1] || [];
    const appIn = inputs[2] || [];

    this.engine.processBlock({
      micL: micIn[0] || null,
      micR: micIn[1] || micIn[0] || null,
      bgmL: bgmIn[0] || null,
      bgmR: bgmIn[1] || bgmIn[0] || null,
      appL: appIn[0] || null,
      appR: appIn[1] || appIn[0] || null,
      outL,
      outR,
      numFrames
    });

    this.framesSincePost += numFrames;
    if (this.framesSincePost >= this.postIntervalFrames) {
      this.framesSincePost = 0;
      this.port.postMessage({
        type: 'telemetry',
        data: this.engine.getTelemetrySnapshot()
      });
    }
    return true;
  }
}

registerProcessor('mixdeck-processor', MixDeckWorkletProcessor);
