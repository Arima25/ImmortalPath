import * as THREE from 'three';
import { Voxels, V, hash, hash3, noise2, canvasTex, makeSky } from './engine.js';

export function island(v, cx, cy, cz, r, depth, seed, flat = false) {
  for (let x = -r - 2; x <= r + 2; x++) for (let z = -r - 2; z <= r + 2; z++) {
    const d = Math.hypot(x, z) / r + (noise2((x + seed) * 0.17, (z - seed) * 0.17) - 0.5) * 0.35;
    if (d > 1) continue;
    const top = flat ? 0 : Math.round(noise2((x + seed) * 0.11, (z + seed) * 0.11) * 3 * (1 - d));
    const col = hash(seed + x * 31 + z * 57);
    let bot = Math.round(depth * Math.pow(Math.max(0, 1 - d), 0.8) * (0.55 + noise2(x * 0.23 + seed, z * 0.23) * 0.9));
    if (col > 0.975) bot += 3 + (hash(x * z + seed) * 5 | 0);
    for (let y = -bot - 1; y <= top; y++) {
      const t = y === top ? 'grass' : y > top - 3 ? 'dirt' : (noise2(x * 0.3 + y * 0.21, z * 0.3 - y * 0.17) > 0.62 ? 'dark' : 'stone');
      v.set(cx + x, cy + y, cz + z, t);
    }
    if (col < 0.012 && d > 0.7) v.set(cx + x, cy - bot - 2, cz + z, 'crystal');
    if (d > 0.88 && col > 0.55 && col < 0.75) for (let k = 0; k < 2 + col * 12 % 5; k++) if (!v.get(cx + x + Math.sign(x), cy - k, cz + z)) v.set(cx + x + Math.sign(x), cy - k, cz + z, 'leaf');
  }
}

export function pavilion(v, x, y, z, s = 3, tiers = 2) {
  v.box(x - s - 1, y, z - s - 1, x + s + 1, y, z + s + 1, 'brick');
  let base = y + 1;
  for (let t = 0; t < tiers; t++) {
    const w = s - t;
    for (const [dx, dz] of [[-w, -w], [w, -w], [-w, w], [w, w]]) v.box(x + dx, base, z + dz, x + dx, base + 2, z + dz, 'wood');
    for (let i = -w + 1; i < w; i++) { v.set(x + i, base, z - w, 'wall'); v.set(x + i, base + 1, z - w, i % 2 ? 'lantern' : 'wall'); v.set(x + i, base + 2, z - w, 'wall'); }
    const e = w + 1;
    v.box(x - e, base + 3, z - e, x + e, base + 3, z + e, 'roof');
    for (const [dx, dz] of [[-1, -1], [1, -1], [-1, 1], [1, 1]]) { v.set(x + dx * (e + 1), base + 3, z + dz * (e + 1), 'roof'); v.set(x + dx * (e + 1), base + 4, z + dz * (e + 1), 'gold'); v.set(x + dx * w, base + 2, z + dz * e, 'lantern'); }
    v.box(x - w + 1, base + 4, z - w + 1, x + w - 1, base + 4, z + w - 1, 'roof');
    base += 5;
  }
  v.box(x, base, z, x, base + 1, z, 'gold');
}

export function bamboo(v, cx, y, cz, r, n, seed) {
  for (let i = 0; i < n; i++) {
    const x = Math.round(cx + (hash(seed + i) - 0.5) * r * 2), z = Math.round(cz + (hash(seed + i + 50) - 0.5) * r * 2);
    const h = 5 + (hash(seed + i + 99) * 7 | 0);
    for (let k = 1; k <= h; k++) v.set(x, y + k, z, 'bamboo');
    for (const [dx, dy, dz] of [[1, 0, 0], [-1, -1, 0], [0, 0, 1], [0, 1, 0], [0, -2, -1]]) if (!v.get(x + dx, y + h + dy, z + dz)) v.set(x + dx, y + h + dy, z + dz, 'leaf');
  }
}
export function tree(v, x, y, z, kind = 'pink') {
  v.box(x, y + 1, z, x, y + 4, z, 'wood');
  for (let dx = -3; dx <= 3; dx++) for (let dz = -3; dz <= 3; dz++) for (let dy = 0; dy <= 2; dy++)
    if (dx * dx + dz * dz + dy * dy * 4 < 11 && hash3(x + dx, y + dy, z + dz) > 0.18) v.set(x + dx, y + 4 + dy, z + dz, kind);
}

/* waterfalls: scrolling pixel strips */
const fallTex = canvasTex(16, 64, (g) => {
  for (let x = 0; x < 16; x++) for (let y = 0; y < 64; y++) {
    const n = hash(x * 7 + Math.floor((y + hash(x) * 40) / 7) * 13);
    g.fillStyle = `rgba(${150 + n * 100 | 0},${225 + n * 30 | 0},255,${0.35 + n * 0.55})`;
    g.fillRect(x, y, 1, 1);
  }
});
export class Falls {
  constructor() { this.group = new THREE.Group(); this.list = []; }
  add(x, y, z, w, h, ry = 0) {
    const t = fallTex.clone(); t.wrapS = t.wrapT = THREE.RepeatWrapping; t.repeat.set(w / 4, h / 16); t.needsUpdate = true;
    const geo = new THREE.BoxGeometry(w, h, 0.4); geo.translate(0, -h / 2, 0);
    const m = new THREE.Mesh(geo, new THREE.MeshBasicMaterial({ map: t, transparent: true, depthWrite: false, color: new THREE.Color(0.85, 0.95, 1) }));
    m.position.set(x, y, z); m.rotation.y = ry; this.group.add(m);
    this.list.push({ t, x, y, z, w, h });
  }
  update(t, fx, soft) {
    const white = new THREE.Color(0.75, 0.88, 1);
    this.list.forEach((f, i) => {
      f.t.offset.y = t * 0.9;
      for (let k = 0; k < 26; k++) {
        const u = (t * 0.25 + hash(i * 40 + k)) % 1;
        soft.add(f.x + (hash(k + i) - 0.5) * (f.w + 4) * u, f.y - f.h + (hash(k * 3) - 0.3) * 5 - u * 3, f.z + (hash(k * 5 + i) - 0.5) * 5 * u, white, 0.28 * Math.sin(u * Math.PI), 2 + u * 6, 1);
        const q = (t * 0.7 + hash(i * 91 + k)) % 1;
        fx.add(f.x + (hash(k * 11) - 0.5) * f.w, f.y - q * f.h, f.z + 0.35, white, 0.5 * (1 - q), 0.18, 0);
      }
    });
  }
}

/* blocky cloud sea */
export function cloudSea(y) {
  const cell = 9, N = 56;
  const geo = new THREE.BoxGeometry(1, 1, 1);
  const mat = new THREE.MeshLambertMaterial({ color: 0xffffff, emissive: 0x223044, transparent: true, opacity: 0.93 });
  const mesh = new THREE.InstancedMesh(geo, mat, N * N * 2);
  const m = new THREE.Matrix4(); let n = 0;
  for (let i = 0; i < N; i++) for (let k = 0; k < N; k++) {
    const x = (i - N / 2) * cell, z = (k - N / 2) * cell;
    const h = noise2(i * 0.19, k * 0.19) * 0.65 + noise2(i * 0.51 + 9, k * 0.51) * 0.35;
    const hh = 2 + Math.round(h * h * 9) * 2;
    m.makeScale(cell, hh, cell); m.setPosition(x, y - 6 + hh / 2, z); mesh.setMatrixAt(n++, m);
    if (h > 0.6) { m.makeScale(cell * 0.55, 3, cell * 0.55); m.setPosition(x + 2, y - 6 + hh + 1.5, z - 1); mesh.setMatrixAt(n++, m); }
  }
  mesh.count = n;
  mesh.userData.mat = mat;
  return mesh;
}

export const SUMMIT = V(0, 27, -26);
export const STELE = V(0.5, 3, 6.5);
export const SPRING = V(17, 0, 9);
export const PEAKS = [V(-78, 14, -70), V(66, 24, -95), V(92, -2, 10), V(-95, -4, 22), V(12, 34, -150), V(-44, 30, -128)];
export const RISERS = [V(-52, 2, -52), V(48, 8, -48), V(62, -6, -8), V(-64, 10, -12), V(30, 18, -92), V(-24, 16, -86), V(108, 18, -60), V(-112, 20, -58)];

export function buildRealm() {
  const scene = new THREE.Scene();
  const falls = new Falls();
  const v = new Voxels();

  island(v, 0, 0, 0, 36, 30, 3, true);
  // the central mountain
  for (let x = -18; x <= 18; x++) for (let z = -18; z <= 18; z++) {
    const d = Math.hypot(x, z) + (noise2(x * 0.3, z * 0.3) - 0.5) * 4;
    if (d > 17) continue;
    const h = d < 7 ? 26 : Math.round(26 * Math.pow(Math.max(0, 1 - (d - 7) / 10), 1.25) / 2) * 2;
    for (let y = 1; y <= h; y++) v.set(x, y, z - 26, y === h ? (h > 21 ? 'brick' : 'grass') : noise2(x * 0.4 + y * 0.3, z * 0.4) > 0.6 ? 'dark' : 'stone');
  }
  // summit altar
  for (let x = -7; x <= 7; x++) for (let z = -7; z <= 7; z++) {
    const r = Math.hypot(x, z);
    if (r >= 7.6) continue;
    v.set(x, 26, z - 26, r > 6.4 ? 'gold' : r > 2.5 && r < 3.5 ? 'jade' : 'brick');
    for (let y = 27; y < 30; y++) v.set(x, y, z - 26, null);
  }
  // hidden cave mouth
  v.box(-2, 1, -20, 2, 4, -5, null);
  v.box(-2, 1, -20, 2, 4, -20, 'cave');
  v.box(-3, 1, -20, -3, 4, -10, 'dark'); v.box(3, 1, -20, 3, 4, -10, 'dark'); v.box(-3, 5, -20, 3, 6, -10, 'dark');
  v.box(-3, 1, -10, -3, 5, -10, 'brick'); v.box(3, 1, -10, 3, 5, -10, 'brick'); v.box(-4, 5, -10, 4, 5, -10, 'roof'); v.set(-5, 6, -10, 'gold'); v.set(5, 6, -10, 'gold');
  v.set(-3, 3, -9, 'lantern'); v.set(3, 3, -9, 'lantern');
  for (const [x, y, z] of [[-2, 1, -13], [2, 1, -15], [2, 2, -15], [-2, 1, -17]]) v.set(x, y, z, 'crystal');
  // stele courtyard
  for (let x = -6; x <= 6; x++) for (let z = 0; z <= 13; z++) if (Math.hypot(x, z - 6) < 6.6) v.set(x, 0, z, Math.hypot(x, z - 6) > 5.4 ? 'jade' : 'brick');
  for (let z = -9; z < 0; z++) v.box(-1, 0, z, 1, 0, z, 'brick');
  v.box(-1, 1, 6, 1, 1, 6, 'dark'); v.box(-1, 2, 6, 1, 5, 6, 'stele'); v.box(-2, 6, 6, 2, 6, 6, 'roof'); v.set(0, 7, 6, 'gold');
  // spirit spring
  for (let x = -5; x <= 5; x++) for (let z = -5; z <= 5; z++) {
    const d = Math.hypot(x, z);
    if (d < 4.3) { v.set(17 + x, 0, 9 + z, 'water'); v.set(17 + x, -1, 9 + z, 'stone'); }
    else if (d < 5.6 && x > -4 && hash(x * 9 + z) > 0.35) v.set(17 + x, 1, 9 + z, hash(x + z * 3) > 0.82 ? 'crystal' : 'stone');
  }
  for (const [x, z, h] of [[21, 4, 3], [22, 6, 2], [12, 5, 2], [20, 14, 4], [13, 14, 1]]) v.box(x, 1, z, x, h, z, 'crystal');
  v.box(9, 0, 7, 12, 0, 11, 'brick');
  // spirit field: rows of soil and water channels
  for (let x = -26; x <= -10; x++) for (let z = 2; z <= 17; z++) v.set(x, 0, z, (x + 26) % 4 === 3 ? 'water' : 'soil');
  v.box(-27, 1, 1, -9, 1, 1, 'plank'); v.box(-27, 1, 18, -9, 1, 18, 'plank');
  for (const x of [-27, -9]) for (const z of [1, 18]) { v.box(x, 2, z, x, 3, z, 'wood'); v.set(x, 4, z, 'lantern'); }

  bamboo(v, -24, 0, -10, 8, 55, 11); bamboo(v, 25, 0, -12, 7, 45, 71);
  tree(v, -10, 0, 22); tree(v, 24, 0, 20); tree(v, 10, 0, -4, 'pink'); tree(v, -9, 0, -2, 'leaf'); tree(v, 28, 0, -1, 'leaf');
  pavilion(v, 18, 0, -20, 3, 2);
  // cliff pavilion on the mountain flank
  v.box(-18, 12, -27, -10, 12, -19, 'plank'); for (const x of [-17, -11]) v.box(x, 6, -20, x, 11, -20, 'wood');
  pavilion(v, -14, 12, -23, 2, 2);
  scene.add(v.build());
  falls.add(-14, 0, 33.5, 5, 46); falls.add(31, 0, 14, 4, 50, Math.PI / 2); falls.add(-34.5, 0, -6, 4, 44, Math.PI / 2); falls.add(8.5, 20, -12.5, 2, 20);

  PEAKS.forEach((p, i) => {
    const w = new Voxels(), r = [20, 17, 14, 15, 22, 13][i];
    island(w, p.x, p.y, p.z, r, 30 + i * 2, 100 + i * 17);
    for (let x = -7; x <= 7; x++) for (let z = -7; z <= 7; z++) {
      const d = Math.hypot(x, z) + noise2(x * 0.4 + i, z * 0.4) * 3;
      for (let y = 1; y <= (8 - d) * 3; y++) w.set(p.x + x + 4, p.y + y, p.z + z - 4, y > 16 ? 'snow' : 'stone');
    }
    pavilion(w, p.x - 5, p.y + 3, p.z + 6, 3, 2 + (i % 2));
    bamboo(w, p.x + 6, p.y + 1, p.z + 6, 4, 10, i * 31);
    tree(w, p.x - 9, p.y + 2, p.z - 2);
    scene.add(w.build());
    falls.add(p.x + 2, p.y, p.z + r - 1.5, 3, 42);
  });
  const risers = RISERS.map((p, i) => {
    const w = new Voxels();
    island(w, 0, 0, 0, 9 + (i % 3) * 2, 18, 400 + i * 13);
    if (i % 2) pavilion(w, 0, 2, 0, 2, 3); else { tree(w, -2, 2, 1); bamboo(w, 3, 1, -2, 3, 8, i); }
    const g = w.build(); g.position.copy(p); g.visible = false; scene.add(g); return g;
  });
  scene.add(falls.group);
  const clouds = cloudSea(-34); scene.add(clouds);
  const sky = makeSky(); scene.add(sky);
  const sun = new THREE.DirectionalLight(0xffffff, 2), hemi = new THREE.HemisphereLight(0xffffff, 0x333344, 1.5);
  scene.add(sun, hemi);
  scene.fog = new THREE.Fog(0x8899aa, 80, 420);
  return { scene, sky, sun, hemi, falls, clouds, risers };
}

/* cave alchemy chamber */
export function buildCave() {
  const scene = new THREE.Scene();
  const v = new Voxels();
  for (let x = -10; x <= 10; x++) for (let z = -10; z <= 14; z++) {
    v.set(x, 0, z, Math.hypot(x, z) < 4.5 ? 'brick' : noise2(x * 0.4, z * 0.4) > 0.55 ? 'dark' : 'stone');
    const d = Math.hypot(x * 1.15, z * 0.9);
    for (let y = 1; y <= 11; y++) {
      // open toward the camera side
      const open = (d < 9.5 - noise2(x * 0.5 + y * 0.4, z * 0.5) * 2.5 - Math.max(0, y - 6) * 1.3) || (z > 4 && Math.abs(x) < 8 - Math.max(0, y - 6));
      if (!open) v.set(x, y, z, noise2(x * 0.45, y * 0.45 + z * 0.3) > 0.58 ? 'dark' : 'stone');
    }
    v.set(x, 12, z, 'dark');
  }
  for (const [x, z, h] of [[-6, -3, 3], [-5, -5, 1], [6, -2, 2], [5, -6, 4], [-7, 2, 2]]) v.box(x, 1, z, x, h, z, 'crystal');
  // shelves & jars
  for (const x of [-4, -3, -2, 2, 3, 4]) { v.set(x, 3, -7, 'plank'); v.set(x, 1, -7, 'plank'); if (x % 2 === 0) v.set(x, 4, -7, 'jade'); else v.set(x, 2, -7, 'bronze'); }
  v.set(-5, 4, -5, 'lantern'); v.set(5, 4, -5, 'lantern');
  // furnace
  for (const [x, z] of [[-1, -1], [1, -1], [-1, 1], [1, 1]]) v.set(x, 1, z, 'bronze');
  v.box(-1, 2, -1, 1, 3, 1, 'furnace'); v.box(-1, 4, -1, 1, 4, 1, 'bronze');
  v.set(0, 4, 0, null); v.set(0, 2, 1, 'lantern'); v.set(-2, 3, 0, 'gold'); v.set(2, 3, 0, 'gold');
  scene.add(v.build());
  const lid = new THREE.Group();
  const lv = new Voxels(); lv.box(-1, 0, -1, 1, 0, 1, 'bronze'); lv.set(0, 1, 0, 'gold');
  const lm = lv.build(); lm.position.set(-0.5, 0, -0.5); lid.add(lm); lid.position.set(0.5, 5, 0.5); scene.add(lid);
  const fire = new THREE.PointLight(0xff8a30, 40, 30, 1.4), pill = new THREE.PointLight(0xffd870, 0, 24, 1.4), cool = new THREE.PointLight(0x50c8ff, 14, 24, 1.4);
  fire.position.set(0.5, 2, 3.2); pill.position.set(0.5, 7, 0.5); cool.position.set(-6, 5, 3);
  scene.add(fire, pill, cool, new THREE.HemisphereLight(0x8090c0, 0x302018, 0.9));
  scene.fog = new THREE.Fog(0x0a0710, 14, 45);
  return { scene, lid, fire, pill };
}
