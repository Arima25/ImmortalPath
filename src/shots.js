import * as THREE from 'three';
import { V, clamp, lerp, smooth, hash, Particles, Ribbon, jagged, runeTex, ring, setRing, canvasTex } from './engine.js';
import { buildRealm, buildCave, SUMMIT, STELE, SPRING, PEAKS, RISERS } from './world.js';
import { makePlayer, makeSword, makeRabbit, plant } from './actors.js';

const C = (h, k = 1) => new THREE.Color(h).multiplyScalar(k);
const CYAN = C(0x4ff2ff), GOLD = C(0xffd36a), VIOLET = C(0xa862ff), RED = C(0xff5a62), JADE = C(0x7dffc0), PINK = C(0xffa8d0), WHITE = C(0xffffff), BLUE = C(0x4aa8ff), ORANGE = C(0xff8a2a);
const TAU = Math.PI * 2;

/* Catmull-Rom through keys [time, [x,y,z], [lookx,looky,lookz], fov] */
function path(keys) {
  return (t, cam) => {
    let i = 0; while (i < keys.length - 2 && t > keys[i + 1][0]) i++;
    const k = [keys[Math.max(0, i - 1)], keys[i], keys[i + 1], keys[Math.min(keys.length - 1, i + 2)]];
    const dt = k[2][0] - k[1][0], u = clamp((t - k[1][0]) / dt);
    const herm = (get) => {
      const p0 = get(k[0]), p1 = get(k[1]), p2 = get(k[2]), p3 = get(k[3]);
      const m1 = k[0] === k[1] ? 0 : (p2 - p0) / (k[2][0] - k[0][0]) * dt;
      const m2 = k[3] === k[2] ? 0 : (p3 - p1) / (k[3][0] - k[1][0]) * dt;
      const u2 = u * u, u3 = u2 * u;
      return (2 * u3 - 3 * u2 + 1) * p1 + (u3 - 2 * u2 + u) * m1 + (-2 * u3 + 3 * u2) * p2 + (u3 - u2) * m2;
    };
    cam.position.set(herm((q) => q[1][0]), herm((q) => q[1][1]), herm((q) => q[1][2]));
    cam.fov = herm((q) => q[3] || 50);
    cam.up.set(0, 1, 0);
    cam.lookAt(herm((q) => q[2][0]), herm((q) => q[2][1]), herm((q) => q[2][2]));
  };
}
const shake = (cam, t, a) => { if (a <= 0) return; cam.position.x += Math.sin(t * 61) * a; cam.position.y += Math.sin(t * 47 + 1) * a; cam.rotateZ(Math.sin(t * 39) * a * 0.04); };

const MOODS = {
  dawn: { top: 0x23406e, mid: 0xe8a088, bot: 0x7088b0, sun: [1.0, 0.78, 0.5], dir: [0.45, 0.16, -0.9], sunL: [0xffc590, 2.1], hemi: [0x98b4e8, 0x4c4660, 1.25], fog: [0xa894b4, 130, 520], cloud: 0x14142a, stars: 0.15, storm: 0, rays: 0.7 },
  day: { top: 0x0e2e66, mid: 0x5e94d0, bot: 0x3a5c90, sun: [1, 0.92, 0.72], dir: [-0.5, 0.55, -0.65], sunL: [0xffe8c8, 1.7], hemi: [0x88acec, 0x343c58, 1.0], fog: [0x6c96c8, 110, 440], cloud: 0x101a34, stars: 0, storm: 0, rays: 0.2 },
  dusk: { top: 0x101a42, mid: 0x55609a, bot: 0x222c50, sun: [0.6, 0.7, 1], dir: [-0.3, 0.45, -0.8], sunL: [0x93a8ff, 1.0], hemi: [0x6478c8, 0x242438, 1.25], fog: [0x333c68, 45, 260], cloud: 0x101630, stars: 0.6, storm: 0, rays: 0 },
  night: { top: 0x050a1e, mid: 0x1d3058, bot: 0x0b1228, sun: [0.75, 0.85, 1], dir: [-0.15, 0.3, -0.94], sunL: [0x86a4ff, 0.8], hemi: [0x40589a, 0x141826, 1.0], fog: [0x15223f, 35, 220], cloud: 0x070c1c, stars: 1, storm: 0, rays: 0.3 },
  storm: { top: 0x0a0518, mid: 0x2a1850, bot: 0x120a24, sun: [0.1, 0.05, 0.2], dir: [0, 0.6, -0.8], sunL: [0x8a70d8, 0.9], hemi: [0x6a50a8, 0x141020, 1.1], fog: [0x1e1238, 50, 300], cloud: 0x0a0618, stars: 0, storm: 1, rays: 0 },
  sunset: { top: 0x2b2a63, mid: 0xe8743c, bot: 0x9c4c74, sun: [1.0, 0.66, 0.28], dir: [0.12, 0.13, -0.98], sunL: [0xff9c50, 2.1], hemi: [0x9c80c8, 0x40284a, 1.15], fog: [0xb4647a, 150, 600], cloud: 0x26142c, stars: 0.25, storm: 0, rays: 0.6 },
};

export function buildShots() {
  const R = buildRealm(), Cv = buildCave();
  const fx = new Particles(14000), soft = new Particles(3000, false);
  const caveFx = new Particles(6000), caveSoft = new Particles(1500, false);
  R.scene.add(fx.obj, soft.obj); Cv.scene.add(caveFx.obj, caveSoft.obj);
  const player = makePlayer(); R.scene.add(player.obj);
  const cavePlayer = makePlayer(); Cv.scene.add(cavePlayer.obj);
  const sword = makeSword(); R.scene.add(sword);
  const rabbit = makeRabbit(); R.scene.add(rabbit);

  const tex = { c: runeTex('circle', 1), s: runeTex('square', 5), b: runeTex('bagua', 9), r: runeTex('thin') };
  const pool = [];
  const R_ = (scene, t, col, k = 1) => { const m = ring(tex[t], C(col, k), 1); scene.add(m); pool.push(m); return m; };

  // ---- stele extras
  const steleRings = [['c', 0x4ff2ff], ['s', 0xffd36a], ['b', 0xa862ff], ['c', 0xff5a62]].map(([t, c]) => R_(R.scene, t, c, 0.62));
  const glyphTex = canvasTex(96, 128, (g) => { g.fillStyle = '#fff'; g.font = 'bold 34px "KaiTi","SimSun",serif'; g.textAlign = 'center'; [...'靈根'].forEach((c, i) => g.fillText(c, 48, 50 + i * 42)); g.strokeStyle = '#fff'; g.lineWidth = 3; g.strokeRect(12, 8, 72, 112); }, false);
  const glyph = ring(glyphTex, C(0x9ff8ff, 1.3), 1); glyph.rotation.x = 0; glyph.position.set(0.5, 3.9, 7.02); R.scene.add(glyph);
  const stelePillars = [CYAN, GOLD, VIOLET, RED].map((c) => { const r = new Ribbon(2, c); R.scene.add(r.obj); return r; });

  // ---- meditation rings
  const medRings = [0, 1, 2, 3].map((i) => R_(R.scene, i ? 'r' : 'c', 0x58d8ff, 0.55));
  // ---- farm
  const crops = [];
  for (let x = -26; x <= -10; x++) for (let z = 3; z <= 16; z++) {
    if ((x + 26) % 4 === 3 || hash(x * 17 + z * 5) < 0.3) continue;
    const kind = ['dew', 'lotus', 'flame'][Math.floor((x + 26) / 4) % 3];
    const p = plant(kind, x * 31 + z); p.obj.position.set(x + 0.5, 1, z + 0.5); p.obj.scale.setScalar(0.7 + hash(x + z * 9) * 0.45);
    R.scene.add(p.obj); crops.push({ ...p, kind, x: x + 0.5, z: z + 0.5 });
  }
  const farmRings = [R_(R.scene, 'b', 0x7dffc0, 0.55), R_(R.scene, 'c', 0x4ff2ff, 0.45)];
  // ---- tribulation
  const hexCv = canvasTex(256, 256, (g) => {
    g.strokeStyle = '#fff'; g.lineWidth = 3; const s = 256 / 9, h = s * Math.sqrt(3) / 2;
    for (let row = -1; row < 12; row++) for (let col = -1; col < 7; col++) {
      const cx = col * s * 1.5, cy = row * h * 2 + (col % 2 ? h : 0);
      g.beginPath(); for (let k = 0; k <= 6; k++) g[k ? 'lineTo' : 'moveTo'](cx + Math.cos(k * Math.PI / 3) * s, cy + Math.sin(k * Math.PI / 3) * s); g.stroke();
    }
  }, false);
  hexCv.wrapS = hexCv.wrapT = THREE.RepeatWrapping;
  const barrierMat = new THREE.ShaderMaterial({
    transparent: true, depthWrite: false, side: THREE.DoubleSide, blending: THREE.AdditiveBlending,
    uniforms: { map: { value: hexCv }, time: { value: 0 }, hit: { value: 0 }, hitPos: { value: V() }, a: { value: 0 } },
    vertexShader: `varying vec2 u; varying vec3 w; varying float edge; void main(){ u=uv; vec4 p=modelMatrix*vec4(position,1.); w=p.xyz; gl_Position=projectionMatrix*viewMatrix*p;
      vec3 n=normalize(mat3(modelMatrix)*normal); edge=1.-abs(dot(n,normalize(cameraPosition-p.xyz))); }`,
    fragmentShader: `uniform sampler2D map; uniform float time,hit,a; uniform vec3 hitPos; varying vec2 u; varying vec3 w; varying float edge;
      void main(){ float h=texture2D(map,u*vec2(6.,2.)).a; float scan=pow(.5+.5*sin(w.y*2.-time*5.),6.);
        float d=distance(w,hitPos); float rip=hit*(exp(-d*.45)+exp(-pow(d-(1.-hit)*14.,2.)));
        vec3 col=mix(vec3(.15,.85,1.),vec3(1.,.8,.3),clamp(rip,0.,1.));
        float al=a*(.035+h*(.28+.25*scan)+pow(edge,3.)*.3+rip*(.3+h*1.4));
        gl_FragColor=vec4(col,al); }`,
  });
  const barrier = new THREE.Group();
  const wall = new THREE.Mesh(new THREE.CylinderGeometry(4.6, 5.4, 3.4, 6, 1, true), barrierMat); wall.position.y = 1.7;
  const cap = new THREE.Mesh(new THREE.ConeGeometry(4.6, 3, 6, 1, true), barrierMat); cap.position.y = 4.9;
  wall.renderOrder = cap.renderOrder = 3;
  barrier.add(wall, cap); barrier.position.copy(SUMMIT); R.scene.add(barrier);
  const arrayRings = [R_(R.scene, 'b', 0x4ff2ff, 0.9), R_(R.scene, 'c', 0xffd36a, 0.7)];
  const impactRings = Array.from({ length: 8 }, () => R_(R.scene, 'r', 0x9aa8ff, 1.3));
  const cracks = canvasTex(256, 256, (g) => {
    g.strokeStyle = '#fff'; g.lineCap = 'square';
    for (let i = 0; i < 9; i++) { let x = 128, y = 128, a = i / 9 * TAU; for (let k = 0; k < 9; k++) { g.lineWidth = Math.max(2, 9 - k); g.beginPath(); g.moveTo(x, y); a += (hash(i * 13 + k) - 0.5) * 1.3; x += Math.cos(a) * 14; y += Math.sin(a) * 14; x = Math.round(x / 8) * 8; y = Math.round(y / 8) * 8; g.lineTo(x, y); g.stroke(); } }
  });
  // strikes: [time, ground offset x, z, blocked by barrier]
  const STRIKES = [[2.6, -1, 0.5, 1], [4.3, 6, 3, 0], [5.4, 1.2, -0.5, 1], [6.7, -6, 1, 0], [7.9, 0, 1, 1], [8.9, 4, 5.5, 0], [9.7, -4, 5, 0], [10.9, 0, 0, 1], [12.2, 0, 0, 1]];
  const crackMeshes = STRIKES.map(([, x, z, blocked], i) => { if (blocked) return null; const m = ring(cracks, C(0x8fa0ff, 1.6), 5); m.position.set(SUMMIT.x + x, SUMMIT.y + 0.04, SUMMIT.z + z); m.rotation.z = i; R.scene.add(m); return m; });
  const boltA = Array.from({ length: 6 }, () => new Ribbon(70, 0xbfd0ff));
  const boltB = Array.from({ length: 6 }, () => new Ribbon(70, 0x6a3cff));
  boltA.concat(boltB).forEach((b) => R.scene.add(b.obj));
  const debris = new THREE.InstancedMesh(new THREE.BoxGeometry(0.32, 0.32, 0.32), new THREE.MeshLambertMaterial({ color: 0x8890a8, emissive: 0x241e50 }), 400); debris.frustumCulled = false; R.scene.add(debris);
  const stormLight = new THREE.PointLight(0x8aa0ff, 0, 80, 1.2); R.scene.add(stormLight);
  const bodyLight = new THREE.PointLight(0x55e8ff, 0, 14, 1.5); R.scene.add(bodyLight);

  // ---- sword flight
  const trail = new Ribbon(48, 0x2aa0ff), trailCore = new Ribbon(48, 0xcff4ff);
  R.scene.add(trail.obj, trailCore.obj);
  const ghosts = Array.from({ length: 5 }, (_, i) => {
    const g = makeSword(), mat = new THREE.MeshBasicMaterial({ color: C(i % 2 ? 0x6a7bff : 0x3ad8ff), transparent: true, opacity: 0.3 - i * 0.045, blending: THREE.AdditiveBlending, depthWrite: false });
    g.traverse((o) => { if (o.isMesh) o.material = mat; }); R.scene.add(g); return g;
  });
  const crescentMat = new THREE.ShaderMaterial({
    transparent: true, depthWrite: false, side: THREE.DoubleSide, blending: THREE.AdditiveBlending, uniforms: { a: { value: 0 } },
    vertexShader: `varying vec2 p; void main(){ p=position.xy; gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.); }`,
    fragmentShader: `uniform float a; varying vec2 p; void main(){ float r=length(p); float r2=length(p-vec2(0.,-.38)); if(r>1.||r2<.93) discard;
      float k=smoothstep(.7,1.,r); vec3 c=mix(vec3(.1,.45,1.),vec3(.85,1.,1.),k); gl_FragColor=vec4(c*1.6,a*(.25+k)); }`,
  });
  const crescent = new THREE.Mesh(new THREE.PlaneGeometry(2, 2), crescentMat); R.scene.add(crescent);
  const shock = [R_(R.scene, 'r', 0x8fe8ff, 1.5), R_(R.scene, 'r', 0xffd36a, 1.2), R_(R.scene, 'c', 0x6a7bff, 1)];
  const rabbitIsle = new THREE.Group();
  { // small rock the beast stands on
    const geo = new THREE.BoxGeometry(1, 1, 1), top = new THREE.MeshLambertMaterial({ color: 0x4a8a60 }), rock = new THREE.MeshLambertMaterial({ color: 0x6a7080 });
    for (let x = -3; x <= 3; x++) for (let z = -3; z <= 3; z++) for (let y = 0; y < 4; y++) {
      if (Math.hypot(x, z) > 3.4 - y * 0.9) continue;
      const m = new THREE.Mesh(geo, y ? rock : top); m.position.set(x, -y - 0.5, z); rabbitIsle.add(m);
    }
    R.scene.add(rabbitIsle);
  }
  // ---- finale
  const gates = [[-34, 22, -62], [40, 26, -66], [2, 40, -96]].map(([x, y, z], i) => {
    const g = new THREE.Group(), gm = new THREE.MeshBasicMaterial({ color: C(0xffd36a, 1.15) });
    const add = (w, h, px, py) => { const m = new THREE.Mesh(new THREE.BoxGeometry(w, h, 1.6), gm); m.position.set(px, py, 0); g.add(m); };
    add(2, 14, -6, 7); add(2, 14, 6, 7); add(18, 2, 0, 14); add(22, 1.4, 0, 17); add(3, 1, -11, 18); add(3, 1, 11, 18);
    const door = new THREE.Mesh(new THREE.PlaneGeometry(10, 13), new THREE.MeshBasicMaterial({ color: C(0xfff0c0), transparent: true, opacity: 0.6, blending: THREE.AdditiveBlending, depthWrite: false }));
    door.position.y = 6.5; g.add(door); g.position.set(x, y, z); R.scene.add(g); return { g, door, s: i === 2 ? 1.5 : 1 };
  });
  const ley = [];
  const nodes = [...PEAKS, ...RISERS].map((p) => p.clone().add(V(0, 9, 0)));
  const hub = SUMMIT.clone().add(V(0, -1, 0));
  nodes.forEach((n, i) => { ley.push([hub, n, i]); if (i < 6) ley.push([n, nodes[6 + ((i + 1) % 8)], i + 20]); });
  const leyR = ley.map(([, , i]) => { const r = new Ribbon(40, i % 2 ? 0x4ff2ff : 0xffcf6a); R.scene.add(r.obj); return r; });
  const finRings = Array.from({ length: 6 }, (_, i) => R_(R.scene, ['c', 's', 'b', 'r', 'r', 'r'][i], i < 3 ? 0xffd36a : 0x9ff0ff, 0.75));
  const talTex = canvasTex(32, 80, (g) => { g.fillStyle = '#f4d67a'; g.fillRect(0, 0, 32, 80); g.fillStyle = '#c0282c'; g.fillRect(2, 2, 28, 3); g.fillRect(2, 75, 28, 3); g.font = 'bold 20px "KaiTi","SimSun",serif'; g.textAlign = 'center'; [...'鎮靈符'].forEach((c, i) => g.fillText(c, 16, 24 + i * 22)); }, false);
  const talismans = Array.from({ length: 14 }, () => { const m = new THREE.Mesh(new THREE.PlaneGeometry(0.45, 1.1), new THREE.MeshBasicMaterial({ map: talTex, side: THREE.DoubleSide, color: C(0xffffff, 1.05) })); R.scene.add(m); return m; });

  let shotCam;

  /* ---------- shared ambience ---------- */
  function mood(name, t, o = {}) {
    const m = MOODS[name], u = R.sky.material.uniforms;
    u.top.value.set(m.top); u.mid.value.set(m.mid); u.bot.value.set(m.bot); u.sunCol.value.setRGB(...m.sun); u.sunDir.value.set(...m.dir).normalize();
    u.stars.value = m.stars; u.storm.value = m.storm; u.time.value = t; u.flash.value = o.flash || 0;
    R.sun.color.set(m.sunL[0]); R.sun.intensity = m.sunL[1]; R.sun.position.set(...m.dir).multiplyScalar(100);
    if (name === 'sunset' || name === 'dawn') R.sun.position.set(0.5, 0.35, 0.6).multiplyScalar(100);
    R.hemi.color.set(m.hemi[0]); R.hemi.groundColor.set(m.hemi[1]); R.hemi.intensity = m.hemi[2];
    R.scene.fog.color.set(m.fog[0]); R.scene.fog.near = m.fog[1]; R.scene.fog.far = m.fog[2];
    R.clouds.userData.mat.emissive.set(m.cloud); R.clouds.position.x = Math.sin(t * 0.03) * 8 + t * 0.15;
    return m;
  }
  function ambient(t, center, n = 260, rad = 16) {
    for (let i = 0; i < n; i++) {
      const petal = i % 3 === 0;
      const x = center.x + ((hash(i) * rad * 2 + t * (petal ? 0.8 : 0.15)) % (rad * 2)) - rad;
      const y = center.y + ((hash(i + 1) * 9 + 900 + t * (petal ? -0.35 : 0.3)) % 9) + Math.sin(t + i) * 0.2;
      const z = center.z + (hash(i + 2) - 0.5) * rad * 2;
      if (petal) fx.add(x, y, z, PINK, 0.55, 0.13, 2);
      else fx.add(x, y, z, i % 2 ? GOLD : CYAN, 0.35 + 0.35 * Math.sin(t * 3 + i), 0.07, i % 17 ? 0 : 3);
    }
  }
  function mistLayer(t, center, rad, n, col, a, y = 0.6) {
    for (let i = 0; i < n; i++) {
      const x = center.x + ((hash(i * 3) * rad * 2 + t * (0.3 + hash(i) * 0.5)) % (rad * 2)) - rad;
      const fade = Math.sin(((x - center.x + rad) / (rad * 2)) * Math.PI);
      soft.add(x, center.y + y + hash(i * 5) * 0.8, center.z + (hash(i * 7) - 0.5) * rad * 2, col, a * fade, 2.5 + hash(i * 9) * 3, 1);
    }
  }
  function aura(P, p, t, k, cols = [CYAN, GOLD], r = 0.75, h = 2.4) {
    if (k <= 0) return;
    for (let i = 0; i < 150; i++) {
      const u = (t * (0.5 + hash(i) * 0.8) + hash(i + 3)) % 1, a = hash(i + 7) * TAU + t * 1.2;
      const rr = r * (0.6 + hash(i + 11) * 0.6) * (1 - u * 0.5);
      P.add(p.x + Math.cos(a) * rr, p.y + u * h * (0.7 + k * 0.3), p.z + Math.sin(a) * rr, cols[i % cols.length], k * Math.sin(u * Math.PI) * 0.8, 0.09 + hash(i) * 0.08, 0);
    }
    P.add(p.x, p.y + 1, p.z, cols[0], 0.1 * k * (0.85 + 0.15 * Math.sin(t * 17)), 3.4, 1);
  }
  function reset() {
    pool.forEach((m) => (m.visible = false));
    player.obj.visible = sword.visible = rabbit.visible = rabbitIsle.visible = glyph.visible = barrier.visible = debris.visible = crescent.visible = false;
    [trail, trailCore, ...stelePillars, ...boltA, ...boltB, ...leyR].forEach((r) => (r.obj.visible = false));
    ghosts.forEach((g) => (g.visible = false)); talismans.forEach((m) => (m.visible = false));
    gates.forEach((g) => (g.g.visible = false)); R.risers.forEach((g) => (g.visible = false));
    crackMeshes.forEach((m) => m && (m.visible = false));
    stormLight.intensity = 0; bodyLight.intensity = 0; bodyLight.color.set(0x55e8ff); bodyLight.distance = 14;
    player.obj.rotation.set(0, 0, 0, 'XYZ'); sword.scale.setScalar(1); sword.rotation.set(0, 0, 0);
  }

  const shots = [];
  const shot = (dur, scene, title, sub, cam, update) => shots.push({ dur, scene, title, sub, cam, update });

  /* 1. realm */
  shot(17, R.scene, '雲海仙山', 'The Immortal Mountains', path([
    [0, [150, 62, 190], [0, 6, -40], 52], [4, [78, 46, 128], [-10, 8, -30], 52], [8, [8, 34, 88], [-4, 10, -24], 55],
    [11.5, [-30, 20, 46], [-4, 8, -14], 56], [14, [-7, 7, 24], [0, 4, -8], 52], [17, [0.5, 3.2, 1], [0.5, 2.6, -18], 48]]),
  (t) => {
    const m = mood('dawn', t);
    mistLayer(t, V(0, 0, 0), 46, 90, C(0xe0c8d8), 0.12, 0.4);
    for (let i = 0; i < 520; i++) { // drifting cloud puffs the camera flies through
      const g = Math.floor(i / 20), cx = (hash(g) - 0.5) * 220 + t * 1.5, cz = (hash(g + 40) - 0.35) * 200, cy = -8 + hash(g + 80) * 44;
      if (Math.hypot(cx, cz) < 46 && cy < 34) continue;
      soft.add(cx + (hash(i) - 0.5) * 22, cy + (hash(i + 1) - 0.5) * 4, cz + (hash(i + 2) - 0.5) * 16, C(0xf0c8c4), 0.13, 9 + hash(i + 3) * 9, 1);
    }
    ambient(t, V(0, 2, 4), 500, 34);
    for (let i = 0; i < 60; i++) fx.add(SPRING.x + (hash(i) - 0.5) * 7, 0.8 + ((t * 0.4 + hash(i + 1)) % 1) * 4, SPRING.z + (hash(i + 2) - 0.5) * 7, CYAN, 0.6, 0.14);
    return { rays: m.rays, focus: 60, dof: 0.35, fadeIn: 2.5, sunDir: m.dir, rayCol: C(0xffd8a0) };
  });

  /* 2. spirit root ritual */
  shot(13, R.scene, '靈根測試', 'Spirit Root Awakening', path([
    [0, [7, 2.4, 16], [0, 2.6, 7], 46], [4, [3.2, 3, 15.5], [0.3, 2.8, 7], 46], [8, [-8, 7.5, 16], [0.5, 2.2, 7.5], 52], [13, [-4, 4.2, 17.5], [0.5, 3.6, 7], 50]]),
  (t) => {
    const m = mood('dusk', t);
    const on = smooth(2.2, 3.4, t), burst = Math.exp(-Math.pow((t - 9.5) * 1.6, 2));
    player.obj.visible = true; player.obj.position.set(0.5, 1, 7.95); player.obj.rotation.y = Math.PI;
    player.pose(t > 1.2 && t < 7 ? 'reach' : 'stand', t, 0.08 + on * 0.25);
    const sizes = [6, 8.4, 10.8, 13.2];
    steleRings.forEach((r, i) => { const a = smooth(2.6 + i * 0.7, 3.6 + i * 0.7, t); setRing(r, 0.5, 1.04 + i * 0.03 + a * i * 0.05, 7, sizes[i] * (0.3 + 0.7 * a) * (1 + burst * 0.12), t * (i % 2 ? -0.5 : 0.35) * (1 + i * 0.15), a * 0.9); });
    glyph.visible = on > 0; glyph.material.opacity = on * (0.8 + 0.2 * Math.sin(t * 6)); glyph.scale.set(1.9, 2.6, 1);
    const cols = [CYAN, GOLD, VIOLET, RED];
    cols.forEach((c, i) => {
      const a = i / 4 * TAU + Math.PI / 4, x = 0.5 + Math.cos(a) * 5.2, z = 7 + Math.sin(a) * 5.2, h = smooth(4.5 + i * 0.6, 5.5 + i * 0.6, t);
      stelePillars[i].set([V(x, 1, z), V(x, 1 + h * 14, z)], shotCam, 0.7 + burst, h * 0.42, null, (u) => 1 - u);
      fx.add(x, 1.4, z, c, h, 1.8, 1);
    });
    for (let i = 0; i < 700; i++) {
      const u = (t * (0.12 + hash(i) * 0.25) + hash(i + 1)) % 1, a = hash(i + 2) * TAU + t * 0.4 + u * 2, r = 1 + hash(i + 3) * 6;
      const petal = i % 8 === 0;
      fx.add(0.5 + Math.cos(a) * r, 1 + u * 7, 7 + Math.sin(a) * r, petal ? PINK : cols[i % 4], on * Math.sin(u * Math.PI) * (petal ? 0.7 : 0.9), petal ? 0.2 : 0.07, petal ? 2 : i % 23 ? 0 : 3);
    }
    if (t < 7) for (let i = 0; i < 40; i++) { const u = (t * 0.9 + i / 40) % 1; fx.add(lerp(0.5, 0.75, u) + Math.sin(u * 9 + i) * 0.2, lerp(3.4, 2.4, u), lerp(7.1, 7.8, u), CYAN, on, 0.1); }
    fx.add(0.5, 3.6, 7.2, CYAN, on * 0.16 + burst * 0.22, 4 + burst * 6, 1);
    aura(fx, player.obj.position, t, smooth(8.8, 10, t), [CYAN, GOLD, VIOLET, RED]);
    bodyLight.position.set(0.5, 3.5, 8); bodyLight.intensity = on * 7 + burst * 12;
    mistLayer(t, V(0, 0, 7), 14, 60, C(0x8898d8), 0.13, 0.7);
    return { focus: shotCam.position.distanceTo(STELE), dof: 1, flash: burst * 0.12, flashCol: C(0x9fe8ff), bloom: 0.9 + burst * 0.3 };
  });

  /* 3. meditation at the spring */
  const med = V(11.3, 1, 9.5);
  shot(12, R.scene, '吐納煉氣', 'Qi Gathering at the Spirit Spring', path([
    [0, [3, 5.5, 17], [14, 1.6, 9], 45], [4, [7.2, 3, 15], [12.4, 1.8, 9.4], 44], [8, [11.6, 2.3, 14.2], [11.6, 1.9, 9.4], 42], [12, [15.5, 3.6, 14.5], [11.4, 2, 9.4], 44]]),
  (t) => {
    mood('dusk', t);
    player.obj.visible = true; player.obj.position.copy(med); player.obj.rotation.y = Math.PI * 0.28; player.pose('meditate', t, 0.05);
    const breath = 0.5 + 0.5 * Math.sin(t * 1.7), prog = smooth(1, 10, t);
    for (let s = 0; s < 3; s++) for (let i = 0; i < 90; i++) {
      const u = (i / 90 + t * 0.16) % 1, a = u * TAU * 2.5 + s * TAU / 3 + t * 0.7, r = 1.5 - u * 0.8 + breath * 0.15;
      fx.add(med.x + Math.cos(a) * r, med.y + u * 3, med.z + Math.sin(a) * r, s === 1 ? JADE : BLUE, Math.sin(u * Math.PI) * 0.75 * smooth(0, 3, t), 0.11);
      if (i % 6 === 0) soft.add(med.x + Math.cos(a) * r, med.y + u * 3, med.z + Math.sin(a) * r, C(0x86ccff), 0.14 * Math.sin(u * Math.PI), 1.3, 1);
    }
    for (let i = 0; i < 46; i++) { // droplets: spring -> chest
      const u = (t * 0.28 + hash(i)) % 1;
      const sx = SPRING.x + (hash(i + 1) - 0.5) * 6, sz = SPRING.z + (hash(i + 2) - 0.5) * 6, e = u * u * (3 - 2 * u);
      const x = lerp(sx, med.x, e), z = lerp(sz, med.z, e), y = lerp(1.05, med.y + 0.75, e) + Math.sin(u * Math.PI) * (1.5 + hash(i + 3) * 1.5);
      const a = smooth(0, 0.1, u) * smooth(1.5, 2.5, t);
      fx.add(x, y, z, CYAN, a, 0.2); fx.add(x, y, z, BLUE, a * 0.35, 0.7, 1);
    }
    medRings.forEach((r, i) => {
      if (i === 0) setRing(r, med.x, 1.05, med.z, 4.6 + breath * 0.5, t * 0.3, 0.8 * smooth(0, 2, t));
      else { const u = (t * 0.3 + i / 3) % 1; setRing(r, med.x, 1.07, med.z, 1 + u * 13, 0, (1 - u) * 0.55 * smooth(1, 3, t)); }
    });
    // blocks, grass and crystals resonate with the breath
    for (let i = 0; i < 240; i++) {
      const x = Math.floor(med.x + (hash(i) - 0.5) * 16) + 0.5, z = Math.floor(med.z + (hash(i + 9) - 0.5) * 16) + 0.5;
      const wave = 0.5 + 0.5 * Math.sin(t * 1.7 - Math.hypot(x - med.x, z - med.z) * 0.7);
      fx.add(x + (hash(i + 3) - 0.5) * 0.7, 1.1 + wave * 0.25, z + (hash(i + 4) - 0.5) * 0.7, i % 3 ? BLUE : JADE, wave * wave * 0.7, 0.09);
    }
    for (const [x, y, z] of [[21.5, 3.5, 4.5], [22.5, 2.5, 6.5], [12.5, 2.5, 5.5], [20.5, 4.5, 14.5], [13.5, 1.8, 14.5]]) fx.add(x, y, z, CYAN, 0.08 + breath * 0.14, 2.2, 1);
    fx.add(med.x, med.y + 0.75, med.z, CYAN, (0.07 + prog * 0.15) * (0.7 + breath * 0.3), 0.9 + prog * 0.5, 1);
    // cultivation progress: 36 motes circle overhead and light one by one
    const rgt = V().setFromMatrixColumn(shotCam.matrixWorld, 0), up = V().setFromMatrixColumn(shotCam.matrixWorld, 1);
    for (let i = 0; i < 36; i++) {
      const a = Math.PI / 2 - i / 36 * TAU, lit = i / 36 < prog;
      const q = med.clone().add(V(0, 2.3, 0)).addScaledVector(rgt, Math.cos(a) * 0.38).addScaledVector(up, Math.sin(a) * 0.38);
      fx.add(q.x, q.y, q.z, lit ? CYAN : BLUE, lit ? 1 : 0.2, lit ? 0.07 : 0.045);
    }
    bodyLight.position.set(med.x, 2.5, med.z + 0.8); bodyLight.intensity = 2 + breath * 2.5 + prog * 2;
    mistLayer(t, V(15, 0, 9), 11, 80, C(0x9ac8ee), 0.18, 0.5);
    ambient(t, V(14, 1, 9), 140, 10);
    return { focus: shotCam.position.distanceTo(med), dof: 1.3 };
  });

  /* 4. spirit farm */
  shot(12, R.scene, '靈田藥圃', 'The Spirit Fields', path([
    [0, [-16.5, 3, 24], [-18, 1.2, 10], 50], [4, [-19.5, 2.3, 17], [-20, 1.2, 6], 52], [8, [-21, 2.6, 11.5], [-16, 1.4, 5], 54], [12, [-12, 7.5, 21], [-18, 1, 8], 50]]),
  (t) => {
    const m = mood('night', t);
    const F = V(-18, 1, 9.5);
    crops.forEach((c, i) => {
      c.obj.rotation.y = Math.sin(t * 1.3 + c.x * 0.7 + c.z) * 0.12;
      const col = c.kind === 'dew' ? CYAN : c.kind === 'lotus' ? C(0xbcc8ff) : ORANGE;
      fx.add(c.x, 1.45, c.z, col, 0.05 * (0.7 + 0.3 * Math.sin(t * 2 + i)), 1.4, 1);
      if (c.kind === 'dew') { const u = (t * 0.6 + hash(i)) % 1; fx.add(c.x + 0.15, 1.85 - u * u * 0.8, c.z + 0.1, CYAN, 1 - u, 0.07); }
      else if (i % 2 === 0) { const u = (t * 0.3 + hash(i)) % 1; fx.add(c.x + Math.sin(u * 8 + i) * 0.2, 1.4 + u * 1.3, c.z, c.kind === 'flame' ? (i % 4 ? ORANGE : GOLD) : col, (1 - u) * 0.8, 0.07); }
    });
    setRing(farmRings[0], F.x, 2.35, F.z, 5.5, t * 0.35, 0.65); setRing(farmRings[1], F.x, 2.3, F.z, 7.5, -t * 0.25, 0.55);
    for (let i = 0; i < 8; i++) { // lantern orbs
      const a = i / 8 * TAU + t * 0.6, x = F.x + Math.cos(a) * 2.9, z = F.z + Math.sin(a) * 2.9, y = 3 + Math.sin(t * 2 + i) * 0.25;
      const c = i % 2 ? GOLD : JADE;
      fx.add(x, y, z, c, 1, 0.3); fx.add(x, y - 0.22, z, RED, 0.9, 0.12); fx.add(x, y, z, c, 0.4, 1.5, 1);
      for (let k = 1; k < 10; k++) { const b = a - k * 0.07; fx.add(F.x + Math.cos(b) * 2.9, y, F.z + Math.sin(b) * 2.9, c, 0.4 * (1 - k / 10), 0.1); }
    }
    fx.add(F.x, 3.2, F.z, JADE, 0.35, 2.4, 1);
    for (let i = 0; i < 90; i++) { // spirit fireflies
      const x = -18 + Math.sin(t * (0.2 + hash(i) * 0.3) + i * 3) * 8 + (hash(i + 2) - 0.5) * 3, z = 10 + Math.cos(t * (0.17 + hash(i + 5) * 0.3) + i * 7) * 8, y = 1.5 + hash(i + 8) * 2.4 + Math.sin(t * 2 + i) * 0.3;
      const blink = Math.max(0, Math.sin(t * 2.6 + i * 2.1));
      fx.add(x, y, z, C(0xd8ff7a), blink, 0.09); fx.add(x, y, z, C(0x9aff5a), blink * 0.3, 0.55, 1);
    }
    mistLayer(t, V(-18, 0, 9), 11, 90, C(0x7a98d0), 0.15, 0.55);
    bodyLight.position.set(F.x, 4, F.z); bodyLight.intensity = 7; bodyLight.distance = 16;
    player.obj.visible = true; player.obj.position.set(-8.3, 1, 8); player.obj.rotation.y = -Math.PI / 2; player.pose('stand', t);
    return { rays: m.rays, rayCol: C(0x90a8ff), focus: shotCam.position.distanceTo(F) * 0.75, dof: 1.4, sunDir: m.dir };
  });

  /* 5. alchemy */
  const caveCam = path([
    [0, [6, 4, 11.5], [0.5, 3, 0.5], 48], [4, [3.5, 4.5, 10.5], [0.5, 3.6, 0.5], 46], [7.5, [-2, 6.2, 9.5], [0.5, 5.8, 0.5], 48], [10, [-5.5, 4.2, 9], [0.5, 3.6, 2.6], 48], [13, [-2.5, 3.2, 11], [0.5, 2.6, 4], 46]]);
  shot(13, Cv.scene, '丹房煉藥', 'Pill Refinement', (t, cam) => { caveCam(t, cam); shake(cam, t, 0.035 * (smooth(3, 4.5, t) - smooth(5.2, 6.2, t)) + (t > 10.3 ? 0.08 * Math.exp(-(t - 10.3) * 3) : 0)); },
  (t) => {
    const heat = 0.5 + smooth(0, 4, t) * 0.8 - smooth(8, 11, t) * 0.5;
    const open = smooth(4.2, 5.4, t);
    Cv.lid.position.set(0.5 + open * 0.5, 5 + open * 0.55 + (t > 2 && t < 4.2 ? Math.abs(Math.sin(t * 23)) * 0.09 : 0), 0.5 - open * 1.3); Cv.lid.rotation.x = -open * 0.6;
    const P = cavePlayer; P.obj.position.set(0.5, 1, 5.6); P.obj.rotation.y = Math.PI;
    P.pose(t > 8.2 && t < 10.6 ? 'reach' : t >= 10.6 ? 'raise' : 'stand', t, 0.08 + smooth(10, 10.5, t) * 0.5);
    for (let i = 0; i < 260; i++) { // flames
      const u = (t * (1 + hash(i)) + hash(i + 1)) % 1, a = hash(i + 2) * TAU, r = 1.9 - u * 0.5 + hash(i + 3) * 0.3;
      caveFx.add(0.5 + Math.cos(a) * r, 1 + u * 2.3 * heat * (0.5 + hash(i + 4)), 0.5 + Math.sin(a) * r, u < 0.3 ? GOLD : u < 0.7 ? ORANGE : RED, (1 - u) * 0.7 * Math.min(1, heat), 0.3 * (1 - u * 0.6));
    }
    for (let i = 0; i < 160; i++) { const u = (t * (0.2 + hash(i) * 0.3) + hash(i + 5)) % 1, a = hash(i + 6) * TAU + u * 3; caveFx.add(0.5 + Math.cos(a) * (1 + u * 3), 1.5 + u * 8, 0.5 + Math.sin(a) * (1 + u * 3), i % 3 ? ORANGE : GOLD, Math.sin(u * Math.PI), 0.06); }
    for (let k = 0; k < 9; k++) { // smoke rings
      const u = (t * 0.22 + k / 9) % 1, r = 0.8 + u * 2.6;
      for (let i = 0; i < 28; i++) { const a = i / 28 * TAU + k; caveSoft.add(0.5 + Math.cos(a) * r, 5.2 + u * 5, 0.5 + Math.sin(a) * r, C(0xc8b8d8), 0.3 * Math.sin(u * Math.PI), 0.55 + u, 1); }
    }
    const tints = [C(0x8a5ad8), C(0x3ac8a8), C(0xe8804a)];
    for (let i = 0; i < 150; i++) { const a = hash(i) * TAU + t * (0.15 + hash(i + 1) * 0.2), r = 2 + hash(i + 2) * 4.5; caveSoft.add(0.5 + Math.cos(a) * r, 1.2 + hash(i + 3) * 2 + Math.sin(t + i) * 0.3, 0.5 + Math.sin(a) * r, tints[i % 3], 0.11, 2.2, 1); }
    const rise = smooth(4.8, 7.6, t), absorb = smooth(8.6, 10.3, t);
    const pill = V(0.5, lerp(4.6, 6.8, rise), 0.5).lerp(V(0.5, 2.4, 5.5), absorb); pill.y += Math.sin(absorb * Math.PI) * 0.8;
    const alive = t > 4.8 && t < 10.3;
    if (alive) {
      const s = 0.3 * (1 - absorb * 0.5);
      for (let i = 0; i < 130; i++) { const y = 1 - (i / 129) * 2, rr = Math.sqrt(Math.max(0, 1 - y * y)), a = i * 2.39996 + t * 2.2; caveFx.add(pill.x + Math.cos(a) * rr * s, pill.y + y * s, pill.z + Math.sin(a) * rr * s, i % 9 ? GOLD : WHITE, 0.9, 0.09); }
      caveFx.add(pill.x, pill.y, pill.z, GOLD, 0.5, 2.2, 1); caveFx.add(pill.x, pill.y, pill.z, WHITE, 0.45, 4, 3);
      for (let k = 0; k < 3; k++) { const u = (t * 0.7 + k / 3) % 1, r = 0.3 + u * 2.6; for (let i = 0; i < 72; i++) { const a = i / 72 * TAU; caveFx.add(pill.x + Math.cos(a) * r, pill.y + Math.sin(a) * r * 0.22, pill.z + Math.sin(a) * r, GOLD, (1 - u) * 0.8 * rise, 0.06); } }
      for (let i = 0; i < 40; i++) { const u = (t * 1.5 + hash(i)) % 1; const q = V(0.5, 4.4, 0.5).lerp(pill, u); caveFx.add(q.x + Math.sin(i + t * 4) * 0.25 * (1 - u), q.y, q.z + Math.cos(i + t * 4) * 0.25 * (1 - u), GOLD, (1 - u) * (1 - absorb), 0.08); }
    }
    const boom = t > 10.3 ? Math.exp(-(t - 10.3) * 1.6) : 0;
    if (t > 10.3) {
      for (let i = 0; i < 300; i++) { const a = hash(i) * TAU, b = (hash(i + 1) - 0.5) * 3, r = (1 - Math.exp(-(t - 10.3) * 2)) * (2 + hash(i + 2) * 3); caveFx.add(0.5 + Math.cos(a) * Math.cos(b) * r, 2.2 + Math.sin(b) * r, 5.6 + Math.sin(a) * Math.cos(b) * r, i % 2 ? GOLD : ORANGE, boom, 0.1); }
      aura(caveFx, P.obj.position, t, 0.5 + boom * 0.5, [GOLD, ORANGE], 0.8 + boom * 0.9, 2.6 + boom * 1.2);
    }
    Cv.fire.intensity = 22 + heat * 26 + Math.sin(t * 19) * 5 + Math.sin(t * 31) * 3;
    Cv.pill.intensity = (alive ? 36 * rise : 0) + boom * 24; Cv.pill.position.copy(alive ? pill : V(0.5, 3, 5.6));
    return { focus: shotCam.position.distanceTo(alive ? pill : V(0.5, 3, 3)), dof: 1.2, flash: boom * 0.16, flashCol: GOLD, bloom: 0.85 };
  });

  /* 6. tribulation */
  const trib = path([
    [0, [34, 30, 26], [0, 36, -26], 55], [3, [15, 31, 0], [0, 32, -26], 55], [6, [-14, 34, -6], [0, 30, -26], 52], [9, [-7, 28.8, -11], [0, 32, -27], 62], [12, [10, 33, -10], [0, 30, -26], 50], [17, [17, 40, -1], [0, 30, -26], 54]]);
  const strikeAmp = (t) => STRIKES.reduce((a, s) => a + (t >= s[0] ? Math.exp(-(t - s[0]) * 6) * (s[0] > 12 ? 1.8 : 1) : 0), 0);
  shot(17, R.scene, '築基天劫', 'Foundation Establishment Tribulation', (t, cam) => { trib(t, cam); shake(cam, t, Math.min(0.35, strikeAmp(t) * 0.22) + 0.012); },
  (t) => {
    const amp = strikeAmp(t);
    const sheet = Math.max(0, Math.sin(t * 7.3) * Math.sin(t * 2.9) - 0.55) * 1.6;
    const clear = smooth(14, 16.5, t);
    mood('storm', t, { flash: Math.min(1.2, amp + sheet) });
    const S = SUMMIT;
    player.obj.visible = true; player.obj.position.copy(S); player.obj.rotation.y = 0.25;
    player.pose(t < 1.5 ? 'stand' : t < 14 ? 'guard' : 'raise', t, 0.45);
    const up = smooth(1, 2.2, t) * (1 - smooth(13.6, 14.6, t));
    barrier.visible = up > 0; barrier.scale.set(up * (1 + amp * 0.03), Math.max(0.001, up), up * (1 + amp * 0.03));
    barrierMat.uniforms.a.value = up; barrierMat.uniforms.time.value = t;
    setRing(arrayRings[0], S.x, S.y + 0.08, S.z, 11 * up, t * 0.4, up); setRing(arrayRings[1], S.x, S.y + 0.1, S.z, 14.5 * up, -t * 0.3, up * 0.8);
    let bi = 0, ri = 0, di = 0, lastHit = null, lastBlocked = null;
    const m4 = new THREE.Matrix4(), q = new THREE.Quaternion(), e = new THREE.Euler();
    STRIKES.forEach(([st, ox, oz, blocked], i) => {
      const age = t - st;
      if (age < -0.25) return;
      const cm = crackMeshes[i];
      if (cm) { cm.visible = age >= 0 && age < 5; cm.material.opacity = Math.exp(-Math.max(0, age) * 0.6); }
      if (age > 2.6) return;
      const hitP = blocked ? V(S.x + ox, S.y + 6.2, S.z + oz) : V(S.x + ox, S.y, S.z + oz);
      const top = V(S.x + ox * 2 + (hash(i) - 0.5) * 18, S.y + 52, S.z + oz * 2 - 8);
      if (age < 0.5 && bi < boltA.length) {
        const flick = Math.floor(t * 28);
        const pts = jagged(top, hitP, i * 37 + (flick % 3) * 5, 6, 0.2);
        const a = age < 0 ? 0.18 : Math.exp(-age * 5) * (0.6 + 0.4 * hash(flick + i)) * 1.5;
        const w = st > 12 ? 2 : 1;
        boltA[bi].set(pts, shotCam, 0.34 * w, a); boltB[bi].set(pts, shotCam, 1.9 * w, a * 0.55); bi++;
        if (bi < boltA.length && age >= 0) {
          const from = pts[24], br = jagged(from, from.clone().add(V((hash(i + 5) - 0.5) * 22, -10, (hash(i + 6) - 0.5) * 14)), i * 91 + flick % 3, 4, 0.3);
          boltA[bi].set(br, shotCam, 0.15, a * 0.8); boltB[bi].set(br, shotCam, 0.8, a * 0.4); bi++;
        }
      }
      if (age < 0) return;
      lastHit = hitP;
      if (blocked && age < 1) {
        lastBlocked = [hitP, 1 - age];
        for (let k = 0; k < 3; k++) {
          const dir = k / 3 * TAU + i, to = V(S.x + Math.cos(dir) * 8, S.y + 0.2, S.z + Math.sin(dir) * 8);
          if (age < 0.3 && bi < boltA.length) { const pts = jagged(hitP, to, i * 11 + k + Math.floor(t * 30), 5, 0.3); boltA[bi].set(pts, shotCam, 0.12, 1 - age / 0.3); boltB[bi].set(pts, shotCam, 0.7, 0.5 * (1 - age / 0.3)); bi++; }
        }
      }
      fx.add(hitP.x, hitP.y, hitP.z, C(0xaac0ff), Math.exp(-age * 5), 10, 1);
      if (ri < 7 && age < 0.9) setRing(impactRings[ri++], hitP.x, hitP.y + 0.15, hitP.z, 1 + age * 18, 0, 1 - age / 0.9);
      for (let k = 0; k < 70; k++) {
        const a = hash(i * 100 + k) * TAU, sp = 2 + hash(i * 100 + k + 1) * 8, vy = 3 + hash(i * 100 + k + 2) * 9;
        const x = hitP.x + Math.cos(a) * sp * age, z = hitP.z + Math.sin(a) * sp * age, y = hitP.y + vy * age - 9 * age * age;
        fx.add(x, y, z, k % 3 ? BLUE : VIOLET, Math.max(0, 1 - age / 1.2), 0.14);
        if (!blocked && di < 400 && k < 45 && age < 1.8) { e.set(age * k, age * 3, k); q.setFromEuler(e); m4.compose(V(x, y + 0.2, z), q, V(1, 1, 1).multiplyScalar(1 - age / 1.8)); debris.setMatrixAt(di++, m4); }
      }
    });
    debris.visible = di > 0; debris.count = di; debris.instanceMatrix.needsUpdate = true;
    barrierMat.uniforms.hit.value = lastBlocked ? lastBlocked[1] : 0; if (lastBlocked) barrierMat.uniforms.hitPos.value.copy(lastBlocked[0]);
    aura(fx, S, t, up * 0.9 + clear * 0.3 + 0.1, [GOLD, CYAN], 0.9, 3.2);
    const wave = t > 14 ? t - 14 : -1;
    if (wave >= 0) {
      setRing(impactRings[7], S.x, S.y + 1, S.z, wave * 34, 0, Math.max(0, 1 - wave / 2.6));
      for (let i = 0; i < 500; i++) { const u = (t * (0.15 + hash(i) * 0.2) + hash(i + 1)) % 1, a = hash(i + 2) * TAU + t * 0.3, r = 1 + hash(i + 3) * 9; fx.add(S.x + Math.cos(a) * r, S.y + u * 18, S.z + Math.sin(a) * r, i % 2 ? GOLD : CYAN, clear * Math.sin(u * Math.PI), 0.12, i % 19 ? 0 : 3); }
      stelePillars[1].set([S.clone(), S.clone().add(V(0, 45, 0))], shotCam, 3, smooth(0, 0.3, wave) * Math.exp(-wave * 0.3) * 0.7, null, (u) => 1 - u);
    }
    for (let i = 0; i < 350; i++) { const u = (t * 0.9 + hash(i)) % 1; fx.add(S.x + (hash(i + 1) - 0.5) * 40 + u * 9, S.y + 14 - u * 18, S.z + (hash(i + 2) - 0.5) * 30, C(0x8a80d8), 0.35 * (1 - clear), 0.05); }
    for (let i = 0; i < 110; i++) { const a = hash(i) * TAU + t * (0.08 + hash(i + 1) * 0.08), r = 6 + hash(i + 2) * 30; soft.add(S.x + Math.cos(a) * r, S.y + 30 + hash(i + 3) * 10, S.z + Math.sin(a) * r, C(0x241240).lerp(C(0x8a90ff), Math.min(1, amp * 0.5)), 0.55 * (1 - clear * 0.8), 9 + hash(i + 4) * 8, 1); }
    stormLight.position.copy(lastHit || S).add(V(0, 4, 2)); stormLight.intensity = amp * 90;
    bodyLight.position.set(S.x, S.y + 2.5, S.z + 1.5); bodyLight.intensity = 12 + Math.sin(t * 23) * 4;
    return { focus: shotCam.position.distanceTo(S), dof: 0.7, flash: Math.min(0.4, amp * 0.1) + (wave >= 0 ? Math.exp(-wave * 2.5) * 0.5 : 0), flashCol: wave >= 0 ? C(0xffeec0) : C(0x8090ff), bloom: 1.1 };
  });

  /* 7. sword flight */
  const rabbitPos = V(52, 44.2, 26);
  // flight time warps into slow motion around the hit
  const warp = (t) => (t < 9.6 ? t : t < 12.4 ? 9.6 + (t - 9.6) * 0.18 : 10.104 + (t - 12.4));
  const FL = [[0, -14, 36, 6], [2.6, -13, 37, 8], [4, 6, 41, 30], [5.5, 38, 46, 46], [6.6, 66, 50, 30], [7.4, 68, 49, 8], [8.4, 52, 45, -2], [9.3, 45, 45.5, 14], [9.9, 48, 45.5, 30], [11, 40, 48, 40], [13, 18, 55, 38], [16, -20, 62, 20]];
  const flightFn = path(FL.map(([t, x, y, z]) => [t, [x, y, z], [x, y, z + 1]]));
  const tmpCam = new THREE.PerspectiveCamera();
  const flight = (ft) => { flightFn(Math.max(0, ft), tmpCam); return tmpCam.position.clone(); };
  const heading = (ft) => { const f = Math.max(ft, 0.1); const d = flight(f + 0.08).sub(flight(f - 0.08)).normalize(); const k = smooth(2.2, 3, ft); return V(0.2, 0, 1).normalize().lerp(d, k).normalize(); };
  const place = (obj, ft) => {
    const p = flight(ft), d = heading(ft), d2 = heading(ft + 0.25);
    obj.position.copy(p); obj.lookAt(p.clone().add(d));
    const bank = clamp((d.x * d2.z - d.z * d2.x) * 3.2, -0.9, 0.9) * smooth(2.8, 3.6, ft);
    obj.rotateZ(bank); return { p, d, bank };
  };
  shot(15, R.scene, '御劍飛行', 'Sword Cultivation', (t, cam) => {
    const ft = warp(t), p = flight(ft), d = heading(ft - 0.25), side = V(d.z, 0, -d.x).normalize();
    const orbit = smooth(2.4, 3.8, t);
    const chase = p.clone().addScaledVector(d, -6).addScaledVector(side, 2.6).add(V(0, 2.4, 0));
    const intro = p.clone().add(V(4.5 - t * 0.6, 1.4 + t * 0.15, 6.5 - t * 0.4));
    cam.position.lerpVectors(intro, chase, orbit);
    const look = p.clone().add(V(0, 0.9, 0)).addScaledVector(d, orbit * 3);
    const hitCam = smooth(8.9, 9.7, t) - smooth(12.2, 13, t);
    cam.position.lerp(V(61, 48.5, 14), hitCam); look.lerp(V(49.5, 45.5, 24.5), hitCam);
    cam.up.set(0, 1, 0); cam.fov = lerp(52, 66, orbit) - hitCam * 18; cam.lookAt(look);
    shake(cam, t, orbit * 0.02 + (t > 9.7 ? 0.3 * Math.exp(-(t - 9.7) * 3) : 0));
  },
  (t) => {
    const m = mood('day', t), ft = warp(t);
    const mount = smooth(1.6, 2.5, t);
    sword.visible = true; player.obj.visible = true;
    const { p, d, bank } = place(sword, ft);
    const hover = V(1.2, 1.1 + Math.sin(t * 3) * 0.12, 0);
    sword.position.lerp(p.clone().add(hover), 1 - mount);
    sword.rotateZ((1 - mount) * Math.PI / 2);
    sword.scale.setScalar(1 + mount * 0.25);
    const yaw = Math.atan2(d.x, d.z);
    player.obj.position.copy(p).add(V(0, 0.06 * mount + Math.sin(mount * Math.PI) * 1.2, 0));
    player.obj.rotation.set(0, yaw, -bank * mount, 'YXZ');
    player.pose(t < 1.6 ? 'reach' : 'fly', t, 0.2 + mount * 0.9);
    if (mount < 1) for (let i = 0; i < 80; i++) { const u = (t * 1.2 + hash(i)) % 1, a = hash(i + 1) * TAU + t * 3; const s = sword.position; fx.add(s.x + Math.cos(a) * (1 - u) * 1.4, s.y + (hash(i + 2) - 0.5) * 2 * (1 - u), s.z + Math.sin(a) * (1 - u) * 1.4, CYAN, u * smooth(0, 0.8, t), 0.09); }
    const speed = smooth(3, 4, t);
    if (speed > 0) {
      const pts = []; for (let i = 0; i < 48; i++) pts.push(flight(ft - 0.05 - i * 0.022).add(V(0, -0.05, 0)));
      trail.set(pts, shotCam, 1.35, speed * 0.7, (u) => 1 - u * 0.8, (u) => Math.pow(1 - u, 1.4));
      trailCore.set(pts, shotCam, 0.3, speed, (u) => 1 - u, (u) => 1 - u);
      ghosts.forEach((g, i) => { g.visible = true; place(g, ft - (i + 1) * 0.1); const side = V(d.z, 0, -d.x).normalize(); g.position.addScaledVector(side, (i % 2 ? 1 : -1) * (i + 1) * 0.28 * (0.5 + Math.abs(bank))); g.scale.setScalar(1.25); });
      for (let i = 0; i < 260; i++) { const u = (t * 1.4 + hash(i)) % 1; const q = flight(ft - u * 1.1); fx.add(q.x + (hash(i + 1) - 0.5) * u * 3, q.y + (hash(i + 2) - 0.5) * u * 2, q.z + (hash(i + 3) - 0.5) * u * 3, i % 3 ? CYAN : VIOLET, (1 - u) * 0.8, 0.1); }
      for (let i = 0; i < 180; i++) { // speed streaks of air
        const u = (hash(i) + ft * 1.6) % 1; const q = p.clone().addScaledVector(d, 14 - u * 28).add(V((hash(i + 1) - 0.5) * 16, (hash(i + 2) - 0.5) * 10, (hash(i + 3) - 0.5) * 16));
        fx.add(q.x, q.y, q.z, WHITE, 0.25 * Math.sin(u * Math.PI), 0.06);
      }
    }
    for (let i = 0; i < 260; i++) { const g = Math.floor(i / 13); soft.add((hash(g) - 0.4) * 140 + (hash(i) - 0.5) * 16, 22 + hash(g + 3) * 18 + (hash(i + 1) - 0.5) * 3, (hash(g + 7) - 0.3) * 110 + (hash(i + 2) - 0.5) * 12, C(0xb8d0f0), 0.09, 7 + hash(i + 3) * 7, 1); }
    // the beast
    const hit = t - 9.7;
    rabbitIsle.visible = true; rabbitIsle.position.copy(rabbitPos);
    const toP = p.clone().sub(rabbitPos);
    rabbit.visible = hit < 0.45; rabbit.position.copy(rabbitPos).add(V(0, t > 8 && hit < 0 ? Math.abs(Math.sin(t * 4)) * 0.35 : 0, 0)); rabbit.rotation.y = Math.atan2(toP.x, toP.z);
    if (hit < 0) { for (let i = 0; i < 90; i++) { const u = (t * 0.8 + hash(i)) % 1, a = hash(i + 1) * TAU; fx.add(rabbitPos.x + Math.cos(a) * 1.3, rabbitPos.y + u * 3, rabbitPos.z + Math.sin(a) * 1.3, i % 2 ? RED : VIOLET, Math.sin(u * Math.PI) * 0.7, 0.14); } fx.add(rabbitPos.x, rabbitPos.y + 1.6, rabbitPos.z, RED, 0.25, 3.5, 1); }
    const fly = clamp((t - 9.0) / 0.7);
    if (t > 9 && t < 10.6) {
      const from = V(45, 45.5, 17), to = rabbitPos.clone().add(V(0, 1.2, 0)), dir = to.clone().sub(from).normalize();
      crescent.visible = true; crescent.position.lerpVectors(from, to, fly).addScaledVector(dir, Math.max(0, hit) * 4);
      crescent.lookAt(shotCam.position); crescent.rotateZ(-0.75); crescent.scale.setScalar(1.5 + fly * 2.2 + Math.max(0, hit) * 3);
      crescentMat.uniforms.a.value = 1 - smooth(9.9, 10.6, t);
    }
    if (hit > 0) {
      const slow = hit < 2.7 ? hit * 0.3 : 0.81 + (hit - 2.7);
      const c = rabbitPos.clone().add(V(0, 1.3, 0));
      shock.forEach((r, i) => { const u = slow * (1.3 - i * 0.25); setRing(r, c.x, c.y, c.z, 1 + u * 16, i, Math.max(0, 1 - u * 0.8)); r.rotation.set(i === 0 ? -Math.PI / 2 : i * 0.5, i === 2 ? 1.2 : 0.1 * i, i); });
      for (let i = 0; i < 600; i++) { const a = hash(i) * TAU, b = Math.acos(2 * hash(i + 1) - 1), r = (1 - Math.exp(-slow * 3)) * (1.5 + hash(i + 2) * 6); fx.add(c.x + Math.sin(b) * Math.cos(a) * r, c.y + Math.cos(b) * r - slow * slow * 0.6, c.z + Math.sin(b) * Math.sin(a) * r, i % 4 === 0 ? WHITE : i % 3 ? CYAN : VIOLET, Math.max(0, 1 - slow / 2), i % 29 ? 0.13 : 0.9, i % 29 ? 0 : 3); }
      fx.add(c.x, c.y, c.z, C(0xbff4ff), Math.exp(-hit * 2) * 0.55, 6, 1);
    } else shock.forEach((r) => r.rotation.set(-Math.PI / 2, 0, 0));
    bodyLight.position.copy(sword.position).add(V(0, 0.8, 0)); bodyLight.intensity = 3.5;
    const fl = hit > 0 ? Math.exp(-hit * 4) * 0.28 : 0;
    return { rays: m.rays, rayCol: C(0xfff0d0), focus: shotCam.position.distanceTo(hit > 0 && t < 12.3 ? rabbitPos : p), dof: hit > 0 && t < 12.3 ? 1.6 : 0.8, sunDir: m.dir, flash: fl, flashCol: C(0xcff4ff), mblur: 1.0, bloom: 1 + fl };
  });

  /* 8. ascension */
  shot(19, R.scene, '長生之路', 'The Immortal Path', path([
    [0, [4.5, 28.4, -20], [0, 29, -27], 44], [4, [1.5, 29, -16.5], [0, 29.6, -28], 48], [8, [-3, 33, -4], [0, 29, -36], 55], [13, [6, 48, 45], [0, 24, -50], 58], [19, [14, 84, 150], [0, 16, -60], 58]]),
  (t) => {
    const m = mood('sunset', t);
    const S = SUMMIT;
    player.obj.visible = true; player.obj.position.copy(S); player.obj.rotation.y = 0.15; player.pose(t > 1.6 ? 'raise' : 'stand', t, 0.5);
    const lift = smooth(1.6, 3, t);
    sword.visible = true; sword.scale.setScalar(1.25);
    sword.position.set(S.x + lerp(1.1, 0.45, lift), S.y + lerp(1.2, 3.25, lift), S.z + lerp(0.2, 0.05, lift));
    sword.rotation.set(lerp(0, -Math.PI / 2, lift), 0, 0);
    const beam = smooth(4, 5.5, t);
    stelePillars[1].set([sword.position.clone().add(V(0, 1.6, 0)), sword.position.clone().add(V(0, 40, 0))], shotCam, 0.9, beam * 0.8, (u) => 1 + u * 2, (u) => 1 - u);
    fx.add(sword.position.x, sword.position.y + 1.6, sword.position.z, GOLD, lift * 0.55, 2.2, 3);
    aura(fx, S, t, 0.55, [GOLD, CYAN, PINK], 0.9, 3);
    const sizes = [7, 12, 16];
    for (let i = 0; i < 3; i++) setRing(finRings[i], S.x, S.y + 0.1 + i * 0.05, S.z, sizes[i] * smooth(2 + i * 0.5, 4 + i * 0.5, t), t * (i % 2 ? -0.3 : 0.25), smooth(2 + i * 0.5, 4 + i * 0.5, t) * 0.8);
    for (let i = 3; i < 6; i++) { const u = (t * 0.16 + (i - 3) / 3) % 1; setRing(finRings[i], S.x, S.y + 1.6, S.z, 2 + u * 90, 0, (1 - u) * 0.6 * smooth(4, 6, t)); }
    talismans.forEach((ms, i) => {
      const a = i / talismans.length * TAU + t * 0.45, a2 = smooth(1.5 + i * 0.08, 2.8 + i * 0.08, t);
      ms.visible = a2 > 0; ms.scale.setScalar(Math.max(0.001, a2));
      ms.position.set(S.x + Math.cos(a) * 3.3, S.y + 2 + Math.sin(a * 2 + t) * 0.8, S.z + Math.sin(a) * 3.3);
      ms.rotation.set(Math.sin(t * 2 + i) * 0.15, -a + Math.PI / 2, 0);
    });
    for (let i = 0; i < 1100; i++) {
      const u = (t * (0.05 + hash(i) * 0.1) + hash(i + 1)) % 1, a = hash(i + 2) * TAU + t * 0.2 + u, r = 1.5 + Math.pow(hash(i + 3), 2) * 34;
      const petal = i % 5 === 0;
      fx.add(S.x + Math.cos(a) * r, S.y - 3 + u * 22, S.z + Math.sin(a) * r, petal ? PINK : i % 2 ? GOLD : CYAN, Math.sin(u * Math.PI) * 0.85 * smooth(0, 3, t), petal ? 0.24 : 0.11, petal ? 2 : i % 13 ? 0 : 3);
    }
    R.risers.forEach((g, i) => {
      const u = smooth(5 + i * 0.6, 10 + i * 0.6, t); g.visible = t > 5 + i * 0.6; g.position.y = lerp(RISERS[i].y - 75, RISERS[i].y, u) + Math.sin(t * 0.8 + i) * 0.4;
      if (g.visible && u < 1) for (let k = 0; k < 70; k++) { const a = hash(i * 80 + k) * TAU, r = hash(i * 80 + k + 1) * 14; soft.add(RISERS[i].x + Math.cos(a) * r, -30 + hash(k + i) * 9 + u * 6, RISERS[i].z + Math.sin(a) * r, C(0xffc8b0), 0.5 * (1 - u), 7, 1); }
    });
    gates.forEach((g, i) => {
      const u = smooth(8 + i * 1.1, 10.5 + i * 1.1, t); g.g.visible = u > 0; g.g.scale.set(g.s, g.s * Math.max(0.001, u), 1); g.door.material.opacity = smooth(10 + i, 12 + i, t) * (0.5 + 0.1 * Math.sin(t * 4 + i));
      if (u > 0) fx.add(g.g.position.x, g.g.position.y + 7, g.g.position.z + 1, GOLD, smooth(10 + i, 12 + i, t) * 0.3, 30, 1);
    });
    ley.forEach(([a, b, id], i) => {
      const grow = smooth(9 + (i % 9) * 0.3, 12 + (i % 9) * 0.3, t);
      if (grow <= 0) return;
      const pts = [], hgt = a.distanceTo(b) * 0.16;
      for (let k = 0; k < 40; k++) { const u = k / 39 * grow; const q = a.clone().lerp(b, u); q.y += Math.sin(u * Math.PI) * hgt; pts.push(q); }
      leyR[i].set(pts, shotCam, 0.8, 0.75, null, (u) => 0.55 + 0.45 * Math.pow(0.5 + 0.5 * Math.sin(u * 22 - t * 6 + id), 3));
      const u = ((t * 0.35 + hash(id)) % 1) * grow, q = a.clone().lerp(b, u); q.y += Math.sin(u * Math.PI) * hgt; fx.add(q.x, q.y, q.z, WHITE, 0.9, 2.4, 1);
      fx.add(b.x, b.y, b.z, GOLD, grow > 0.98 ? 0.6 : 0, 5, 3);
    });
    mistLayer(t, V(0, 0, 0), 60, 100, C(0xd89098), 0.1, 0.5);
    for (let i = 0; i < 260; i++) { const g = Math.floor(i / 13), cx = (hash(g) - 0.5) * 320 + t * 1.2, cz = -40 - hash(g + 5) * 200 + (g % 3) * 70; soft.add(cx + (hash(i) - 0.5) * 30, -16 + hash(g + 9) * 14 + (hash(i + 1) - 0.5) * 4, cz + (hash(i + 2) - 0.5) * 20, C(0xe0988c), 0.11, 16 + hash(i + 3) * 12, 1); }
    bodyLight.position.set(S.x, S.y + 3, S.z + 2); bodyLight.color.set(0xffd080); bodyLight.intensity = 14;
    return { rays: m.rays, rayCol: C(0xffb870), focus: lerp(shotCam.position.distanceTo(S), 160, smooth(10, 15, t)), dof: lerp(1, 0.25, smooth(6, 12, t)), sunDir: m.dir, fadeOut: 2.2, endTitle: smooth(14.5, 16, t) };
  });

  let start = 0;
  for (const s of shots) { s.start = start; start += s.dur; }
  return {
    shots, duration: start,
    frame(s, t, cam) {
      shotCam = cam;
      reset();
      fx.begin(); soft.begin(); caveFx.begin(); caveSoft.begin();
      s.cam(t, cam); cam.updateProjectionMatrix(); cam.updateMatrixWorld();
      R.falls.update(s.start + t, fx, soft);
      const info = s.update(t);
      fx.end(); soft.end(); caveFx.end(); caveSoft.end();
      return info;
    },
    pointScale(v) { for (const p of [fx, soft, caveFx, caveSoft]) p.mat.uniforms.scale.value = v; },
  };
}
