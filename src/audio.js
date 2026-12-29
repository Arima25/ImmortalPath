/* Fully synthesized original score + sound effects.
   Shot starts (s): 0, 17, 30, 42, 54, 67, 84, 99; end 118. */
const midi = (n) => 440 * Math.pow(2, (n - 69) / 12);

export function schedule(ac, dest, from = 0) {
  let seed = 12345;
  const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
  const t0 = ac.currentTime + 0.05;
  const master = ac.createGain(); master.gain.value = 0.68;
  const comp = ac.createDynamicsCompressor(); comp.threshold.value = -16; comp.ratio.value = 6; comp.release.value = 0.3;
  master.connect(comp); comp.connect(dest);
  // reverb
  const ir = ac.createBuffer(2, ac.sampleRate * 3.5, ac.sampleRate);
  for (let c = 0; c < 2; c++) { const d = ir.getChannelData(c); for (let i = 0; i < d.length; i++) d[i] = (rnd() * 2 - 1) * Math.pow(1 - i / d.length, 3); }
  const rev = ac.createConvolver(); rev.buffer = ir; const revG = ac.createGain(); revG.gain.value = 0.4; rev.connect(revG); revG.connect(master);
  const noise = ac.createBuffer(1, ac.sampleRate * 4, ac.sampleRate);
  { const d = noise.getChannelData(0); for (let i = 0; i < d.length; i++) d[i] = rnd() * 2 - 1; }

  const out = (node, wet = 0.5, pan = 0) => {
    const p = ac.createStereoPanner(); p.pan.value = pan; node.connect(p); p.connect(master);
    if (wet) { const g = ac.createGain(); g.gain.value = wet; p.connect(g); g.connect(rev); }
  };
  // envelope; returns [gainNode, startTime, stopTime] or null if already over
  const env = (at, dur, peak, att = 0.02, rel = 0.3) => {
    if (at + dur <= from) return null;
    const late = Math.max(0, from - at), s = t0 + Math.max(0, at - from), e = t0 + at + dur - from;
    const g = ac.createGain(); g.gain.value = 0;
    g.gain.setValueAtTime(0, s);
    const a = late > 0 ? 0.1 : att;
    g.gain.linearRampToValueAtTime(peak, Math.min(e, s + a));
    g.gain.setValueAtTime(peak, Math.max(s + a, e - rel));
    g.gain.linearRampToValueAtTime(0, Math.max(s + a + 0.01, e));
    return [g, s, Math.max(e, s + a + 0.01) + 0.05];
  };
  const osc = (type, f, s, e, det = 0) => { const o = ac.createOscillator(); o.type = type; o.frequency.value = f; o.detune.value = det; o.start(s); o.stop(e); return o; };

  // guqin: Karplus-Strong plucks
  const plucks = new Map();
  const pluckBuf = (n) => {
    if (plucks.has(n)) return plucks.get(n);
    const sr = ac.sampleRate, len = sr * 3.5 | 0, N = Math.round(sr / midi(n));
    const b = ac.createBuffer(1, len, sr), d = b.getChannelData(0);
    let prev = 0; for (let i = 0; i < N; i++) { prev = prev * 0.5 + (rnd() * 2 - 1) * 0.5; d[i] = prev * 1.6; }
    for (let i = N; i < len; i++) d[i] = (d[i - N] + d[i - N + 1]) * 0.4985;
    plucks.set(n, b); return b;
  };
  const qin = (at, n, v = 0.5, slide = 0) => {
    if (at < from - 0.3) return;
    const src = ac.createBufferSource(); src.buffer = pluckBuf(n);
    const s = t0 + Math.max(0, at - from); if (slide) { src.playbackRate.setValueAtTime(1, s + 0.25); src.playbackRate.linearRampToValueAtTime(Math.pow(2, slide / 12), s + 0.55); }
    const g = ac.createGain(); g.gain.value = v; src.connect(g); out(g, 0.6, -0.2); src.start(s);
  };
  const flute = (at, n, dur, v = 0.12) => {
    const E = env(at, dur, v, 0.18, 0.35); if (!E) return; const [g, s, e] = E;
    const o = osc('triangle', midi(n), s, e), o2 = osc('sine', midi(n) * 2.003, s, e), lfo = osc('sine', 5.2, s, e), lg = ac.createGain(), g2 = ac.createGain();
    lg.gain.setValueAtTime(0, s); lg.gain.linearRampToValueAtTime(midi(n) * 0.009, s + 0.7); lfo.connect(lg); lg.connect(o.frequency);
    g2.gain.value = 0.18; o.connect(g); o2.connect(g2); g2.connect(g);
    const nz = ac.createBufferSource(); nz.buffer = noise; nz.loop = true; const bp = ac.createBiquadFilter(); bp.type = 'bandpass'; bp.frequency.value = midi(n) * 2; bp.Q.value = 8; const ng = ac.createGain(); ng.gain.value = 0.5; nz.connect(bp); bp.connect(ng); ng.connect(g); nz.start(s); nz.stop(e);
    out(g, 0.8, 0.25);
  };
  const bell = (at, n, v = 0.12, pan = 0) => {
    [[1, 1, 4], [2.76, 0.45, 2.6], [5.4, 0.2, 1.4], [8.9, 0.08, 0.8]].forEach(([r, a, d]) => {
      const E = env(at, d, v * a, 0.005, d - 0.01); if (!E) return; const [g, s, e] = E;
      osc('sine', midi(n) * r, s, e).connect(g); out(g, 0.9, pan);
    });
  };
  const pad = (at, notes, dur, v = 0.05, cut = 900, att = 2) => notes.forEach((n, i) => {
    const E = env(at, dur, v, att, 2); if (!E) return; const [g, s, e] = E;
    const lp = ac.createBiquadFilter(); lp.type = 'lowpass'; lp.frequency.value = cut; lp.Q.value = 0.5;
    for (const d of [-9, 0, 8]) osc('sawtooth', midi(n), s, e, d).connect(lp);
    lp.connect(g); out(g, 0.6, (i % 3 - 1) * 0.5);
  });
  const chant = (at, n, dur, v = 0.09) => {
    const E = env(at, dur, v, 1.6, 1.8); if (!E) return; const [g, s, e] = E;
    const src = ac.createGain(); for (const d of [-14, -3, 7]) { const o = osc('sawtooth', midi(n), s, e, d); const l = osc('sine', 4 + d * 0.05, s, e), lg = ac.createGain(); lg.gain.value = 1.2; l.connect(lg); lg.connect(o.frequency); o.connect(src); }
    for (const [f, q, a] of [[450, 9, 1.6], [800, 10, 1.0], [2600, 12, 0.3]]) { const bp = ac.createBiquadFilter(); bp.type = 'bandpass'; bp.frequency.value = f; bp.Q.value = q; const bg = ac.createGain(); bg.gain.value = a; src.connect(bp); bp.connect(bg); bg.connect(g); }
    out(g, 0.9);
  };
  const noiseHit = (at, dur, v, type, f0, f1, att = 0.005, wet = 0.5, pan = 0) => {
    const E = env(at, dur, v, att, Math.max(0.005, dur - att - 0.01)); if (!E) return; const [g, s, e] = E;
    const src = ac.createBufferSource(); src.buffer = noise; src.loop = true;
    const f = ac.createBiquadFilter(); f.type = type; f.frequency.setValueAtTime(f0, s); f.frequency.exponentialRampToValueAtTime(f1, e);
    src.connect(f); f.connect(g); out(g, wet, pan); src.start(s, (at * 1.37) % 3); src.stop(e);
  };
  const boom = (at, v = 0.6, f = 70, dur = 1.6) => {
    const E = env(at, dur, v, 0.004, dur - 0.01); if (!E) return; const [g, s, e] = E;
    const o = osc('sine', f, s, e); o.frequency.exponentialRampToValueAtTime(f * 0.4, e); o.connect(g); out(g, 0.25);
    noiseHit(at, 0.25, v * 0.5, 'lowpass', 900, 100);
  };
  const thunder = (at, v = 1) => {
    noiseHit(at, 0.3, 0.55 * v, 'highpass', 1800, 700);
    noiseHit(at + 0.02, 2.8, 0.85 * v, 'lowpass', 1400, 60, 0.02, 0.6);
    boom(at, 0.7 * v, 62, 2);
  };
  const sweep = (at, dur, v, f0, f1) => noiseHit(at, dur, v, 'bandpass', f0, f1, dur * 0.7, 0.6);
  const hum = (at, dur, f, v) => {
    const E = env(at, dur, v, 0.6, 0.8); if (!E) return; const [g, s, e] = E;
    const bp = ac.createBiquadFilter(); bp.type = 'bandpass'; bp.frequency.value = f * 4; bp.Q.value = 3;
    for (const d of [-12, 0, 11]) osc('sawtooth', f, s, e, d).connect(bp);
    osc('sine', f * 6, s, e, 4).connect(g); bp.connect(g); out(g, 0.5);
  };
  const mel = (start, list, fn) => list.forEach(([dt, n, a, b]) => fn(start + dt, n, a, b));

  /* beds */
  noiseHit(0, 17, 0.07, 'bandpass', 380, 800, 4, 0.3);
  pad(0, [38, 45, 50], 18, 0.028, 700, 4); pad(17, [38, 45, 52], 13, 0.024, 650); pad(30, [41, 48, 53, 57], 12, 0.022, 800);
  pad(42, [43, 50, 57], 12, 0.022, 700); pad(54, [36, 43, 48], 13, 0.03, 600);
  pad(67, [33, 39, 45], 15, 0.055, 500, 3); pad(73, [45, 51, 57, 60], 9, 0.035, 1800, 4);
  pad(81, [50, 57, 62, 66, 69], 5, 0.05, 2600, 0.3);
  pad(84, [38, 50, 57], 15, 0.028, 1400);
  pad(99, [38, 50, 57, 62], 8, 0.038, 1600); pad(106, [43, 55, 59, 62, 67], 6, 0.042, 2200, 1); pad(111, [38, 50, 57, 62, 66, 74], 7.5, 0.045, 3000, 1.2);

  /* 1. realm */
  mel(1, [[0, 50], [1.4, 57], [2.2, 62, 0.45, 2], [4.6, 64], [5.4, 62], [6.2, 57], [8.4, 50], [9.2, 55, 0.5, 2], [11.6, 57], [13, 62], [14, 69, 0.35]], qin);
  mel(3, [[0, 74, 2.6], [2.6, 76, 0.7], [3.3, 81, 2.8], [6.4, 78, 1.2], [7.6, 76, 0.8], [8.4, 74, 3.2]], (t, n, d) => flute(t, n, d, 0.09));
  /* 2. spirit root */
  [17.2, 19.6, 20.3, 21, 21.7, 26.5].forEach((t, i) => bell(t, [62, 74, 76, 81, 83, 86][i], i === 5 ? 0.2 : 0.11, (i % 3 - 1) * 0.6));
  mel(17.5, [[0, 38, 0.7], [1.8, 50], [3, 57], [4.2, 62], [5.4, 64, 0.5, 2], [7.2, 57], [8.6, 50, 0.6], [9, 62], [9.15, 66], [9.3, 69], [11, 74, 0.35]], qin);
  chant(19.5, 38, 10, 0.07); sweep(25.2, 1.4, 0.18, 300, 4000); boom(26.5, 0.5, 80);
  /* 3. meditation */
  mel(30.5, [[0, 57], [1.8, 62], [3.6, 64, 0.5, -2], [5.8, 57], [7.4, 54], [9, 50, 0.6], [10.5, 57]], qin);
  mel(31, [[0, 69, 3], [3.4, 71, 1], [4.4, 74, 3], [8, 69, 3]], (t, n, d) => flute(t, n, d, 0.08));
  for (let i = 0; i < 9; i++) bell(31 + i * 1.2, 86 + [0, 3, 5, 7, 10][i % 5], 0.022, (i % 3 - 1) * 0.8);
  /* 4. farm */
  for (let i = 0; i < 20; i++) qin(42.3 + i * 0.57, [62, 66, 69, 71, 69, 66, 74, 71][i % 8], 0.2 + (i % 4 === 0 ? 0.12 : 0));
  mel(44, [[0, 81, 2], [2.2, 78, 1], [3.4, 76, 2.5], [6.4, 74, 3]], (t, n, d) => flute(t, n, d, 0.055));
  for (let i = 0; i < 60; i++) noiseHit(42 + i * 0.2 + rnd() * 0.1, 0.07, 0.014, 'bandpass', 4600 + (i % 3) * 300, 4400, 0.01, 0.4, (i % 2 ? 0.7 : -0.7));
  /* 5. alchemy */
  noiseHit(54, 11, 0.11, 'lowpass', 380, 500, 2, 0.3);
  for (let i = 0; i < 80; i++) noiseHit(54 + rnd() * 11, 0.03, 0.09 * rnd(), 'highpass', 2500, 2000, 0.003, 0.2, rnd() - 0.5);
  [54.5, 56.5].forEach((t) => boom(t, 0.3, 90, 1)); sweep(58, 1.4, 0.2, 200, 2500); boom(59.2, 0.45, 75);
  bell(59.3, 74, 0.14); bell(60.3, 81, 0.09, 0.4); bell(61.3, 86, 0.08, -0.4);
  mel(55, [[0, 50], [1.6, 55], [3.2, 57], [6, 62, 0.5, 2], [8, 64]], qin);
  sweep(62.8, 1.5, 0.2, 500, 5000); boom(64.3, 0.8, 68, 2.2); bell(64.3, 62, 0.2);
  /* 6. tribulation */
  for (const t of [2.6, 4.3, 5.4, 6.7, 7.9, 8.9, 9.7, 10.9]) thunder(67 + t, 0.8);
  thunder(79.2, 1.2);
  noiseHit(67, 15, 0.13, 'bandpass', 500, 900, 3, 0.4);
  noiseHit(67.2, 3, 0.3, 'lowpass', 120, 300, 2);
  for (let t = 69; t < 81; t += t < 75 ? 0.75 : t < 79 ? 0.375 : 0.19) boom(t, 0.22 + (t - 69) * 0.016, 85, 0.45);
  chant(69, 45, 12, 0.11); chant(73, 51, 8, 0.07);
  [69.6, 71.3, 72.4, 74.9, 77.9, 79.2].forEach((t) => bell(t, 50, 0.1));
  sweep(79.5, 1.6, 0.3, 300, 7000);
  boom(81, 1, 55, 3); chant(81, 62, 4, 0.11); bell(81, 74, 0.22); bell(81.1, 81, 0.15, 0.5);
  mel(81, [[0, 74], [0.12, 78], [0.24, 81], [0.36, 86]], qin);
  flute(81.2, 86, 3, 0.1);
  /* 7. sword flight */
  bell(84.8, 93, 0.08); hum(84.5, 3.5, 146.8, 0.05); sweep(86.3, 1.2, 0.3, 300, 3000);
  hum(87.3, 11, 220, 0.038);
  [87.3, 89.6, 91.4].forEach((t) => sweep(t, 1.4, 0.22, 400, 2600));
  for (let i = 0; i < 16; i++) boom(87 + i * 0.375, i % 4 === 0 ? 0.34 : 0.16, 100, 0.3);
  for (let i = 0; i < 24; i++) qin(87 + i * 0.25, [62, 69, 74, 76, 81, 76, 74, 69][i % 8], 0.3);
  mel(87.2, [[0, 81, 1.4], [1.5, 83, 0.7], [2.2, 86, 2], [4.3, 88, 1.6]], (t, n, d) => flute(t, n, d, 0.1));
  sweep(92.9, 1, 0.35, 6000, 500);
  noiseHit(93.7, 0.5, 0.4, 'highpass', 5000, 1500); boom(93.7, 1, 50, 3.2); bell(93.7, 62, 0.2); bell(93.75, 69, 0.14, 0.5); noiseHit(93.75, 3, 0.2, 'lowpass', 2500, 100);
  pad(96, [50, 57, 62], 3.5, 0.03, 1500, 1);
  /* 8. ascension */
  boom(99, 0.5, 60, 3); hum(100.6, 4, 293.7, 0.03); bell(99.5, 62, 0.15);
  mel(99.5, [[0, 50, 0.7], [1, 57], [1.8, 62], [2.6, 66], [3.4, 69, 0.5, 2], [5, 74], [6, 69]], qin);
  mel(100, [[0, 74, 2], [2, 78, 1], [3, 81, 2.5], [5.5, 83, 1], [6.5, 86, 3], [10, 81, 1.5], [11.5, 83, 1], [12.5, 86, 5]], (t, n, d) => flute(t, n, d, 0.11));
  chant(104, 50, 13, 0.09); chant(108, 57, 10, 0.07);
  for (let t = 104; t < 112; t += 1) boom(t, 0.22 + (t - 104) * 0.03, 78, 0.8);
  sweep(110, 1.4, 0.25, 300, 6000); boom(111.3, 0.9, 55, 4);
  [111.3, 112.1, 113, 114.2, 115.5].forEach((t, i) => bell(t, [74, 81, 86, 78, 74][i], 0.14, (i % 3 - 1) * 0.5));
  mel(113.5, [[0, 50, 0.5], [0.15, 57], [0.3, 62], [0.45, 66], [0.6, 74]], qin);
  master.gain.setValueAtTime(0.68, t0 + Math.max(0, 115 - from)); master.gain.linearRampToValueAtTime(0, t0 + Math.max(0.1, 118 - from));
  return master;
}
