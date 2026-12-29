import * as THREE from 'three';
import { canvasTex, hash } from './engine.js';

function skin(w, h, base, deco, seed = 0) {
  return canvasTex(w, h, (g) => {
    for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
      const c = new THREE.Color(base); c.multiplyScalar(0.94 + hash(seed + x * 13 + y * 71) * 0.12);
      g.fillStyle = `#${c.getHexString()}`; g.fillRect(x, y, 1, 1);
    }
    deco && deco(g);
  });
}
const rect = (g, c, x, y, w, h) => { g.fillStyle = c; g.fillRect(x, y, w, h); };
const lam = (t) => new THREE.MeshLambertMaterial({ map: t, emissive: 0x1a1a22 });
// box faces: +x, -x, +y, -y, +z(front), -z
function part(w, h, d, texs, pivotY = 0) {
  const m = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), texs.map(lam));
  m.position.y = pivotY;
  return m;
}
const P = 1 / 16;

/* original disciple: white-and-teal robe, dark topknot, jade hairpin */
export function makePlayer() {
  const g = new THREE.Group(), body = new THREE.Group(); g.add(body);
  const hair = '#1d1a2b', flesh = '#e8b894';
  const side = () => skin(8, 8, flesh, (c) => { rect(c, hair, 0, 0, 8, 3); rect(c, hair, 0, 3, 2, 3); }, 1);
  const face = skin(8, 8, flesh, (c) => { rect(c, hair, 0, 0, 8, 2); rect(c, hair, 0, 2, 1, 4); rect(c, hair, 7, 2, 1, 4); rect(c, '#fff', 1, 4, 2, 1); rect(c, '#fff', 5, 4, 2, 1); rect(c, '#2b8f8a', 2, 4, 1, 1); rect(c, '#2b8f8a', 5, 4, 1, 1); rect(c, '#b8745f', 3, 6, 2, 1); }, 2);
  const head = new THREE.Group(); head.position.y = 24 * P; body.add(head);
  head.add(part(8 * P, 8 * P, 8 * P, [side(), side(), skin(8, 8, hair), skin(8, 8, flesh), face, skin(8, 8, hair)], 4 * P));
  head.add(part(4 * P, 3 * P, 4 * P, Array(6).fill(skin(4, 4, hair)), 9.5 * P));
  head.add(part(7 * P, 1 * P, 1 * P, Array(6).fill(skin(4, 4, '#8ff0c4')), 9.5 * P));
  const robe = '#e6ecf0', teal = '#1f7a7d';
  const tf = skin(8, 12, robe, (c) => { for (let i = 0; i < 6; i++) { rect(c, teal, i, i, 2, 1); rect(c, teal, 7 - i, i, 1, 1); } rect(c, teal, 0, 8, 8, 2); rect(c, '#e8c15a', 3, 8, 2, 2); });
  const tp = () => skin(8, 12, robe, (c) => rect(c, teal, 0, 8, 8, 2), 5);
  body.add(part(8 * P, 12 * P, 4 * P, [tp(), tp(), tp(), tp(), tf, tp()], 18 * P));
  const limb = (x, y, texF, len = 12) => {
    const pivot = new THREE.Group(); pivot.position.set(x, y, 0);
    pivot.add(part(4 * P, len * P, 4 * P, texF, -len * P / 2));
    body.add(pivot); return pivot;
  };
  const sleeve = () => skin(4, 12, robe, (c) => { rect(c, teal, 0, 7, 4, 2); rect(c, flesh, 0, 10, 4, 2); }, 7);
  const leg = () => skin(4, 12, '#26495c', (c) => { rect(c, '#1b2432', 0, 8, 4, 4); rect(c, teal, 0, 8, 4, 1); }, 9);
  const six = (f) => [f(), f(), skin(4, 4, robe), skin(4, 4, flesh), f(), f()];
  const armL = limb(-6 * P, 23 * P, six(sleeve)), armR = limb(6 * P, 23 * P, six(sleeve));
  const legL = limb(-2 * P, 12 * P, six(leg)), legR = limb(2 * P, 12 * P, six(leg));
  const tails = [];
  for (const [x, z, w] of [[0, -2.6, 8], [-2.2, 2.4, 3], [2.2, 2.4, 3]]) {
    const piv = new THREE.Group(); piv.position.set(x * P, 13 * P, z * P);
    piv.add(part(w * P, 9 * P, 0.6 * P, Array(6).fill(skin(4, 8, robe, (c) => rect(c, teal, 0, 6, 4, 2))), -4.5 * P));
    body.add(piv); tails.push(piv);
  }
  const ribbons = [-1, 1].map((s) => {
    const piv = new THREE.Group(); piv.position.set(s * 2 * P, 8 * P, -4.2 * P);
    piv.add(part(1 * P, 9 * P, 0.5 * P, Array(6).fill(skin(2, 8, '#35b7b0')), -4.5 * P));
    head.add(piv); return piv;
  });
  g.scale.setScalar(1.05);
  const pose = (name, t, wind = 0.1) => {
    for (const a of [armL, armR, legL, legR, head]) a.rotation.set(0, 0, 0);
    body.position.y = 0;
    const br = Math.sin(t * 1.7);
    if (name === 'stand') { armL.rotation.z = -0.05 - br * 0.02; armR.rotation.z = 0.05 + br * 0.02; }
    if (name === 'reach') { armR.rotation.x = -1.5; armL.rotation.z = -0.1; }
    if (name === 'meditate') {
      body.position.y = -10 * P + br * 0.012;
      legL.rotation.set(-1.45, 0.75, 0); legR.rotation.set(-1.45, -0.75, 0);
      armL.rotation.set(-0.75, 0, 0.28); armR.rotation.set(-0.75, 0, -0.28); head.rotation.x = 0.08 + br * 0.03;
    }
    if (name === 'guard') { legL.rotation.z = -0.12; legR.rotation.z = 0.12; armL.rotation.set(-1.2, 0, 0.5); armR.rotation.set(-1.2, 0, -0.5); head.rotation.x = -0.35; }
    if (name === 'fly') { legL.rotation.x = -0.25; legR.rotation.x = 0.35; armL.rotation.set(0.5, 0, -0.45); armR.rotation.set(-1.1, 0, 0.2); }
    if (name === 'raise') { armR.rotation.set(-2.75, 0, 0.1); armL.rotation.set(0.15, 0, -0.25); head.rotation.x = -0.12; }
    const flap = (i) => wind * (0.6 + 0.4 * Math.sin(t * 9 + i * 2));
    tails.forEach((p, i) => { p.rotation.x = (i ? -1 : 1) * flap(i) * (i ? 0.4 : 1); p.visible = name !== 'meditate' || i === 0; });
    if (name === 'meditate') tails[0].rotation.x = 1.25;
    ribbons.forEach((p, i) => { p.rotation.x = 0.15 + flap(i) * 1.6; });
  };
  pose('stand', 0);
  return { obj: g, pose };
}

export function makeSword() {
  const g = new THREE.Group();
  const glow = (c, o = 1) => new THREE.MeshBasicMaterial({ color: c, transparent: o < 1, opacity: o, blending: o < 1 ? THREE.AdditiveBlending : THREE.NormalBlending, depthWrite: o >= 1 });
  const add = (w, h, d, x, y, z, m) => { const b = new THREE.Mesh(new THREE.BoxGeometry(w * P, h * P, d * P), m); b.position.set(x * P, y * P, z * P); g.add(b); return b; };
  // blade along +z
  const steel = [glow(0xdff8ff), glow(0xb4ecff)];
  for (let i = 0; i < 18; i++) add(4, 1.2, 2, 0, 0, i * 2 - 8, steel[i % 2]);
  add(2, 1.2, 2, 0, 0, 28, steel[0]);
  for (let i = 0; i < 17; i++) add(1.2, 1.6, 1.4, 0, 0, i * 2 - 7, glow(0x2f9dff));
  add(8, 1.8, 36, 0, 0, 9, glow(0x2a78ff, 0.28));
  add(12, 2.5, 2.5, 0, 0, -10, glow(0xe8c15a)); add(2, 2.5, 3, -6, 0, -9, glow(0xe8c15a)); add(2, 2.5, 3, 6, 0, -9, glow(0xe8c15a));
  add(2.4, 2.4, 7, 0, 0, -15, glow(0x2a3350)); add(3.5, 3.5, 2.5, 0, 0, -19.5, glow(0x7ff0d0));
  add(1, 1, 7, 0, -1.5, -23, glow(0xd84a4a));
  return g;
}

export function makeRabbit() {
  const g = new THREE.Group();
  const fur = skin(8, 8, '#c9c3d6', (c) => { for (let i = 0; i < 9; i++) rect(c, '#6d5b8c', (hash(i) * 8) | 0, (hash(i + 9) * 8) | 0, 1, 2); }, 30);
  const add = (w, h, d, x, y, z, m) => { const b = new THREE.Mesh(new THREE.BoxGeometry(w * P, h * P, d * P), m || lam(fur)); b.position.set(x * P, y * P, z * P); g.add(b); return b; };
  add(10, 9, 13, 0, 8, -2); add(8, 8, 8, 0, 14, 7);
  add(2.4, 11, 1.5, -2.2, 23, 6).rotation.z = 0.18; add(2.4, 11, 1.5, 2.2, 23, 6).rotation.z = -0.18;
  add(3, 4, 5, -4, 2, 3); add(3, 4, 5, 4, 2, 3); add(4, 5, 7, -4, 3, -6); add(4, 5, 7, 4, 3, -6);
  add(4, 4, 3, 0, 10, -10);
  const eye = new THREE.MeshBasicMaterial({ color: new THREE.Color(3, 0.15, 0.1) });
  add(2, 1.6, 0.6, -2.3, 15, 11.2, eye); add(2, 1.6, 0.6, 2.3, 15, 11.2, eye);
  g.scale.setScalar(1.7);
  return g;
}

/* crossed-plane pixel plant */
export function plant(kind, seed) {
  const tex = canvasTex(16, 16, (g) => {
    const px = (c, x, y) => rect(g, c, x, y, 1, 1);
    if (kind === 'dew') {
      for (let b = 0; b < 6; b++) { const x = 2 + b * 2.4, h = 6 + hash(seed + b) * 8; for (let y = 0; y < h; y++) px(y > h - 3 ? '#9ff0c8' : '#3fae7c', (x + Math.sin(y * 0.4 + b) * 1.2) | 0, 15 - y); rect(g, '#bfefff', x | 0, (15 - h) | 0, 2, 2); }
    } else if (kind === 'lotus') {
      rect(g, '#2c8a78', 7, 8, 2, 8); rect(g, '#3fc4a8', 1, 11, 6, 2); rect(g, '#3fc4a8', 9, 10, 6, 2);
      for (const [x, y, w, h] of [[6, 3, 4, 6], [3, 5, 3, 4], [10, 5, 3, 4]]) rect(g, '#cfd8ff', x, y, w, h);
      rect(g, '#fff6c8', 7, 4, 2, 3);
    } else {
      rect(g, '#f3d9a0', 7, 9, 3, 7); rect(g, '#e2552f', 3, 5, 11, 4); rect(g, '#ff8b35', 4, 3, 9, 3); rect(g, '#ffd36a', 6, 4, 2, 2); rect(g, '#ffd36a', 11, 6, 2, 1); rect(g, '#f3d9a0', 3, 12, 2, 4); rect(g, '#ff8b35', 1, 10, 6, 3);
    }
  });
  const mat = new THREE.MeshBasicMaterial({ map: tex, alphaTest: 0.5, side: THREE.DoubleSide, color: new THREE.Color(0.86, 0.86, 0.9) });
  const g = new THREE.Group(), geo = new THREE.PlaneGeometry(0.95, 0.95); geo.translate(0, 0.475, 0);
  for (const r of [Math.PI / 4, -Math.PI / 4]) { const m = new THREE.Mesh(geo, mat); m.rotation.y = r; g.add(m); }
  return { obj: g, mat };
}
