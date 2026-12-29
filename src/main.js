import * as THREE from 'three';
import { Muxer, ArrayBufferTarget } from 'mp4-muxer';
import { Post, clamp, smooth, V } from './engine.js';
import { buildShots } from './shots.js';
import { schedule } from './audio.js';

const canvas = document.getElementById('c');
const renderer = new THREE.WebGLRenderer({ canvas, antialias: false, preserveDrawingBuffer: true, powerPreference: 'high-performance' });
renderer.outputColorSpace = THREE.LinearSRGBColorSpace;

const over = document.createElement('canvas'), g2 = over.getContext('2d');
const overTex = new THREE.CanvasTexture(over);
const post = new Post(renderer, overTex);
const film = buildShots();
const cam = new THREE.PerspectiveCamera(50, 16 / 9, 0.1, 1500);
const prevCam = cam.clone();

let W = 0, H = 0, lastText = '';
function resize(w, h) {
  W = w; H = h;
  renderer.setSize(w, h, false);
  post.resize(w, h);
  over.width = w; over.height = h; lastText = '';
  overTex.dispose();
}

function titles(shot, t, info) {
  const i = film.shots.indexOf(shot);
  let a = smooth(0.8, 1.6, t) * (1 - smooth(4.2, 5, t));
  let main = 0;
  if (i === 0) { main = smooth(2.5, 3.8, t) * (1 - smooth(7.5, 8.8, t)); a = 0; }
  if (info.endTitle) { main = info.endTitle; a = 0; }
  const key = `${i}:${a.toFixed(2)}:${main.toFixed(2)}`;
  if (key === lastText) return;
  lastText = key;
  const u = H / 1080;
  g2.clearRect(0, 0, W, H);
  g2.shadowColor = 'rgba(0,10,30,.95)'; g2.shadowBlur = 18 * u;
  if (a > 0.01) {
    g2.globalAlpha = a; g2.textAlign = 'left';
    const x = 90 * u - (1 - a) * 20 * u, y = H - 170 * u;
    g2.fillStyle = '#ffd98a'; g2.fillRect(x, y - 46 * u, 5 * u, 92 * u);
    g2.fillStyle = '#f4fbff'; g2.font = `${52 * u}px "KaiTi","STKaiti","SimSun",serif`; g2.fillText(shot.title, x + 26 * u, y);
    g2.fillStyle = '#9fe6f0'; g2.font = `${25 * u}px Georgia,serif`; g2.fillText(shot.sub.toUpperCase(), x + 28 * u, y + 40 * u);
  }
  if (main > 0.01) {
    g2.globalAlpha = main; g2.textAlign = 'center';
    const cy = info.endTitle ? H * 0.3 : H * 0.34;
    g2.fillStyle = '#fff3d4'; g2.font = `bold ${118 * u}px "KaiTi","STKaiti","SimSun",serif`; g2.fillText('修仙 · 長生路', W / 2, cy);
    g2.fillStyle = '#ffffff'; g2.font = `${44 * u}px Georgia,serif`; g2.fillText('CULTIVATION : IMMORTAL PATH', W / 2, cy + 78 * u);
    g2.fillStyle = '#bfeaf2'; g2.font = `${22 * u}px Georgia,serif`; g2.fillText(info.endTitle ? 'A JAVA EDITION MOD CONCEPT' : 'A MOD CINEMATIC CONCEPT', W / 2, cy + 126 * u);
  }
  g2.globalAlpha = 1;
  overTex.needsUpdate = true;
}

const shotAt = (T) => film.shots.find((s) => T < s.start + s.dur) || film.shots[film.shots.length - 1];
const prevVP = new THREE.Matrix4();

function draw(T) {
  T = clamp(T, 0, film.duration - 0.001);
  const s = shotAt(T), t = T - s.start;
  // camera one shutter earlier, for motion blur
  s.cam(Math.max(0, t - 1 / 30), prevCam); prevCam.aspect = W / H; prevCam.updateProjectionMatrix(); prevCam.updateMatrixWorld();
  prevVP.multiplyMatrices(prevCam.projectionMatrix, prevCam.matrixWorldInverse);
  cam.aspect = W / H;
  s.cam(t, cam);
  film.pointScale(H / (2 * Math.tan((cam.fov * Math.PI) / 360)));
  const info = film.frame(s, t, cam);
  const u = post.final.uniforms;
  u.prevVP.value.copy(prevVP);
  u.invVP.value.multiplyMatrices(cam.matrixWorld, cam.projectionMatrixInverse);
  u.focus.value = info.focus; u.dof.value = info.dof; u.time.value = T;
  u.flash.value = info.flash || 0; if (info.flashCol) u.flashCol.value.copy(info.flashCol);
  u.bloom.value = 0.27 * (info.bloom || 1);
  u.mblur.value = info.mblur || 0.6;
  let fade = info.fadeIn ? smooth(0, info.fadeIn, t) : smooth(0, 0.6, t);
  fade *= info.fadeOut ? 1 - smooth(s.dur - info.fadeOut, s.dur - 0.1, t) : 1 - smooth(s.dur - 0.45, s.dur, t);
  u.fade.value = fade;
  let rays = 0;
  if (info.rays && info.sunDir) {
    const dir = V(...info.sunDir).normalize();
    const facing = clamp(cam.getWorldDirection(V()).dot(dir) * 2);
    const p = dir.clone().multiplyScalar(500).add(cam.position).project(cam);
    if (p.z < 1) { u.sun.value.set(p.x * 0.5 + 0.5, p.y * 0.5 + 0.5); rays = info.rays * facing; }
    if (info.rayCol) u.rayCol.value.copy(info.rayCol);
  }
  u.rays.value = rays;
  titles(s, t, info);
  post.render(s.scene, cam);
}

/* ---------- player UI ---------- */
const $ = (id) => document.getElementById(id);
let T = 0, playing = false, ac = null, node = null, base = 0, exporting = false, muted = false;
const fit = () => {
  const w = Math.min(innerWidth, (innerHeight * 16) / 9), h = (w * 9) / 16, k = Math.min(devicePixelRatio, 1.5);
  canvas.style.width = `${w}px`; canvas.style.height = `${h}px`;
  if (!exporting) { resize(Math.min(1920, Math.round(w * k)) || 1280, Math.min(1080, Math.round(h * k)) || 720); draw(T); }
};
function stopAudio() { if (node) { node.disconnect(); node = null; } }
function play(from = T) {
  if (!ac) ac = new AudioContext();
  ac.resume(); stopAudio();
  T = from >= film.duration - 0.05 ? 0 : from;
  const vol = ac.createGain(); vol.gain.value = muted ? 0 : 1; vol.connect(ac.destination);
  schedule(ac, vol, T); node = vol;
  base = ac.currentTime + 0.05 - T; playing = true;
  $('start').hidden = true; $('play').textContent = '❚❚';
}
function pause() { playing = false; stopAudio(); $('play').textContent = '▶'; }
function loop() {
  requestAnimationFrame(loop);
  if (!playing || exporting) return;
  T = Math.max(0, ac.currentTime - base);
  if (T >= film.duration) { T = film.duration - 0.001; pause(); }
  draw(T);
  $('seek').value = T; $('time').textContent = `${T.toFixed(0)}s / ${film.duration}s`;
}
$('seek').max = film.duration;
$('seek').oninput = (e) => { T = +e.target.value; $('start').hidden = true; if (playing) play(T); else draw(T); };
$('go').onclick = () => play(0);
$('play').onclick = () => (playing ? pause() : play());
$('mute').onclick = () => { muted = !muted; if (node) node.gain.value = muted ? 0 : 1; $('mute').textContent = muted ? '🔇' : '🔊'; };
$('full').onclick = () => document.documentElement.requestFullscreen();
addEventListener('keydown', (e) => { if (e.code === 'Space') { e.preventDefault(); playing ? pause() : play(); } });
film.shots.forEach((s) => { const b = document.createElement('button'); b.textContent = s.title; b.title = s.sub; b.onclick = () => play(s.start); $('chapters').appendChild(b); });

/* ---------- deterministic MP4 export (WebCodecs) ---------- */
async function exportMP4({ width = 1920, height = 1080, fps = 30, onProgress } = {}) {
  pause(); exporting = true;
  try {
    const rate = 48000;
    const off = new OfflineAudioContext(2, Math.ceil(film.duration * rate), rate);
    schedule(off, off.destination, 0);
    const audio = await off.startRendering();
    const acfg = { codec: 'mp4a.40.2', sampleRate: rate, numberOfChannels: 2, bitrate: 192000 };
    const aac = (await AudioEncoder.isConfigSupported(acfg)).supported;
    if (!aac) acfg.codec = 'opus';
    const muxer = new Muxer({ target: new ArrayBufferTarget(), fastStart: 'in-memory', video: { codec: 'avc', width, height, frameRate: fps }, audio: { codec: aac ? 'aac' : 'opus', sampleRate: rate, numberOfChannels: 2 } });
    let err = null;
    const venc = new VideoEncoder({ output: (c, m) => muxer.addVideoChunk(c, m), error: (e) => (err = e) });
    venc.configure({ codec: 'avc1.64002a', width, height, bitrate: 14e6, framerate: fps });
    const aenc = new AudioEncoder({ output: (c, m) => muxer.addAudioChunk(c, m), error: (e) => (err = e) });
    aenc.configure(acfg);
    for (let i = 0; i < audio.length; i += 4800) {
      const n = Math.min(4800, audio.length - i), data = new Float32Array(n * 2);
      data.set(audio.getChannelData(0).subarray(i, i + n), 0); data.set(audio.getChannelData(1).subarray(i, i + n), n);
      const ad = new AudioData({ format: 'f32-planar', sampleRate: rate, numberOfFrames: n, numberOfChannels: 2, timestamp: Math.round((i / rate) * 1e6), data });
      aenc.encode(ad); ad.close();
    }
    resize(width, height);
    const frames = Math.round(film.duration * fps);
    for (let f = 0; f < frames; f++) {
      if (err) throw err;
      draw(f / fps);
      const vf = new VideoFrame(canvas, { timestamp: Math.round((f * 1e6) / fps), duration: Math.round(1e6 / fps) });
      venc.encode(vf, { keyFrame: f % (fps * 2) === 0 }); vf.close();
      while (venc.encodeQueueSize > 4) await new Promise((r) => setTimeout(r, 2));
      if (f % 60 === 0) { onProgress && onProgress(f / frames); await new Promise((r) => setTimeout(r, 0)); }
    }
    await venc.flush(); await aenc.flush(); muxer.finalize();
    return new Blob([muxer.target.buffer], { type: 'video/mp4' });
  } finally { exporting = false; fit(); }
}
$('export').onclick = async () => {
  const b = $('export'); b.disabled = true;
  try {
    const blob = await exportMP4({ onProgress: (p) => (b.textContent = `${Math.round(p * 100)}%`) });
    const a = document.createElement('a'); a.href = URL.createObjectURL(blob); a.download = 'immortal-path-cinematic.mp4'; a.click(); b.textContent = 'MP4 ✓';
  } catch (e) { b.textContent = 'Export failed'; console.error(e); }
  b.disabled = false;
};

addEventListener('resize', fit);
fit(); draw(8);
loop();
window.film = { duration: film.duration, shots: film.shots.map((s) => [s.start, s.title]), resize, draw, exportMP4, setExporting: (v) => (exporting = v) };
