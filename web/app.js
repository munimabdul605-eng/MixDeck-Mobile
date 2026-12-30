import {
  ChannelId,
  PadPlayMode,
  ReverbType,
  clampFloat,
  dbToFaderPos,
  faderPosToDb,
  formatDb,
  formatTimeSec,
  linearToDb
} from './dsp/core.js';
import { WebAudioEngineController } from './audio/engine-controller.js';
import {
  BUILT_IN_MIXER_PRESETS,
  CHANNEL_META,
  PAD_COLOR_PRESETS,
  clearAllPadSamplesDb,
  defaultBookmarks,
  defaultChannels,
  defaultControlKeys,
  defaultPads,
  deletePadSampleDb,
  loadAllPadSamplesDb,
  loadCustomPresets,
  loadPersistedSession,
  loadSavedKits,
  saveCustomPresets,
  saveKitsList,
  savePadSampleDb,
  savePersistedSession
} from './state/store.js';

const REPO_SLUG = 'munimabdul605-eng/MixDeck-Mobile';

const persisted = loadPersistedSession();

const state = {
  activeTab: 'mixer',
  selectedPadBank: 0,
  padEditMode: false,
  channels: persisted?.channels?.length === 6 ? persisted.channels : defaultChannels(),
  pads: persisted?.pads?.length === 64 ? persisted.pads : defaultPads(),
  controlKeys: persisted?.controlKeys?.length === 4 ? persisted.controlKeys : defaultControlKeys(),
  bookmarks: Array.isArray(persisted?.bookmarks) && persisted.bookmarks.length > 0 ? persisted.bookmarks : defaultBookmarks(),
  activeKitName: persisted?.activeKitName || 'Starter Kit',
  activePresetName: persisted?.activePresetName || 'Default',
  customPresets: loadCustomPresets(),
  savedKits: loadSavedKits(),
  micPermissionGranted: false,
  micMonitorEnabled: false,
  appCaptureRunning: false,
  easyShowWeb: false,
  bgm: { fileName: 'Belum ada lagu BGM', isPlaying: false, isLooping: false, positionSec: 0, durationSec: 0 },
  appTrackName: null,
  telemetry: {
    isRunning: false,
    sampleRate: 48000,
    estimatedLatencyMs: 0,
    denoiseLearnProgress: -1,
    appAudioActive: false,
    activePads: [],
    channels: Array.from({ length: 6 }, () => ({
      peakL: 0, peakR: 0, rmsL: 0, rmsR: 0, holdL: 0, holdR: 0, clipped: false, compGrDb: 0
    }))
  },
  editingChannelId: null,
  fxTab: 'eq',
  editingPadIndex: null,
  pendingPadFileIndex: null,
  duckPreviousBgmDb: null,
  devices: { inputs: [], outputs: [] },
  selectedInputId: 'default',
  selectedOutputId: 'default',
  deferredInstallPrompt: null,
  latestRelease: null,
  latencyMode: persisted?.latencyMode || 'ultra'
};

const padCustomPcm = new Map();
let lastLearnProgress = -1;
let persistTimer = null;
const meterEls = [];
let padTileEls = [];

const controller = new WebAudioEngineController({
  onTelemetry: (tel) => {
    state.telemetry = { ...state.telemetry, ...tel };
    updateTelemetryUi();
  },
  onBgmState: (bgm) => {
    state.bgm = { ...state.bgm, ...bgm };
    updateBgmUi();
  },
  onStatus: (ev) => {
    if (ev === 'app_capture_ended') {
      state.appCaptureRunning = false;
      updateQuickButtons();
      showStatus('Tangkap audio tab/sistem dihentikan.');
    }
  }
});

// ---- DOM helpers ----
const $ = (id) => document.getElementById(id);

function showStatus(msg) {
  const banner = $('status-banner');
  $('status-banner-text').textContent = msg;
  banner.hidden = false;
}

function hideStatus() {
  $('status-banner').hidden = true;
}

function persistSession(immediate = false) {
  const flush = () => {
    persistTimer = null;
    savePersistedSession({
      activeKitName: state.activeKitName,
      activePresetName: state.activePresetName,
      latencyMode: state.latencyMode,
      channels: state.channels,
      pads: state.pads,
      controlKeys: state.controlKeys,
      bookmarks: state.bookmarks
    });
  };
  if (immediate) {
    if (persistTimer) {
      clearTimeout(persistTimer);
      persistTimer = null;
    }
    flush();
    return;
  }
  if (persistTimer) clearTimeout(persistTimer);
  persistTimer = window.setTimeout(flush, 350);
}

function padColorHex(colorId) {
  return (PAD_COLOR_PRESETS.find((c) => c.id === colorId) || PAD_COLOR_PRESETS[0]).hex;
}

// ---- Engine Actions ----
async function startEngineAndMic() {
  try {
    const padList = state.pads.map((p) => {
      const custom = padCustomPcm.get(p.index);
      return { ...p, pcmL: custom?.left, pcmR: custom?.right };
    });
    const meta = await controller.ensureStarted(state.channels, state.micMonitorEnabled, padList);
    state.telemetry = { ...state.telemetry, ...meta };

    if (!state.micPermissionGranted) {
      try {
        await controller.enableMicrophone(state.selectedInputId);
        state.micPermissionGranted = true;
        await refreshDevices();
      } catch (micErr) {
        showStatus(`Engine aktif tanpa mikrofon (${micErr.message}). Pads, BGM & FX tetap berjalan.`);
      }
    }
    updateEngineUi();
  } catch (err) {
    showStatus(err.message || 'Gagal menjalankan Web Audio Engine.');
  }
}

async function toggleEngine() {
  if (state.telemetry.isRunning) {
    await controller.stopEngine();
    state.telemetry.isRunning = false;
    state.appCaptureRunning = false;
    updateEngineUi();
  } else {
    await startEngineAndMic();
  }
}

async function ensureEngineReadyForPlay() {
  if (!state.telemetry.isRunning) {
    await startEngineAndMic();
  }
}

function updateChannel(chId, mutator) {
  state.channels = state.channels.map((ch) => (ch.id === chId ? mutator(ch) : ch));
  const updated = state.channels[chId];
  controller.setChannel(updated);
  persistSession();
  updateStripUi(chId);
  updateEasyFaderRow(chId);
}

function toggleMonitor() {
  state.micMonitorEnabled = !state.micMonitorEnabled;
  controller.setMicMonitor(state.micMonitorEnabled);
  updateQuickButtons();
  if (state.micMonitorEnabled) {
    showStatus('Monitor Mic ON: pakai headset/earphone agar speaker HP tidak feedback.');
  }
}

async function toggleAppCapture() {
  if (state.appCaptureRunning) {
    controller.stopAppCapture();
    state.appCaptureRunning = false;
    updateQuickButtons();
    return;
  }
  await ensureEngineReadyForPlay();
  try {
    await controller.startTabOrSystemAudioCapture();
    state.appCaptureRunning = true;
    updateQuickButtons();
    showStatus('Audio tab terhubung ke CH 3 APP.');
  } catch (err) {
    showStatus(err.message);
  }
}

// ---- Render Mixer Strips ----
function buildMixerRack() {
  const rack = $('mixer-strip-rack');
  rack.innerHTML = '';

  state.channels.forEach((ch, idx) => {
    const meta = CHANNEL_META[idx];
    const strip = document.createElement('div');
    strip.className = `channel-strip${idx === ChannelId.MASTER ? ' strip-master' : ''}`;
    strip.dataset.chId = String(idx);

    strip.innerHTML = `
      <span class="strip-title">${meta.label}</span>
      <span id="strip-db-${idx}" class="strip-db">${formatDb(ch.faderDb)} dB</span>
      <div class="fader-meter-well">
        <div
          id="fader-track-${idx}"
          class="fader-track"
          role="slider"
          tabindex="0"
          aria-label="Fader volume ${meta.label}"
          aria-valuemin="-60"
          aria-valuemax="12"
          aria-valuenow="${ch.faderDb.toFixed(1)}"
        >
          <div class="fader-rail"></div>
          <div id="fader-thumb-${idx}" class="fader-thumb${idx === ChannelId.MASTER ? ' master-thumb' : ''}"></div>
        </div>
        <div class="mini-meter-pair" aria-hidden="true">
          <div class="mini-meter-bar"><div id="meter-l-${idx}" class="mini-meter-fill"></div></div>
          <div class="mini-meter-bar"><div id="meter-r-${idx}" class="mini-meter-fill"></div></div>
        </div>
      </div>
      <div class="strip-btn-row">
        <button id="btn-mute-${idx}" type="button" class="btn-ms" aria-label="Mute ${meta.label}" aria-pressed="false">M</button>
        ${
          idx !== ChannelId.MASTER
            ? `<button id="btn-solo-${idx}" type="button" class="btn-ms" aria-label="Solo ${meta.label}" aria-pressed="false">S</button>`
            : ''
        }
      </div>
      <button id="btn-fx-${idx}" type="button" class="btn-fx">FX</button>
    `;

    rack.appendChild(strip);

    const track = $(`fader-track-${idx}`);
    let dragging = false;
    let trackRect = null;
    const setByPointerY = (clientY) => {
      const rect = trackRect || track.getBoundingClientRect();
      const norm = 1.0 - clampFloat((clientY - rect.top) / Math.max(1, rect.height), 0, 1);
      const db = Math.round(faderPosToDb(norm) * 2) / 2;
      updateChannel(idx, (c) => ({ ...c, faderDb: db }));
    };

    track.addEventListener('pointerdown', (e) => {
      dragging = true;
      trackRect = track.getBoundingClientRect();
      track.setPointerCapture(e.pointerId);
      setByPointerY(e.clientY);
    });
    track.addEventListener('pointermove', (e) => {
      if (dragging) setByPointerY(e.clientY);
    });
    const endDrag = () => {
      dragging = false;
      trackRect = null;
    };
    track.addEventListener('pointerup', endDrag);
    track.addEventListener('pointercancel', endDrag);
    track.addEventListener('dblclick', () => {
      updateChannel(idx, (c) => ({ ...c, faderDb: 0 }));
    });
    track.addEventListener('keydown', (e) => {
      if (e.key === 'ArrowUp' || e.key === 'ArrowRight') {
        e.preventDefault();
        updateChannel(idx, (c) => ({ ...c, faderDb: clampFloat(c.faderDb + 1.5, -60, 12) }));
      } else if (e.key === 'ArrowDown' || e.key === 'ArrowLeft') {
        e.preventDefault();
        updateChannel(idx, (c) => ({ ...c, faderDb: clampFloat(c.faderDb - 1.5, -60, 12) }));
      } else if (e.key === '0') {
        updateChannel(idx, (c) => ({ ...c, faderDb: 0 }));
      }
    });

    $(`btn-mute-${idx}`).addEventListener('click', () => {
      updateChannel(idx, (c) => ({ ...c, mute: !c.mute }));
    });

    const soloBtn = $(`btn-solo-${idx}`);
    if (soloBtn) {
      soloBtn.addEventListener('click', () => {
        updateChannel(idx, (c) => ({ ...c, solo: !c.solo }));
      });
    }

    $(`btn-fx-${idx}`).addEventListener('click', () => openFxDialog(idx));
    updateStripUi(idx);
  });
}

function updateStripUi(idx) {
  const ch = state.channels[idx];
  const dbEl = $(`strip-db-${idx}`);
  const thumb = $(`fader-thumb-${idx}`);
  const track = $(`fader-track-${idx}`);
  if (!ch || !thumb || !track) return;

  dbEl.textContent = `${formatDb(ch.faderDb)} dB`;
  const pos = dbToFaderPos(ch.faderDb);
  const trackH = track.clientHeight || 164;
  const topPx = (1.0 - pos) * (trackH - 18);
  thumb.style.top = `${topPx}px`;
  track.setAttribute('aria-valuenow', ch.faderDb.toFixed(1));

  const mBtn = $(`btn-mute-${idx}`);
  mBtn.classList.toggle('muted', ch.mute);
  mBtn.setAttribute('aria-pressed', String(ch.mute));

  const sBtn = $(`btn-solo-${idx}`);
  if (sBtn) {
    sBtn.classList.toggle('soloed', ch.solo);
    sBtn.setAttribute('aria-pressed', String(ch.solo));
  }
}

// ---- Render Pads & Easy Mode ----
function modeTag(mode) {
  if (mode === PadPlayMode.LOOP) return 'LOOP';
  if (mode === PadPlayMode.HOLD) return 'HOLD';
  return '1SHOT';
}

function renderPadGrid(targetEl, startIdx, count, compact = false) {
  targetEl.innerHTML = '';
  const activeSet = new Set(state.telemetry.activePads || []);

  for (let offset = 0; offset < count; offset++) {
    const idx = startIdx + offset;
    const pad = state.pads[idx];
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = `pad-tile${pad.hasAudio ? '' : ' empty-pad'}${activeSet.has(idx) ? ' playing' : ''}`;
    btn.dataset.padIdx = String(idx);

    const color = padColorHex(pad.colorId);
    const choke = pad.chokeGroup > 0 ? ` G${pad.chokeGroup}` : '';
    const metaLabel = pad.hasAudio ? `${modeTag(pad.mode)}${choke}` : 'KOSONG';

    btn.innerHTML = `
      <span class="pad-color-bar" style="background:${color}"></span>
      <span class="pad-label">${escapeHtml(pad.label)}</span>
      <span class="pad-meta">${metaLabel}</span>
    `;

    btn.addEventListener('pointerdown', async () => {
      if (!compact && state.padEditMode) {
        openPadEditor(idx);
        return;
      }
      if (!pad.hasAudio) {
        openPadEditor(idx);
        return;
      }
      await ensureEngineReadyForPlay();
      controller.triggerPad(idx);
      btn.classList.add('playing');
    });

    const releaseIfHold = () => {
      if (!state.padEditMode && pad.mode === PadPlayMode.HOLD && pad.hasAudio) {
        controller.releasePad(idx);
        btn.classList.remove('playing');
      }
    };
    btn.addEventListener('pointerup', releaseIfHold);
    btn.addEventListener('pointercancel', releaseIfHold);

    targetEl.appendChild(btn);
  }
}

function refreshAllPadGrids() {
  renderPadGrid($('pad-grid'), state.selectedPadBank * 16, 16, false);
  renderPadGrid($('easy-pad-grid'), 0, 8, true);
  padTileEls = Array.from(document.querySelectorAll('.pad-tile[data-pad-idx]'));
}

function buildEasyFaders() {
  const rack = $('easy-fader-rack');
  rack.innerHTML = '';
  state.channels.forEach((ch, idx) => {
    const meta = CHANNEL_META[idx];
    const row = document.createElement('div');
    row.className = 'easy-channel-row';
    row.innerHTML = `
      <div class="param-row">
        <label for="easy-slider-${idx}">${meta.shortLabel}</label>
        <span id="easy-db-${idx}" class="strip-db">${formatDb(ch.faderDb)} dB</span>
      </div>
      <input id="easy-slider-${idx}" type="range" min="0" max="1000" value="${Math.round(dbToFaderPos(ch.faderDb) * 1000)}">
    `;
    rack.appendChild(row);
    $(`easy-slider-${idx}`).addEventListener('input', (e) => {
      const db = Math.round(faderPosToDb(Number(e.target.value) / 1000) * 2) / 2;
      updateChannel(idx, (c) => ({ ...c, faderDb: db }));
    });
  });
}

function updateEasyFaderRow(idx) {
  const slider = $(`easy-slider-${idx}`);
  const dbEl = $(`easy-db-${idx}`);
  const ch = state.channels[idx];
  if (!slider || !dbEl || !ch) return;
  slider.value = String(Math.round(dbToFaderPos(ch.faderDb) * 1000));
  dbEl.textContent = `${formatDb(ch.faderDb)} dB`;
}

function renderControlKeys() {
  const container = $('easy-control-keys');
  container.innerHTML = '';
  state.controlKeys.forEach((ck) => {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'control-key-btn';
    btn.style.borderColor = padColorHex(ck.colorId);
    btn.textContent = ck.label;
    btn.addEventListener('click', () => triggerControlKey(ck.id));
    btn.addEventListener('contextmenu', (e) => {
      e.preventDefault();
      cycleControlKeyColor(ck.id);
    });
    container.appendChild(btn);
  });
}

function triggerControlKey(keyId) {
  if (keyId === 'mic_reverb') {
    const mic = state.channels[ChannelId.MIC];
    const next = !mic.reverbEnabled;
    updateChannel(ChannelId.MIC, (c) => ({ ...c, reverbEnabled: next }));
    showStatus(`Mic Reverb ${next ? 'ON' : 'OFF'}`);
  } else if (keyId === 'mic_gate') {
    const mic = state.channels[ChannelId.MIC];
    const next = !mic.gateEnabled;
    updateChannel(ChannelId.MIC, (c) => ({ ...c, gateEnabled: next }));
    showStatus(`Mic Noise Gate ${next ? 'ON' : 'OFF'}`);
  } else if (keyId === 'duck_bgm') {
    const bgm = state.channels[ChannelId.BGM];
    if (state.duckPreviousBgmDb == null) {
      state.duckPreviousBgmDb = bgm.faderDb;
      updateChannel(ChannelId.BGM, (c) => ({ ...c, faderDb: -18 }));
      showStatus('BGM Ducking aktif (-18 dB)');
    } else {
      const prev = state.duckPreviousBgmDb;
      state.duckPreviousBgmDb = null;
      updateChannel(ChannelId.BGM, (c) => ({ ...c, faderDb: prev }));
      showStatus('BGM dikembalikan ke level awal');
    }
  } else if (keyId === 'mute_mic') {
    const mic = state.channels[ChannelId.MIC];
    updateChannel(ChannelId.MIC, (c) => ({ ...c, mute: !c.mute }));
    showStatus(!mic.mute ? 'Mic Muted' : 'Mic Unmuted');
  }
}

function cycleControlKeyColor(keyId) {
  const ids = PAD_COLOR_PRESETS.map((c) => c.id);
  state.controlKeys = state.controlKeys.map((k) => {
    if (k.id !== keyId) return k;
    const next = ids[(ids.indexOf(k.colorId) + 1) % ids.length];
    return { ...k, colorId: next };
  });
  persistSession();
  renderControlKeys();
}

// ---- Web Player & YouTube Embed ----
function extractYouTubeEmbedUrl(input) {
  const raw = input.trim();
  try {
    const u = new URL(raw.startsWith('http') ? raw : `https://${raw}`);
    const host = u.hostname.toLowerCase();
    if (host === 'youtu.be') {
      const id = u.pathname.replace('/', '').split('/')[0];
      if (id) return `https://www.youtube-nocookie.com/embed/${encodeURIComponent(id)}?rel=0`;
    }
    if (host.includes('youtube.com')) {
      const v = u.searchParams.get('v');
      if (v) return `https://www.youtube-nocookie.com/embed/${encodeURIComponent(v)}?rel=0`;
      const parts = u.pathname.split('/').filter(Boolean);
      if ((parts[0] === 'shorts' || parts[0] === 'embed' || parts[0] === 'live') && parts[1]) {
        return `https://www.youtube-nocookie.com/embed/${encodeURIComponent(parts[1])}?rel=0`;
      }
      const list = u.searchParams.get('list');
      if (list) return `https://www.youtube-nocookie.com/embed/videoseries?list=${encodeURIComponent(list)}`;
    }
  } catch (_) {}
  return null;
}

function openWebInput(rawQueryOrUrl) {
  const q = rawQueryOrUrl.trim();
  if (!q) return;
  const embed = extractYouTubeEmbedUrl(q);
  const frame = $('yt-embed-frame');
  const empty = $('web-embed-empty');

  if (embed) {
    frame.src = embed;
    frame.hidden = false;
    empty.hidden = true;
    showStatus('Video YouTube dimuat ke pemutar embed. Untuk audio masuk mixer di desktop, tekan Tangkap Audio Tab.');
    return;
  }

  let targetUrl = q;
  if (!q.includes('.') || q.includes(' ')) {
    targetUrl = `https://www.youtube.com/results?search_query=${encodeURIComponent(q)}`;
  } else if (!/^https?:\/\//i.test(q)) {
    targetUrl = `https://${q}`;
  }
  window.open(targetUrl, '_blank', 'noopener');
  showStatus('Situs dibuka di tab baru (browser memblokir embed halaman penuh YouTube non-video).');
}

function renderBookmarks() {
  const bar = $('bookmark-bar');
  bar.innerHTML = '';
  state.bookmarks.forEach((bm) => {
    const wrap = document.createElement('div');
    wrap.style.display = 'inline-flex';
    wrap.style.gap = '4px';

    const openBtn = document.createElement('button');
    openBtn.type = 'button';
    openBtn.className = 'btn-secondary';
    openBtn.textContent = bm.title;
    openBtn.addEventListener('click', () => {
      $('web-url-input').value = bm.url;
      window.open(bm.url, '_blank', 'noopener');
    });

    const delBtn = document.createElement('button');
    delBtn.type = 'button';
    delBtn.className = 'btn-secondary';
    delBtn.textContent = 'x';
    delBtn.setAttribute('aria-label', `Hapus bookmark ${bm.title}`);
    delBtn.addEventListener('click', () => {
      state.bookmarks = state.bookmarks.filter((item) => item.url !== bm.url);
      persistSession();
      renderBookmarks();
    });

    wrap.appendChild(openBtn);
    wrap.appendChild(delBtn);
    bar.appendChild(wrap);
  });
}

// ---- Dialogs ----
function openFxDialog(chId) {
  state.editingChannelId = chId;
  const meta = CHANNEL_META[chId];
  $('fx-dialog-title').textContent = `${meta.label} FX & Dynamics`;
  renderFxDialogBody();
  $('dialog-fx').showModal();
}

function renderFxDialogBody() {
  const chId = state.editingChannelId;
  if (chId == null) return;
  const ch = state.channels[chId];
  const body = $('fx-dialog-body');
  body.innerHTML = '';

  const makeToggle = (label, checked, onChange) => {
    const row = document.createElement('div');
    row.className = 'param-row';
    const uid = `fx-chk-${Math.random().toString(36).slice(2, 8)}`;
    row.innerHTML = `<label for="${uid}">${label}</label><input id="${uid}" type="checkbox" ${checked ? 'checked' : ''}>`;
    row.querySelector('input').addEventListener('change', (e) => onChange(e.target.checked));
    return row;
  };

  const makeSlider = (label, valText, min, max, step, val, onInput) => {
    const wrap = document.createElement('div');
    const uid = `fx-rng-${Math.random().toString(36).slice(2, 8)}`;
    wrap.innerHTML = `
      <div class="param-row">
        <label for="${uid}">${label}</label>
        <span class="strip-db">${valText}</span>
      </div>
      <input id="${uid}" type="range" class="param-slider" min="${min}" max="${max}" step="${step}" value="${val}">
    `;
    const span = wrap.querySelector('.strip-db');
    wrap.querySelector('input').addEventListener('input', (e) => {
      const next = Number(e.target.value);
      span.textContent = onInput(next);
    });
    return wrap;
  };

  if (state.fxTab === 'eq') {
    const g1 = document.createElement('div');
    g1.className = 'param-group';
    g1.appendChild(
      makeSlider('Input Gain', `${formatDb(ch.gainDb)} dB`, -24, 24, 0.5, ch.gainDb, (v) => {
        updateChannel(chId, (c) => ({ ...c, gainDb: v }));
        return `${formatDb(v)} dB`;
      })
    );
    g1.appendChild(
      makeSlider('Stereo Pan', ch.pan.toFixed(2), -1, 1, 0.05, ch.pan, (v) => {
        updateChannel(chId, (c) => ({ ...c, pan: v }));
        return v.toFixed(2);
      })
    );
    g1.appendChild(makeToggle('Balik Fasa (Phase Invert)', ch.phaseInvert, (v) => updateChannel(chId, (c) => ({ ...c, phaseInvert: v }))));
    body.appendChild(g1);

    const g2 = document.createElement('div');
    g2.className = 'param-group';
    g2.appendChild(makeToggle('High-Pass Filter (HPF)', ch.hpfEnabled, (v) => updateChannel(chId, (c) => ({ ...c, hpfEnabled: v }))));
    g2.appendChild(
      makeSlider('HPF Frekuensi', `${Math.round(ch.hpfFreqHz)} Hz`, 20, 500, 5, ch.hpfFreqHz, (v) => {
        updateChannel(chId, (c) => ({ ...c, hpfFreqHz: v }));
        return `${Math.round(v)} Hz`;
      })
    );
    g2.appendChild(makeToggle('Low-Pass Filter (LPF)', ch.lpfEnabled, (v) => updateChannel(chId, (c) => ({ ...c, lpfEnabled: v }))));
    g2.appendChild(
      makeSlider('LPF Frekuensi', `${Math.round(ch.lpfFreqHz)} Hz`, 2000, 20000, 200, ch.lpfFreqHz, (v) => {
        updateChannel(chId, (c) => ({ ...c, lpfFreqHz: v }));
        return `${Math.round(v)} Hz`;
      })
    );
    g2.appendChild(makeToggle('3-Band Parametric EQ', ch.eqEnabled, (v) => updateChannel(chId, (c) => ({ ...c, eqEnabled: v }))));
    g2.appendChild(
      makeSlider('Low (100 Hz)', `${formatDb(ch.eqLowDb)} dB`, -12, 12, 0.5, ch.eqLowDb, (v) => {
        updateChannel(chId, (c) => ({ ...c, eqLowDb: v }));
        return `${formatDb(v)} dB`;
      })
    );
    g2.appendChild(
      makeSlider('Mid (1 kHz)', `${formatDb(ch.eqMidDb)} dB`, -12, 12, 0.5, ch.eqMidDb, (v) => {
        updateChannel(chId, (c) => ({ ...c, eqMidDb: v }));
        return `${formatDb(v)} dB`;
      })
    );
    g2.appendChild(
      makeSlider('High (8 kHz)', `${formatDb(ch.eqHighDb)} dB`, -12, 12, 0.5, ch.eqHighDb, (v) => {
        updateChannel(chId, (c) => ({ ...c, eqHighDb: v }));
        return `${formatDb(v)} dB`;
      })
    );
    body.appendChild(g2);

    if (chId !== ChannelId.FX_BUS && chId !== ChannelId.MASTER) {
      const g3 = document.createElement('div');
      g3.className = 'param-group';
      g3.appendChild(
        makeSlider('FX Bus Send Level', `${Math.round(ch.sendLevel * 100)}%`, 0, 1, 0.02, ch.sendLevel, (v) => {
          updateChannel(chId, (c) => ({ ...c, sendLevel: v }));
          return `${Math.round(v * 100)}%`;
        })
      );
      g3.appendChild(makeToggle('Pre-Fader Send', ch.sendPreFader, (v) => updateChannel(chId, (c) => ({ ...c, sendPreFader: v }))));
      g3.appendChild(makeToggle('Mute FX Send', ch.sendMute, (v) => updateChannel(chId, (c) => ({ ...c, sendMute: v }))));
      body.appendChild(g3);
    }
  } else if (state.fxTab === 'dyn') {
    if (chId === ChannelId.MIC) {
      const gDen = document.createElement('div');
      gDen.className = 'param-group';
      gDen.appendChild(makeToggle('Voice Denoise (Redam Kipas/AC)', ch.denoiseEnabled, (v) => updateChannel(chId, (c) => ({ ...c, denoiseEnabled: v }))));
      gDen.appendChild(
        makeSlider('Kekuatan Denoise', `${Math.round(ch.denoiseAmount * 100)}%`, 0, 1, 0.02, ch.denoiseAmount, (v) => {
          updateChannel(chId, (c) => ({ ...c, denoiseAmount: v }));
          return `${Math.round(v * 100)}%`;
        })
      );
      gDen.appendChild(
        makeSlider('Batas Redaman', `${Math.round(ch.denoiseRangeDb)} dB`, -40, -6, 1, ch.denoiseRangeDb, (v) => {
          updateChannel(chId, (c) => ({ ...c, denoiseRangeDb: v }));
          return `${Math.round(v)} dB`;
        })
      );
      const learnBtn = document.createElement('button');
      learnBtn.type = 'button';
      learnBtn.className = 'btn-primary';
      learnBtn.textContent = 'Learn Room Noise (Diam 1.5 detik)';
      learnBtn.addEventListener('click', async () => {
        await ensureEngineReadyForPlay();
        controller.startDenoiseLearn();
        showStatus('Merekam profil suara ruangan 1.5 detik...');
      });
      gDen.appendChild(learnBtn);
      body.appendChild(gDen);

      const gGate = document.createElement('div');
      gGate.className = 'param-group';
      gGate.appendChild(makeToggle('Noise Gate (Histeresis 4 dB)', ch.gateEnabled, (v) => updateChannel(chId, (c) => ({ ...c, gateEnabled: v }))));
      gGate.appendChild(
        makeSlider('Gate Threshold', `${Math.round(ch.gateThresholdDb)} dB`, -60, 0, 1, ch.gateThresholdDb, (v) => {
          updateChannel(chId, (c) => ({ ...c, gateThresholdDb: v }));
          return `${Math.round(v)} dB`;
        })
      );
      body.appendChild(gGate);
    }

    const gComp = document.createElement('div');
    gComp.className = 'param-group';
    gComp.appendChild(makeToggle('Soft-Knee Compressor', ch.compEnabled, (v) => updateChannel(chId, (c) => ({ ...c, compEnabled: v }))));
    gComp.appendChild(
      makeSlider('Comp Threshold', `${Math.round(ch.compThresholdDb)} dB`, -40, 0, 1, ch.compThresholdDb, (v) => {
        updateChannel(chId, (c) => ({ ...c, compThresholdDb: v }));
        return `${Math.round(v)} dB`;
      })
    );
    gComp.appendChild(
      makeSlider('Ratio', `${ch.compRatio.toFixed(1)}:1`, 1, 12, 0.2, ch.compRatio, (v) => {
        updateChannel(chId, (c) => ({ ...c, compRatio: v }));
        return `${v.toFixed(1)}:1`;
      })
    );
    gComp.appendChild(
      makeSlider('Makeup Gain', `${formatDb(ch.compMakeupDb)} dB`, 0, 18, 0.5, ch.compMakeupDb, (v) => {
        updateChannel(chId, (c) => ({ ...c, compMakeupDb: v }));
        return `${formatDb(v)} dB`;
      })
    );
    body.appendChild(gComp);
  } else {
    const gRev = document.createElement('div');
    gRev.className = 'param-group';
    gRev.appendChild(makeToggle('Studio Stereo Reverb', ch.reverbEnabled, (v) => updateChannel(chId, (c) => ({ ...c, reverbEnabled: v }))));

    const modeRow = document.createElement('div');
    modeRow.className = 'button-row-wrap';
    [
      ['Room', ReverbType.ROOM],
      ['Plate', ReverbType.PLATE],
      ['Hall', ReverbType.HALL],
      ['Cathedral', ReverbType.CATHEDRAL]
    ].forEach(([name, code]) => {
      const mBtn = document.createElement('button');
      mBtn.type = 'button';
      mBtn.className = `btn-secondary${ch.reverbType === code ? ' active-on' : ''}`;
      mBtn.textContent = name;
      mBtn.addEventListener('click', () => {
        updateChannel(chId, (c) => ({ ...c, reverbType: code }));
        renderFxDialogBody();
      });
      modeRow.appendChild(mBtn);
    });
    gRev.appendChild(modeRow);

    gRev.appendChild(
      makeSlider('Room Size', `${Math.round(ch.reverbRoom * 100)}%`, 0.05, 0.96, 0.02, ch.reverbRoom, (v) => {
        updateChannel(chId, (c) => ({ ...c, reverbRoom: v }));
        return `${Math.round(v * 100)}%`;
      })
    );
    gRev.appendChild(
      makeSlider('Damping', `${Math.round(ch.reverbDamp * 100)}%`, 0.05, 0.95, 0.02, ch.reverbDamp, (v) => {
        updateChannel(chId, (c) => ({ ...c, reverbDamp: v }));
        return `${Math.round(v * 100)}%`;
      })
    );
    gRev.appendChild(
      makeSlider('Reverb Wet', `${Math.round(ch.reverbWet * 100)}%`, 0, 1, 0.02, ch.reverbWet, (v) => {
        updateChannel(chId, (c) => ({ ...c, reverbWet: v }));
        return `${Math.round(v * 100)}%`;
      })
    );
    body.appendChild(gRev);

    const gDel = document.createElement('div');
    gDel.className = 'param-group';
    gDel.appendChild(makeToggle('Warm Stereo Delay', ch.delayEnabled, (v) => updateChannel(chId, (c) => ({ ...c, delayEnabled: v }))));
    gDel.appendChild(
      makeSlider('Waktu Delay', `${Math.round(ch.delayTimeMs)} ms`, 30, 1000, 10, ch.delayTimeMs, (v) => {
        updateChannel(chId, (c) => ({ ...c, delayTimeMs: v }));
        return `${Math.round(v)} ms`;
      })
    );
    gDel.appendChild(
      makeSlider('Feedback', `${Math.round(ch.delayFeedback * 100)}%`, 0, 0.85, 0.02, ch.delayFeedback, (v) => {
        updateChannel(chId, (c) => ({ ...c, delayFeedback: v }));
        return `${Math.round(v * 100)}%`;
      })
    );
    gDel.appendChild(makeToggle('Ping-Pong Stereo', ch.delayPingPong, (v) => updateChannel(chId, (c) => ({ ...c, delayPingPong: v }))));
    gDel.appendChild(
      makeSlider('Delay Wet', `${Math.round(ch.delayWet * 100)}%`, 0, 1, 0.02, ch.delayWet, (v) => {
        updateChannel(chId, (c) => ({ ...c, delayWet: v }));
        return `${Math.round(v * 100)}%`;
      })
    );
    body.appendChild(gDel);
  }
}

function openPresetsDialog() {
  renderPresetsList();
  $('dialog-presets').showModal();
}

function applyPreset(preset) {
  state.channels = preset.channels.map((ch) => ({ ...ch }));
  state.activePresetName = preset.name;
  controller.syncChannels(state.channels);
  persistSession();
  state.channels.forEach((_, idx) => {
    updateStripUi(idx);
    updateEasyFaderRow(idx);
  });
  $('active-preset-name').textContent = state.activePresetName;
  $('dialog-presets').close();
  showStatus(`Preset aktif: ${preset.name}`);
}

function renderPresetsList() {
  const list = $('presets-list');
  list.innerHTML = '';
  const all = [...BUILT_IN_MIXER_PRESETS, ...state.customPresets];
  all.forEach((p) => {
    const item = document.createElement('div');
    item.className = `modal-list-item${p.name === state.activePresetName ? ' active-item' : ''}`;
    item.innerHTML = `
      <div style="min-width:0">
        <strong>${escapeHtml(p.name)}</strong>
        <p class="hint-text">${escapeHtml(p.summary)}</p>
      </div>
      <div class="button-row-wrap">
        <button type="button" class="btn-secondary btn-apply-preset">Pakai</button>
        ${!p.isBuiltIn ? '<button type="button" class="btn-secondary btn-del-preset">Hapus</button>' : ''}
      </div>
    `;
    item.querySelector('.btn-apply-preset').addEventListener('click', () => applyPreset(p));
    const delBtn = item.querySelector('.btn-del-preset');
    if (delBtn) {
      delBtn.addEventListener('click', () => {
        state.customPresets = state.customPresets.filter((cp) => cp.id !== p.id);
        saveCustomPresets(state.customPresets);
        renderPresetsList();
      });
    }
    list.appendChild(item);
  });
}

function openPadEditor(idx) {
  state.editingPadIndex = idx;
  const pad = state.pads[idx];
  $('pad-dialog-title').textContent = `Edit Pad #${idx + 1}`;
  const body = $('pad-dialog-body');
  body.innerHTML = `
    <div class="param-group">
      <label for="pad-edit-label">Nama Pad</label>
      <input id="pad-edit-label" type="text" value="${escapeHtml(pad.label)}">

      <div class="param-row" style="margin-top:6px;">
        <label for="pad-edit-vol">Volume Pad</label>
        <span id="pad-edit-vol-val" class="strip-db">${Math.round(pad.volume * 100)}%</span>
      </div>
      <input id="pad-edit-vol" type="range" class="param-slider" min="0" max="1.5" step="0.05" value="${pad.volume}">

      <label for="pad-edit-mode">Mode Putar</label>
      <select id="pad-edit-mode">
        <option value="0" ${pad.mode === 0 ? 'selected' : ''}>One-Shot</option>
        <option value="1" ${pad.mode === 1 ? 'selected' : ''}>Loop Toggle</option>
        <option value="2" ${pad.mode === 2 ? 'selected' : ''}>Hold (Tahan)</option>
      </select>

      <label for="pad-edit-choke">Choke Group</label>
      <select id="pad-edit-choke">
        <option value="0" ${pad.chokeGroup === 0 ? 'selected' : ''}>Off</option>
        <option value="1" ${pad.chokeGroup === 1 ? 'selected' : ''}>Group 1</option>
        <option value="2" ${pad.chokeGroup === 2 ? 'selected' : ''}>Group 2</option>
        <option value="3" ${pad.chokeGroup === 3 ? 'selected' : ''}>Group 3</option>
        <option value="4" ${pad.chokeGroup === 4 ? 'selected' : ''}>Group 4</option>
      </select>

      <label for="pad-edit-color">Warna Pad</label>
      <select id="pad-edit-color">
        ${PAD_COLOR_PRESETS.map((c) => `<option value="${c.id}" ${c.id === pad.colorId ? 'selected' : ''}>${c.name}</option>`).join('')}
      </select>

      <div class="button-row-wrap" style="margin-top:8px;">
        <button id="btn-pad-import-audio" type="button" class="btn-primary">Impor Audio File</button>
        <button id="btn-pad-clear-audio" type="button" class="btn-secondary">Kosongkan Pad</button>
      </div>
    </div>
  `;

  const saveMeta = () => {
    const label = $('pad-edit-label').value.trim() || `Pad ${idx + 1}`;
    const volume = Number($('pad-edit-vol').value);
    const mode = Number($('pad-edit-mode').value);
    const chokeGroup = Number($('pad-edit-choke').value);
    const colorId = $('pad-edit-color').value;
    state.pads[idx] = { ...state.pads[idx], label, volume, mode, chokeGroup, colorId };
    controller.setPadParams(idx, volume, mode, chokeGroup);
    persistSession();
    refreshAllPadGrids();
  };

  $('pad-edit-label').addEventListener('change', saveMeta);
  $('pad-edit-vol').addEventListener('input', (e) => {
    $('pad-edit-vol-val').textContent = `${Math.round(Number(e.target.value) * 100)}%`;
    saveMeta();
  });
  $('pad-edit-mode').addEventListener('change', saveMeta);
  $('pad-edit-choke').addEventListener('change', saveMeta);
  $('pad-edit-color').addEventListener('change', saveMeta);
  $('btn-pad-import-audio').addEventListener('click', () => {
    state.pendingPadFileIndex = idx;
    $('file-pad-input').click();
  });
  $('btn-pad-clear-audio').addEventListener('click', async () => {
    state.pads[idx] = { ...state.pads[idx], hasAudio: false, isBuiltInStarter: false, customFileName: null };
    padCustomPcm.delete(idx);
    controller.clearPad(idx);
    await deletePadSampleDb(idx);
    persistSession();
    refreshAllPadGrids();
    $('dialog-pad').close();
  });

  $('dialog-pad').showModal();
}

function openKitsDialog() {
  renderKitsList();
  $('dialog-kits').showModal();
}

function renderKitsList() {
  const list = $('kits-list');
  list.innerHTML = '';
  if (state.savedKits.length === 0) {
    list.innerHTML = '<p class="muted-copy">Belum ada kit tersimpan. Simpan susunan pad & mixer Anda di atas.</p>';
    return;
  }
  state.savedKits.forEach((kit) => {
    const item = document.createElement('div');
    item.className = `modal-list-item${kit.kitName === state.activeKitName ? ' active-item' : ''}`;
    item.innerHTML = `
      <div><strong>${escapeHtml(kit.kitName)}</strong></div>
      <div class="button-row-wrap">
        <button type="button" class="btn-secondary btn-load-kit">Muat</button>
        <button type="button" class="btn-secondary btn-del-kit">Hapus</button>
      </div>
    `;
    item.querySelector('.btn-load-kit').addEventListener('click', () => {
      state.channels = kit.channels;
      state.pads = kit.pads;
      state.activeKitName = kit.kitName;
      controller.syncChannels(state.channels);
      persistSession();
      buildMixerRack();
      buildEasyFaders();
      refreshAllPadGrids();
      $('active-kit-name').textContent = state.activeKitName;
      $('dialog-kits').close();
    });
    item.querySelector('.btn-del-kit').addEventListener('click', () => {
      state.savedKits = state.savedKits.filter((k) => k.kitName !== kit.kitName);
      saveKitsList(state.savedKits);
      renderKitsList();
    });
    list.appendChild(item);
  });
}

// ---- Telemetry & Meters ----
function formatSampleRateLabel(sr) {
  return sr % 1000 === 0 ? `${sr / 1000}kHz` : `${(sr / 1000).toFixed(1)}kHz`;
}

function ensureMeterDomRefs() {
  const busContainer = $('bus-meter-list');
  if (busContainer.childElementCount !== 6) {
    busContainer.innerHTML = CHANNEL_META.map(
      (m, i) => `
      <div class="bus-row">
        <span class="strip-title">${m.label}</span>
        <div class="bus-bar-track"><div id="bus-fill-${i}" class="bus-bar-fill"></div></div>
        <span id="bus-db-${i}" class="mono-time">-inf dB</span>
      </div>`
    ).join('');
    meterEls.length = 0;
  }
  if (meterEls.length !== 6) {
    meterEls.length = 0;
    for (let i = 0; i < 6; i++) {
      meterEls.push({
        ml: $(`meter-l-${i}`),
        mr: $(`meter-r-${i}`),
        busFill: $(`bus-fill-${i}`),
        busDb: $(`bus-db-${i}`)
      });
    }
  }
}

function updateTelemetryUi() {
  const tel = state.telemetry;
  const latStr = tel.estimatedLatencyMs > 0 ? `${tel.estimatedLatencyMs.toFixed(1)}ms` : '--';
  $('top-telemetry').textContent = tel.isRunning
    ? `${formatSampleRateLabel(tel.sampleRate)} | ${latStr}`
    : 'Engine Off';

  ensureMeterDomRefs();

  tel.channels.forEach((m, i) => {
    const normL = clampFloat((linearToDb(m.peakL) + 60) / 60, 0, 1);
    const normR = clampFloat((linearToDb(m.peakR) + 60) / 60, 0, 1);
    const refs = meterEls[i];
    if (refs?.ml) refs.ml.style.transform = `scaleY(${normL.toFixed(3)})`;
    if (refs?.mr) refs.mr.style.transform = `scaleY(${normR.toFixed(3)})`;

    if (refs?.busFill && refs?.busDb) {
      const peak = Math.max(m.peakL, m.peakR);
      refs.busFill.style.transform = `scaleX(${Math.max(normL, normR).toFixed(3)})`;
      refs.busDb.textContent = `${formatDb(linearToDb(peak))} dB`;
    }
  });

  drawMasterCanvasMeter(tel.channels[ChannelId.MASTER]);
  const activeSet = new Set(tel.activePads || []);
  for (const tile of padTileEls) {
    tile.classList.toggle('playing', activeSet.has(Number(tile.dataset.padIdx)));
  }

  $('stat-sr').textContent = tel.isRunning ? `${tel.sampleRate} Hz` : '--';
  $('stat-lat').textContent = tel.isRunning && tel.estimatedLatencyMs > 0 ? `${tel.estimatedLatencyMs.toFixed(1)} ms` : '--';
  $('stat-cap').textContent = tel.appAudioActive ? 'LIVE' : 'IDLE';
  $('stat-engine').textContent = tel.isRunning ? (tel.engineMode === 'ScriptProcessor' ? 'FALLBACK' : 'WORKLET') : 'STOPPED';
  $('app-cap-badge').textContent = state.appCaptureRunning ? (tel.appAudioActive ? 'CAP LIVE' : 'CAP WAIT') : 'IDLE';
  $('meter-stopped-banner').hidden = tel.isRunning;

  const diag = $('audio-diag-line');
  if (diag) {
    if (!tel.isRunning) {
      diag.textContent = 'Nyalakan engine untuk membaca sample rate hardware, mode AudioWorklet, dan latensi browser. Di HP Android, Chrome menambahkan delay pipeline mic USB OTG; gunakan Android APK untuk monitor live terendah.';
    } else {
      const baseStr = tel.baseLatencyMs > 0 ? `${tel.baseLatencyMs.toFixed(1)}ms` : '--';
      const outStr = tel.outputLatencyMs > 0 ? `${tel.outputLatencyMs.toFixed(1)}ms` : '--';
      diag.textContent = `${tel.engineMode || 'AudioWorklet'} · ${tel.sampleRate} Hz · Base ${baseStr} · Out ${outStr}${tel.engineMode === 'ScriptProcessor' ? ' (Fallback main-thread aktif, pakai HTTPS agar AudioWorklet jalan)' : ''}`;
    }
  }

  if (tel.denoiseLearnProgress >= 2.0 && lastLearnProgress < 2.0) {
    controller.setChannel(state.channels[ChannelId.MIC]);
    showStatus('Profil suara bising ruangan berhasil dipelajari.');
  }
  lastLearnProgress = tel.denoiseLearnProgress;
}

function drawMasterCanvasMeter(mst) {
  const canvas = $('master-meter-canvas');
  if (!canvas || !mst) return;
  const g = canvas.getContext('2d');
  if (!g) return;
  const w = canvas.width;
  const h = canvas.height;
  g.clearRect(0, 0, w, h);

  const segs = 24;
  const drawLane = (label, peakLin, holdLin, y) => {
    const db = linearToDb(peakLin);
    const holdDb = linearToDb(holdLin);
    const norm = clampFloat((db + 60) / 60, 0, 1);
    const holdIdx = Math.min(segs - 1, Math.floor(clampFloat((holdDb + 60) / 60, 0, 1) * segs));

    g.fillStyle = '#9FB0C3';
    g.font = 'bold 13px IBM Plex Sans, sans-serif';
    g.fillText(label, 12, y + 20);

    const startX = 36;
    const totalW = w - 82;
    const segW = (totalW - (segs - 1) * 3) / segs;

    for (let s = 0; s < segs; s++) {
      const x = startX + s * (segW + 3);
      const frac = (s + 1) / segs;
      const lit = norm >= frac - 0.03 || (holdLin > 0.002 && s === holdIdx);
      let color = '#1D2530';
      if (lit) {
        if (s >= 21) color = '#EF4444';
        else if (s >= 16) color = '#F59E0B';
        else color = '#22C55E';
      }
      g.fillStyle = color;
      g.fillRect(x, y + 4, segW, 24);
    }

    g.fillStyle = mst.clipped ? '#EF4444' : '#64748B';
    g.fillRect(w - 36, y + 8, 22, 16);
  };

  drawLane('L', mst.peakL, mst.holdL, 18);
  drawLane('R', mst.peakR, mst.holdR, 68);
}

// ---- Status & Button UI Sync ----
function updateEngineUi() {
  const running = state.telemetry.isRunning;
  const topBtn = $('btn-engine-toggle');
  topBtn.textContent = running ? 'LIVE' : 'START';
  topBtn.classList.toggle('running', running);
  topBtn.setAttribute('aria-pressed', String(running));

  $('btn-audio-engine').textContent = running ? 'Hentikan Engine' : 'Nyalakan Engine';
  $('audio-engine-desc').textContent = running
    ? `Berjalan pada ${state.telemetry.sampleRate} Hz (${state.micPermissionGranted ? 'Mic siap' : 'Mode tanpa mic'}).`
    : 'Engine berhenti. Nyalakan engine untuk memproses Mic, Pads, BGM, dan Efek.';
  updateQuickButtons();
  updateTelemetryUi();
}

function updateQuickButtons() {
  const monLabel = state.micMonitorEnabled ? 'MON ON' : 'NO MON';
  ['btn-toggle-mon', 'btn-easy-mon'].forEach((id) => {
    const el = $(id);
    el.textContent = monLabel;
    el.classList.toggle('active-cyan', state.micMonitorEnabled);
    el.setAttribute('aria-pressed', String(state.micMonitorEnabled));
  });
  $('btn-audio-mon').textContent = `Monitor: ${state.micMonitorEnabled ? 'ON' : 'OFF'}`;
  $('btn-audio-mon').setAttribute('aria-pressed', String(state.micMonitorEnabled));

  const capLabel = state.appCaptureRunning ? 'CAP ON' : 'CAP OFF';
  ['btn-toggle-cap', 'btn-easy-cap'].forEach((id) => {
    const el = $(id);
    el.textContent = capLabel;
    el.classList.toggle('active-cyan', state.appCaptureRunning);
    el.setAttribute('aria-pressed', String(state.appCaptureRunning));
  });
  const webCap = $('btn-web-cap');
  webCap.setAttribute('aria-pressed', String(state.appCaptureRunning));
  webCap.textContent = state.appCaptureRunning ? 'Hentikan CAP Tab' : 'Tangkap Audio Tab (CAP)';
}

function updateBgmUi() {
  $('bgm-filename').textContent = state.bgm.fileName;
  const playLabel = state.bgm.isPlaying ? 'Jeda' : 'Putar';
  $('btn-bgm-play').textContent = playLabel;
  $('btn-easy-bgm').textContent = `${playLabel} BGM`;
  $('btn-bgm-loop').setAttribute('aria-pressed', String(state.bgm.isLooping));
  const dur = Math.max(0.01, state.bgm.durationSec);
  const sliderVal = state.bgm.durationSec > 0 ? Math.round((state.bgm.positionSec / dur) * 1000) : 0;
  $('bgm-seek').value = String(sliderVal);
  $('bgm-time').textContent = `${formatTimeSec(state.bgm.positionSec)} / ${formatTimeSec(state.bgm.durationSec)}`;
}

async function refreshDevices() {
  const { inputs, outputs } = await controller.listDevices();
  state.devices = { inputs, outputs };

  const inSel = $('select-input-device');
  inSel.innerHTML = `<option value="default">Default Mikrofon Sistem</option>` +
    inputs.map((d) => `<option value="${escapeHtml(d.id)}">${escapeHtml(d.name)} (${escapeHtml(d.typeLabel)})</option>`).join('');
  inSel.value = state.selectedInputId;

  const outSel = $('select-output-device');
  outSel.innerHTML = `<option value="default">Default Speaker / Headset Sistem</option>` +
    outputs.map((d) => `<option value="${escapeHtml(d.id)}">${escapeHtml(d.name)} (${escapeHtml(d.typeLabel)})</option>`).join('');
  outSel.value = state.selectedOutputId;
}

async function fetchLatestAndroidRelease() {
  const box = $('apk-release-box');
  box.innerHTML = '<p class="muted-copy">Memeriksa rilis terbaru di GitHub...</p>';
  try {
    const res = await fetch(`https://api.github.com/repos/${REPO_SLUG}/releases/latest`, {
      headers: { Accept: 'application/vnd.github+json' }
    });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const data = await res.json();
    const apk = (data.assets || []).find((a) => a.name?.endsWith('.apk') && !a.name.toLowerCase().includes('debug'))
      || (data.assets || []).find((a) => a.name?.endsWith('.apk'));
    if (!apk) throw new Error('Aset APK belum ditemukan.');

    const sizeMb = (apk.size / (1024 * 1024)).toFixed(1);
    const bodyMatch = (data.body || '').match(/SHA256[:\s=]+([0-9a-fA-F]{64})/i);
    const sha = (apk.digest || '').replace(/^sha256:/i, '') || (bodyMatch ? bodyMatch[1] : 'Tersedia di halaman rilis');

    box.innerHTML = `
      <div><strong>Versi Terbaru: ${escapeHtml(data.tag_name)}</strong> (${sizeMb} MB)</div>
      <p class="hint-text" style="word-break:break-all;">SHA256: ${escapeHtml(sha)}</p>
      <div class="button-row-wrap">
        <a class="apk-download-link" href="${escapeHtml(apk.browser_download_url)}" target="_blank" rel="noopener">Unduh ${escapeHtml(apk.name)}</a>
        <a class="btn-secondary" style="display:inline-flex;align-items:center;text-decoration:none;" href="${escapeHtml(data.html_url)}" target="_blank" rel="noopener">Catatan Rilis</a>
      </div>
    `;
  } catch (err) {
    box.innerHTML = `
      <p class="muted-copy">Tidak dapat memuat data otomatis (${escapeHtml(err.message)}).</p>
      <a class="apk-download-link" href="https://github.com/${REPO_SLUG}/releases/latest" target="_blank" rel="noopener">Buka Halaman Rilis MixDeck</a>
    `;
  }
}

function switchTab(tabName) {
  state.activeTab = tabName;
  document.querySelectorAll('.dock-btn').forEach((btn) => {
    const active = btn.dataset.tab === tabName;
    btn.classList.toggle('active', active);
    btn.setAttribute('aria-selected', String(active));
  });
  document.querySelectorAll('.tab-panel').forEach((panel) => {
    const show = panel.id === `panel-${tabName}`;
    panel.hidden = !show;
    panel.classList.toggle('active', show);
  });
}

function escapeHtml(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

// ---- Wire Events & Boot ----
function bindEvents() {
  document.querySelectorAll('.dock-btn').forEach((btn) => {
    btn.addEventListener('click', () => switchTab(btn.dataset.tab));
  });

  $('btn-top-apk').addEventListener('click', () => switchTab('audio'));
  $('btn-engine-toggle').addEventListener('click', toggleEngine);
  $('btn-audio-engine').addEventListener('click', toggleEngine);
  $('btn-meter-start').addEventListener('click', startEngineAndMic);
  $('btn-stop-all').addEventListener('click', () => controller.stopAllPads());
  $('btn-dismiss-status').addEventListener('click', hideStatus);

  $('btn-open-presets').addEventListener('click', openPresetsDialog);
  $('btn-easy-presets').addEventListener('click', openPresetsDialog);
  $('btn-audio-presets').addEventListener('click', openPresetsDialog);

  $('btn-toggle-mon').addEventListener('click', toggleMonitor);
  $('btn-easy-mon').addEventListener('click', toggleMonitor);
  $('btn-audio-mon').addEventListener('click', toggleMonitor);

  $('btn-toggle-cap').addEventListener('click', toggleAppCapture);
  $('btn-easy-cap').addEventListener('click', toggleAppCapture);
  $('btn-web-cap').addEventListener('click', toggleAppCapture);

  $('btn-reset-clips').addEventListener('click', () => controller.resetClips());
  $('btn-meter-reset-clip').addEventListener('click', () => controller.resetClips());

  $('btn-pick-bgm').addEventListener('click', () => $('file-bgm-input').click());
  $('file-bgm-input').addEventListener('change', async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    await ensureEngineReadyForPlay();
    await controller.loadBgmFile(file);
    state.bgm.fileName = file.name;
    updateBgmUi();
    controller.toggleBgmPlay();
  });

  $('btn-bgm-play').addEventListener('click', async () => {
    if (!state.bgm.fileName || state.bgm.fileName.startsWith('Belum ada')) {
      $('file-bgm-input').click();
      return;
    }
    await ensureEngineReadyForPlay();
    controller.toggleBgmPlay();
  });
  $('btn-easy-bgm').addEventListener('click', () => $('btn-bgm-play').click());
  $('btn-bgm-loop').addEventListener('click', () => {
    const next = !state.bgm.isLooping;
    controller.setBgmLoop(next);
    state.bgm.isLooping = next;
    updateBgmUi();
  });
  $('bgm-seek').addEventListener('input', (e) => controller.seekBgm(Number(e.target.value) / 1000));

  document.querySelectorAll('.btn-bank').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.selectedPadBank = Number(btn.dataset.bank);
      document.querySelectorAll('.btn-bank').forEach((b) => b.classList.toggle('active', b === btn));
      refreshAllPadGrids();
    });
  });

  $('btn-pad-edit').addEventListener('click', () => {
    state.padEditMode = !state.padEditMode;
    $('btn-pad-edit').setAttribute('aria-pressed', String(state.padEditMode));
    $('btn-pad-edit').classList.toggle('active-on', state.padEditMode);
    $('pad-edit-hint').hidden = !state.padEditMode;
  });

  $('btn-open-kits').addEventListener('click', openKitsDialog);
  $('btn-audio-kits').addEventListener('click', openKitsDialog);

  $('file-pad-input').addEventListener('change', async (e) => {
    const file = e.target.files?.[0];
    const idx = state.pendingPadFileIndex;
    state.pendingPadFileIndex = null;
    if (!file || idx == null) return;
    try {
      const { left, right } = await controller.decodeAudioFile(file);
      padCustomPcm.set(idx, { left, right });
      const cleanName = file.name.replace(/\.[^.]+$/, '').slice(0, 14);
      state.pads[idx] = { ...state.pads[idx], label: cleanName, hasAudio: true, isBuiltInStarter: false, customFileName: file.name };
      controller.loadPadPcm(idx, left, right);
      await savePadSampleDb(idx, left, right, file.name);
      persistSession();
      refreshAllPadGrids();
      if ($('dialog-pad').open) $('dialog-pad').close();
      showStatus(`Pad #${idx + 1} diisi audio: ${cleanName}`);
    } catch (err) {
      showStatus(`Gagal impor audio pad: ${err.message}`);
    }
  });

  $('btn-easy-view-toggle').addEventListener('click', () => {
    state.easyShowWeb = !state.easyShowWeb;
    $('easy-pads-box').hidden = state.easyShowWeb;
    $('easy-web-box').hidden = !state.easyShowWeb;
    $('btn-easy-view-toggle').textContent = state.easyShowWeb ? 'Mode: Web' : 'Mode: Pads';
  });
  $('btn-easy-open-web-tab').addEventListener('click', () => switchTab('web'));
  $('btn-easy-load-app-audio').addEventListener('click', () => $('file-app-input').click());

  $('web-nav-form').addEventListener('submit', (e) => {
    e.preventDefault();
    openWebInput($('web-url-input').value);
  });
  $('btn-web-paste').addEventListener('click', async () => {
    try {
      const txt = await navigator.clipboard.readText();
      if (txt) {
        $('web-url-input').value = txt;
        openWebInput(txt);
      }
    } catch (_) {
      showStatus('Izin clipboard ditolak browser. Tempel link secara manual di kotak URL.');
    }
  });
  $('btn-add-bookmark').addEventListener('click', () => {
    const title = $('bm-title-input').value.trim();
    const url = $('web-url-input').value.trim();
    if (!title || !url) return;
    state.bookmarks = [...state.bookmarks.filter((b) => b.url !== url), { title, url }];
    $('bm-title-input').value = '';
    persistSession();
    renderBookmarks();
  });
  $('btn-launch-yt').addEventListener('click', () => window.open('https://m.youtube.com', '_blank', 'noopener'));
  $('btn-launch-ytm').addEventListener('click', () => window.open('https://music.youtube.com', '_blank', 'noopener'));
  $('btn-launch-ymusic').addEventListener('click', () => {
    window.open('https://ymusic.io', '_blank', 'noopener');
    showStatus('Aplikasi YMusic Android dibuka di halaman unduhan/intent.');
  });

  $('btn-pick-app-audio').addEventListener('click', () => $('file-app-input').click());
  $('file-app-input').addEventListener('change', async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    await ensureEngineReadyForPlay();
    await controller.loadAppChannelFile(file);
    state.appTrackName = file.name;
    $('app-track-name').textContent = file.name;
    $('app-track-controls').hidden = false;
  });
  $('btn-app-track-toggle').addEventListener('click', () => {
    controller.toggleAppTrackPlay();
  });

  $('select-latency-mode').addEventListener('change', async (e) => {
    state.latencyMode = e.target.value;
    persistSession(true);
    const padList = state.pads.map((p) => {
      const custom = padCustomPcm.get(p.index);
      return { ...p, pcmL: custom?.left, pcmR: custom?.right };
    });
    const meta = await controller.setLatencyMode(state.latencyMode, {
      channels: state.channels,
      micMonitorEnabled: state.micMonitorEnabled,
      pads: padList,
      enableMic: state.micPermissionGranted
    });
    state.telemetry = { ...state.telemetry, ...meta };
    updateEngineUi();
  });

  $('btn-audio-mic').addEventListener('click', async () => {
    await ensureEngineReadyForPlay();
    if (!state.micPermissionGranted) {
      try {
        await controller.enableMicrophone(state.selectedInputId);
        state.micPermissionGranted = true;
        await refreshDevices();
        updateEngineUi();
      } catch (err) {
        showStatus(err.message);
      }
    }
  });

  $('btn-refresh-devices').addEventListener('click', refreshDevices);
  $('select-input-device').addEventListener('change', async (e) => {
    state.selectedInputId = e.target.value;
    if (state.telemetry.isRunning) {
      try {
        await controller.enableMicrophone(state.selectedInputId);
        state.micPermissionGranted = true;
      } catch (err) {
        showStatus(err.message);
      }
    }
  });
  $('select-output-device').addEventListener('change', async (e) => {
    state.selectedOutputId = e.target.value;
    const applied = await controller.applyOutputDevice(state.selectedOutputId);
    if (!applied && state.selectedOutputId !== 'default') {
      showStatus('Browser Anda belum mendukung pemindahan output langsung. Atur output Bluetooth/USB dari pengaturan HP.');
    }
  });

  $('btn-refresh-release').addEventListener('click', fetchLatestAndroidRelease);

  document.querySelectorAll('[data-close-dialog]').forEach((btn) => {
    btn.addEventListener('click', () => $(btn.dataset.closeDialog).close());
  });
  document.querySelectorAll('dialog.mixdeck-dialog').forEach((dlg) => {
    dlg.addEventListener('click', (e) => {
      if (e.target === dlg) dlg.close();
    });
  });
  document.querySelectorAll('.subtab-btn').forEach((btn) => {
    btn.addEventListener('click', () => {
      state.fxTab = btn.dataset.fxtab;
      document.querySelectorAll('.subtab-btn').forEach((b) => {
        const active = b === btn;
        b.classList.toggle('active', active);
        b.setAttribute('aria-selected', String(active));
      });
      renderFxDialogBody();
    });
  });

  $('btn-save-preset').addEventListener('click', () => {
    const name = $('new-preset-name').value.trim();
    if (!name) return;
    const newPreset = {
      id: `custom_${Date.now()}`,
      name,
      summary: 'Preset kustom tersimpan di browser',
      isBuiltIn: false,
      channels: state.channels.map((c) => ({ ...c }))
    };
    state.customPresets = [...state.customPresets.filter((p) => p.name !== name), newPreset];
    state.activePresetName = name;
    saveCustomPresets(state.customPresets);
    persistSession();
    $('new-preset-name').value = '';
    $('active-preset-name').textContent = name;
    renderPresetsList();
  });

  $('btn-save-kit').addEventListener('click', () => {
    const kitName = $('new-kit-name').value.trim();
    if (!kitName) return;
    const snap = {
      kitName,
      channels: state.channels.map((c) => ({ ...c })),
      pads: state.pads.map((p) => ({ ...p }))
    };
    state.savedKits = [...state.savedKits.filter((k) => k.kitName !== kitName), snap];
    state.activeKitName = kitName;
    saveKitsList(state.savedKits);
    persistSession();
    $('new-kit-name').value = '';
    $('active-kit-name').textContent = kitName;
    renderKitsList();
  });

  $('btn-restore-starter').addEventListener('click', async () => {
    state.pads = defaultPads();
    state.activeKitName = 'Starter Kit';
    padCustomPcm.clear();
    await clearAllPadSamplesDb();
    controller.restoreStarterKit();
    persistSession();
    refreshAllPadGrids();
    $('active-kit-name').textContent = 'Starter Kit';
    $('dialog-kits').close();
    showStatus('Starter Kit bawaan dipulihkan.');
  });

  window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault();
    state.deferredInstallPrompt = e;
    $('btn-pwa-install').hidden = false;
  });
  $('btn-pwa-install').addEventListener('click', async () => {
    if (!state.deferredInstallPrompt) return;
    state.deferredInstallPrompt.prompt();
    await state.deferredInstallPrompt.userChoice;
    state.deferredInstallPrompt = null;
    $('btn-pwa-install').hidden = true;
  });

  navigator.mediaDevices?.addEventListener?.('devicechange', refreshDevices);
  window.addEventListener('pagehide', () => {
    if (persistTimer) persistSession(true);
  });
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'hidden' && persistTimer) {
      persistSession(true);
    }
  });
}

async function bootstrap() {
  controller.latencyMode = state.latencyMode;
  buildMixerRack();
  buildEasyFaders();
  renderControlKeys();
  renderBookmarks();
  refreshAllPadGrids();
  bindEvents();

  $('select-latency-mode').value = state.latencyMode;
  $('active-preset-name').textContent = state.activePresetName;
  $('active-kit-name').textContent = state.activeKitName;
  updateEngineUi();
  updateBgmUi();

  const savedSamples = await loadAllPadSamplesDb();
  for (const row of savedSamples) {
    if (row && typeof row.index === 'number' && row.left && row.right) {
      padCustomPcm.set(row.index, {
        left: new Float32Array(row.left),
        right: new Float32Array(row.right)
      });
    }
  }

  refreshDevices().catch(() => {});
  fetchLatestAndroidRelease();

  if ('serviceWorker' in navigator && location.protocol.startsWith('http')) {
    navigator.serviceWorker.register('./sw.js').catch(() => {});
  }
}

bootstrap();
