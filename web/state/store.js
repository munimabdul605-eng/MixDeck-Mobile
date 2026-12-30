import { ChannelId, PadPlayMode, ReverbType } from '../dsp/core.js';

export const PAD_COLOR_PRESETS = [
  { id: 'amber', name: 'Amber', hex: '#F59E0B' },
  { id: 'teal', name: 'Teal', hex: '#14B8A6' },
  { id: 'royal', name: 'Royal', hex: '#3B82F6' },
  { id: 'crimson', name: 'Crimson', hex: '#EF4444' },
  { id: 'plum', name: 'Plum', hex: '#8B5CF6' },
  { id: 'lime', name: 'Lime', hex: '#84CC16' },
  { id: 'orange', name: 'Orange', hex: '#F97316' },
  { id: 'slate', name: 'Slate', hex: '#64748B' }
];

export const CHANNEL_META = [
  { id: ChannelId.MIC, label: 'MIC', shortLabel: 'Mic' },
  { id: ChannelId.PADS, label: 'PADS', shortLabel: 'Pads' },
  { id: ChannelId.BGM, label: 'BGM', shortLabel: 'BGM' },
  { id: ChannelId.APP, label: 'APP', shortLabel: 'App' },
  { id: ChannelId.FX_BUS, label: 'FX BUS', shortLabel: 'FX' },
  { id: ChannelId.MASTER, label: 'MASTER', shortLabel: 'Master' }
];

export function makeChannelState(overrides) {
  return {
    id: ChannelId.MIC,
    gainDb: 0,
    faderDb: 0,
    pan: 0,
    mute: false,
    solo: false,
    phaseInvert: false,
    sendLevel: 0,
    sendPreFader: false,
    sendMute: false,
    hpfEnabled: false,
    hpfFreqHz: 80,
    lpfEnabled: false,
    lpfFreqHz: 16000,
    eqEnabled: true,
    eqLowDb: 0,
    eqMidDb: 0,
    eqHighDb: 0,
    denoiseEnabled: false,
    denoiseAmount: 0.65,
    denoiseRangeDb: -24,
    gateEnabled: false,
    gateThresholdDb: -42,
    compEnabled: false,
    compThresholdDb: -18,
    compRatio: 3,
    compMakeupDb: 0,
    reverbEnabled: false,
    reverbType: ReverbType.HALL,
    reverbRoom: 0.68,
    reverbDamp: 0.35,
    reverbWet: 0.36,
    delayEnabled: false,
    delayTimeMs: 280,
    delayFeedback: 0.35,
    delayPingPong: true,
    delayWet: 0.25,
    ...overrides
  };
}

export function defaultChannels() {
  return [
    makeChannelState({ id: ChannelId.MIC, faderDb: 0, hpfEnabled: true, compEnabled: true, sendLevel: 0.35 }),
    makeChannelState({ id: ChannelId.PADS, faderDb: 0, compEnabled: false }),
    makeChannelState({ id: ChannelId.BGM, faderDb: -6, compEnabled: false }),
    makeChannelState({ id: ChannelId.APP, faderDb: -12, compEnabled: false }),
    makeChannelState({
      id: ChannelId.FX_BUS,
      faderDb: -3,
      reverbEnabled: true,
      reverbType: ReverbType.HALL,
      reverbRoom: 0.74,
      reverbDamp: 0.30,
      reverbWet: 0.75,
      compEnabled: false
    }),
    makeChannelState({ id: ChannelId.MASTER, faderDb: 0, compEnabled: false })
  ];
}

export const BUILT_IN_MIXER_PRESETS = [
  {
    id: 'live_talk',
    name: 'Live Talk / Podcast',
    summary: 'Vokal jernih, denoise & gate aktif, gema tipis',
    isBuiltIn: true,
    channels: [
      makeChannelState({
        id: ChannelId.MIC,
        gainDb: 3,
        faderDb: 0,
        hpfEnabled: true,
        hpfFreqHz: 95,
        eqLowDb: -1.5,
        eqMidDb: 2.0,
        eqHighDb: 2.5,
        denoiseEnabled: true,
        denoiseAmount: 0.65,
        denoiseRangeDb: -20,
        gateEnabled: true,
        gateThresholdDb: -46,
        compEnabled: true,
        compThresholdDb: -18,
        compRatio: 3.2,
        compMakeupDb: 3,
        sendLevel: 0.14
      }),
      makeChannelState({ id: ChannelId.PADS, faderDb: -2 }),
      makeChannelState({ id: ChannelId.BGM, faderDb: -10 }),
      makeChannelState({ id: ChannelId.APP, faderDb: -12 }),
      makeChannelState({
        id: ChannelId.FX_BUS,
        faderDb: -6,
        reverbEnabled: true,
        reverbType: ReverbType.ROOM,
        reverbRoom: 0.45,
        reverbDamp: 0.48,
        reverbWet: 0.65
      }),
      makeChannelState({ id: ChannelId.MASTER, faderDb: 0 })
    ]
  },
  {
    id: 'karaoke_hall',
    name: 'Karaoke / Vokal Hall',
    summary: 'Gema hall luas, delay halus, musik lebih maju',
    isBuiltIn: true,
    channels: [
      makeChannelState({
        id: ChannelId.MIC,
        gainDb: 2,
        faderDb: 0,
        hpfEnabled: true,
        hpfFreqHz: 85,
        eqLowDb: 1.5,
        eqMidDb: 1.5,
        eqHighDb: 3.5,
        compEnabled: true,
        compThresholdDb: -16,
        compRatio: 3.5,
        compMakeupDb: 3.5,
        reverbEnabled: true,
        reverbType: ReverbType.PLATE,
        reverbRoom: 0.68,
        reverbDamp: 0.30,
        reverbWet: 0.28,
        sendLevel: 0.62
      }),
      makeChannelState({ id: ChannelId.PADS, faderDb: -2 }),
      makeChannelState({ id: ChannelId.BGM, faderDb: -3 }),
      makeChannelState({ id: ChannelId.APP, faderDb: -5 }),
      makeChannelState({
        id: ChannelId.FX_BUS,
        faderDb: -1.5,
        reverbEnabled: true,
        reverbType: ReverbType.HALL,
        reverbRoom: 0.82,
        reverbDamp: 0.26,
        reverbWet: 0.86,
        delayEnabled: true,
        delayTimeMs: 190,
        delayFeedback: 0.22,
        delayPingPong: true,
        delayWet: 0.28
      }),
      makeChannelState({ id: ChannelId.MASTER, faderDb: 0 })
    ]
  },
  {
    id: 'mc_host',
    name: 'MC / Host Live',
    summary: 'Vokal lantang, reverb ruang sedang, kompresor aktif',
    isBuiltIn: true,
    channels: [
      makeChannelState({
        id: ChannelId.MIC,
        gainDb: 4,
        faderDb: 1,
        hpfEnabled: true,
        hpfFreqHz: 100,
        eqLowDb: 0.5,
        eqMidDb: 3.0,
        eqHighDb: 2.0,
        gateEnabled: true,
        gateThresholdDb: -44,
        compEnabled: true,
        compThresholdDb: -15,
        compRatio: 4.0,
        compMakeupDb: 4,
        sendLevel: 0.32
      }),
      makeChannelState({ id: ChannelId.PADS, faderDb: 0 }),
      makeChannelState({ id: ChannelId.BGM, faderDb: -8 }),
      makeChannelState({ id: ChannelId.APP, faderDb: -12 }),
      makeChannelState({
        id: ChannelId.FX_BUS,
        faderDb: -3,
        reverbEnabled: true,
        reverbType: ReverbType.PLATE,
        reverbRoom: 0.62,
        reverbDamp: 0.36,
        reverbWet: 0.72
      }),
      makeChannelState({ id: ChannelId.MASTER, faderDb: 0 })
    ]
  },
  {
    id: 'noisy_room',
    name: 'Ruangan Berisik (Kipas/AC)',
    summary: 'HPF 120Hz, denoise kuat & gate rapat, tanpa gema',
    isBuiltIn: true,
    channels: [
      makeChannelState({
        id: ChannelId.MIC,
        gainDb: 2,
        faderDb: 0,
        hpfEnabled: true,
        hpfFreqHz: 120,
        lpfEnabled: true,
        lpfFreqHz: 12000,
        eqLowDb: -2.5,
        eqMidDb: 2.5,
        eqHighDb: 1.0,
        denoiseEnabled: true,
        denoiseAmount: 0.90,
        denoiseRangeDb: -30,
        gateEnabled: true,
        gateThresholdDb: -38,
        compEnabled: true,
        compThresholdDb: -18,
        compRatio: 3.5,
        compMakeupDb: 3,
        sendLevel: 0.0
      }),
      makeChannelState({ id: ChannelId.PADS, faderDb: 0 }),
      makeChannelState({ id: ChannelId.BGM, faderDb: -8 }),
      makeChannelState({ id: ChannelId.APP, faderDb: -12 }),
      makeChannelState({ id: ChannelId.FX_BUS, faderDb: -6, reverbEnabled: false }),
      makeChannelState({ id: ChannelId.MASTER, faderDb: 0 })
    ]
  },
  {
    id: 'radio_warm',
    name: 'Radio / Bass Hangat',
    summary: 'Bass vokal tebal, kompresor mantap, gema dekat',
    isBuiltIn: true,
    channels: [
      makeChannelState({
        id: ChannelId.MIC,
        gainDb: 2,
        faderDb: 0,
        hpfEnabled: true,
        hpfFreqHz: 65,
        eqLowDb: 4.0,
        eqMidDb: -1.0,
        eqHighDb: 2.0,
        compEnabled: true,
        compThresholdDb: -20,
        compRatio: 4.5,
        compMakeupDb: 4,
        sendLevel: 0.22
      }),
      makeChannelState({ id: ChannelId.PADS, faderDb: 0 }),
      makeChannelState({ id: ChannelId.BGM, faderDb: -9 }),
      makeChannelState({ id: ChannelId.APP, faderDb: -12 }),
      makeChannelState({
        id: ChannelId.FX_BUS,
        faderDb: -5,
        reverbEnabled: true,
        reverbType: ReverbType.ROOM,
        reverbRoom: 0.42,
        reverbDamp: 0.55,
        reverbWet: 0.65
      }),
      makeChannelState({ id: ChannelId.MASTER, faderDb: 0 })
    ]
  },
  {
    id: 'studio_flat',
    name: 'Studio Flat (Reset Bersih)',
    summary: 'Semua EQ & efek rata tanpa warna tambahan',
    isBuiltIn: true,
    channels: [
      makeChannelState({ id: ChannelId.MIC, faderDb: 0, hpfEnabled: false, sendLevel: 0 }),
      makeChannelState({ id: ChannelId.PADS, faderDb: 0 }),
      makeChannelState({ id: ChannelId.BGM, faderDb: 0 }),
      makeChannelState({ id: ChannelId.APP, faderDb: -6 }),
      makeChannelState({ id: ChannelId.FX_BUS, faderDb: 0, reverbEnabled: false }),
      makeChannelState({ id: ChannelId.MASTER, faderDb: 0 })
    ]
  }
];

export function defaultPads() {
  const starters = [
    ['Air Horn', 'amber', 1],
    ['Rimshot', 'teal', 0],
    ['Applause', 'royal', 0],
    ['Bell Ding', 'lime', 0],
    ['Buzzer', 'crimson', 1],
    ['Whoosh', 'plum', 0],
    ['Sub Drop', 'orange', 2],
    ['Click Cue', 'slate', 0]
  ];
  const colorIds = PAD_COLOR_PRESETS.map((p) => p.id);
  const pads = [];
  for (let i = 0; i < 64; i++) {
    if (i < starters.length) {
      const [label, colorId, chokeGroup] = starters[i];
      pads.push({
        index: i,
        label,
        colorId,
        volume: 1.0,
        mode: PadPlayMode.ONE_SHOT,
        chokeGroup,
        hasAudio: true,
        isBuiltInStarter: true,
        customFileName: null
      });
    } else {
      pads.push({
        index: i,
        label: `Pad ${i + 1}`,
        colorId: colorIds[i % colorIds.length],
        volume: 1.0,
        mode: PadPlayMode.ONE_SHOT,
        chokeGroup: 0,
        hasAudio: false,
        isBuiltInStarter: false,
        customFileName: null
      });
    }
  }
  return pads;
}

export function defaultControlKeys() {
  return [
    { id: 'mic_reverb', label: 'Mic Rev', colorId: 'amber' },
    { id: 'mic_gate', label: 'Mic Gate', colorId: 'teal' },
    { id: 'duck_bgm', label: 'Duck -12', colorId: 'royal' },
    { id: 'mute_mic', label: 'Mute Mic', colorId: 'crimson' }
  ];
}

export function defaultBookmarks() {
  return [
    { title: 'YouTube', url: 'https://m.youtube.com' },
    { title: 'YT Music', url: 'https://music.youtube.com' },
    { title: 'Saweria', url: 'https://saweria.co' },
    { title: 'Sociabuzz', url: 'https://sociabuzz.com' }
  ];
}

const SESSION_KEY = 'mixdeck_web_session_v1';
const PRESETS_KEY = 'mixdeck_web_custom_presets_v1';
const KITS_KEY = 'mixdeck_web_kits_v1';

export function loadPersistedSession() {
  try {
    const raw = localStorage.getItem(SESSION_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch (_) {
    return null;
  }
}

export function savePersistedSession(snapshot) {
  try {
    localStorage.setItem(SESSION_KEY, JSON.stringify(snapshot));
  } catch (_) {}
}

export function loadCustomPresets() {
  try {
    const raw = localStorage.getItem(PRESETS_KEY);
    return raw ? JSON.parse(raw) : [];
  } catch (_) {
    return [];
  }
}

export function saveCustomPresets(presets) {
  try {
    localStorage.setItem(PRESETS_KEY, JSON.stringify(presets));
  } catch (_) {}
}

export function loadSavedKits() {
  try {
    const raw = localStorage.getItem(KITS_KEY);
    return raw ? JSON.parse(raw) : [];
  } catch (_) {
    return [];
  }
}

export function saveKitsList(kits) {
  try {
    localStorage.setItem(KITS_KEY, JSON.stringify(kits));
  } catch (_) {}
}

const IDB_NAME = 'mixdeck_web_samples_v1';
const IDB_STORE = 'pad_pcm';

function openSamplesDb() {
  return new Promise((resolve, reject) => {
    if (typeof indexedDB === 'undefined') {
      resolve(null);
      return;
    }
    const req = indexedDB.open(IDB_NAME, 1);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(IDB_STORE)) {
        db.createObjectStore(IDB_STORE);
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

export async function savePadSampleDb(index, left, right, fileName) {
  try {
    const db = await openSamplesDb();
    if (!db) return;
    await new Promise((resolve, reject) => {
      const tx = db.transaction(IDB_STORE, 'readwrite');
      tx.objectStore(IDB_STORE).put({ index, left, right, fileName }, `pad_${index}`);
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
    });
    db.close();
  } catch (_) {}
}

export async function deletePadSampleDb(index) {
  try {
    const db = await openSamplesDb();
    if (!db) return;
    await new Promise((resolve, reject) => {
      const tx = db.transaction(IDB_STORE, 'readwrite');
      tx.objectStore(IDB_STORE).delete(`pad_${index}`);
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
    });
    db.close();
  } catch (_) {}
}

export async function clearAllPadSamplesDb() {
  try {
    const db = await openSamplesDb();
    if (!db) return;
    await new Promise((resolve, reject) => {
      const tx = db.transaction(IDB_STORE, 'readwrite');
      tx.objectStore(IDB_STORE).clear();
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
    });
    db.close();
  } catch (_) {}
}

export async function loadAllPadSamplesDb() {
  try {
    const db = await openSamplesDb();
    if (!db) return [];
    const rows = await new Promise((resolve, reject) => {
      const tx = db.transaction(IDB_STORE, 'readonly');
      const req = tx.objectStore(IDB_STORE).getAll();
      req.onsuccess = () => resolve(req.result || []);
      req.onerror = () => reject(req.error);
    });
    db.close();
    return rows;
  } catch (_) {
    return [];
  }
}
