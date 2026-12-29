import * as THREE from 'three';
THREE.ColorManagement.enabled = false;

export const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x));
export const lerp = (a, b, t) => a + (b - a) * t;
export const smooth = (a, b, x) => { const t = clamp((x - a) / (b - a)); return t * t * (3 - 2 * t); };
export const hash = (n) => { const s = Math.sin(n * 127.1 + 311.7) * 43758.5453; return s - Math.floor(s); };
export const hash3 = (x, y, z) => hash(x * 1.13 + y * 57.77 + z * 913.3);
export function noise2(x, z) {
  const xi = Math.floor(x), zi = Math.floor(z), xf = x - xi, zf = z - zi;
  const u = xf * xf * (3 - 2 * xf), v = zf * zf * (3 - 2 * zf);
  const h = (a, b) => hash(a * 37.1 + b * 91.7);
  return lerp(lerp(h(xi, zi), h(xi + 1, zi), u), lerp(h(xi, zi + 1), h(xi + 1, zi + 1), u), v);
}
export const V = (x = 0, y = 0, z = 0) => new THREE.Vector3(x, y, z);

export function canvasTex(w, h, draw, pixel = true) {
  const c = document.createElement('canvas'); c.width = w; c.height = h;
  draw(c.getContext('2d'), w, h);
  const t = new THREE.CanvasTexture(c);
  if (pixel) { t.magFilter = THREE.NearestFilter; t.minFilter = THREE.NearestMipmapLinearFilter; }
  return t;
}

/* ---------- block atlas (all textures generated here) ---------- */
const TILES = {};
const TDEF = [
  ['grass', '#4f9a62', 18], ['grassSide', '#6b5142', 14], ['dirt', '#6b5142', 14], ['stone', '#7d8590', 16],
  ['dark', '#454b59', 14], ['brick', '#8b93a0', 10], ['wood', '#8a3b32', 12], ['plank', '#a9743f', 14],
  ['roof', '#2f7d72', 14], ['gold', '#e8c15a', 20], ['wall', '#d8d2c0', 7], ['bamboo', '#6fbf6a', 14],
  ['leaf', '#3f9b6e', 34], ['pink', '#e99ac0', 30], ['soil', '#2f4a52', 14], ['water', '#5fd8e8', 22],
  ['crystal', '#8ff6ff', 40], ['lantern', '#ffc46b', 30], ['furnace', '#3d3a44', 14], ['bronze', '#8c6b3d', 22],
  ['snow', '#dfeaf2', 8], ['cave', '#05060c', 3], ['stele', '#59636f', 12], ['jade', '#7fd6b0', 16],
];
function makeAtlas() {
  return canvasTex(128, 128, (g) => {
    TDEF.forEach(([name, col, amp], i) => {
      const ox = (i % 8) * 16, oy = Math.floor(i / 8) * 16;
      TILES[name] = i;
      const base = new THREE.Color(col), turf = new THREE.Color('#4f9a62');
      for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
        let n = (hash(i * 999 + x * 17 + y * 131) - 0.5) * amp * 2;
        let c = base;
        if (name === 'grassSide' && y < 3 + hash(x * 7) * 3) c = turf;
        if (['brick', 'furnace', 'bronze'].includes(name) && (y % 8 === 0 || (x + (y < 8 ? 0 : 8)) % 16 === 0)) n -= 28;
        if (name === 'plank' && y % 4 === 0) n -= 30;
        if (name === 'roof' && (y % 4 === 0 || (x + Math.floor(y / 4) * 2) % 4 === 0)) n -= 26;
        if (name === 'bamboo' && y % 8 === 0) n -= 40;
        if (name === 'wood' && x % 5 === 0) n -= 18;
        if (name === 'soil' && x % 4 === 0) n -= 16;
        if (name === 'stone' && hash(i + Math.floor(x / 3) * 5 + Math.floor(y / 2) * 29) > 0.8) n -= 18;
        if (name === 'stele' && (x === 0 || y === 0 || x === 15 || y === 15)) n -= 25;
        const f = (v) => clamp(v * 255 + n, 0, 255) | 0;
        g.fillStyle = `rgb(${f(c.r)},${f(c.g)},${f(c.b)})`;
        g.fillRect(ox + x, oy + y, 1, 1);
      }
    });
  });
}
export const atlas = makeAtlas();

/* ---------- voxel mesher with face culling + vertex AO ---------- */
const EMISSIVE = new Set(['water', 'crystal', 'lantern', 'cave']);
const FACES = [
  { n: [1, 0, 0], c: [[1, 0, 1], [1, 0, 0], [1, 1, 0], [1, 1, 1]], s: 0.82 },
  { n: [-1, 0, 0], c: [[0, 0, 0], [0, 0, 1], [0, 1, 1], [0, 1, 0]], s: 0.82 },
  { n: [0, 1, 0], c: [[0, 1, 1], [1, 1, 1], [1, 1, 0], [0, 1, 0]], s: 1.0 },
  { n: [0, -1, 0], c: [[0, 0, 0], [1, 0, 0], [1, 0, 1], [0, 0, 1]], s: 0.6 },
  { n: [0, 0, 1], c: [[0, 0, 1], [1, 0, 1], [1, 1, 1], [0, 1, 1]], s: 0.92 },
  { n: [0, 0, -1], c: [[1, 0, 0], [0, 0, 0], [0, 1, 0], [1, 1, 0]], s: 0.92 },
];
const K = (x, y, z) => (x + 512) * 1048576 + (y + 512) * 1024 + (z + 512);
export class Voxels {
  constructor() { this.m = new Map(); }
  set(x, y, z, t) { x = Math.round(x); y = Math.round(y); z = Math.round(z); if (t) this.m.set(K(x, y, z), [x, y, z, t]); else this.m.delete(K(x, y, z)); }
  get(x, y, z) { const e = this.m.get(K(x, y, z)); return e && e[3]; }
  box(x0, y0, z0, x1, y1, z1, t) { for (let x = x0; x <= x1; x++) for (let y = y0; y <= y1; y++) for (let z = z0; z <= z1; z++) this.set(x, y, z, t); }
  build() {
    const out = [0, 1].map(() => ({ p: [], n: [], uv: [], c: [], i: [] }));
    for (const [x, y, z, t] of this.m.values()) {
      const em = EMISSIVE.has(t) ? 1 : 0;
      const thin = t === 'bamboo' ? 0.3 : 0;
      for (let f = 0; f < 6; f++) {
        const F = FACES[f], [nx, ny, nz] = F.n;
        const nb = this.get(x + nx, y + ny, z + nz);
        if (nb && (thin === 0 ? nb !== 'bamboo' : ny !== 0)) continue;
        let tile = t;
        if (t === 'grass') tile = f === 2 ? 'grass' : f === 3 ? 'dirt' : 'grassSide';
        const ti = TILES[tile], tu = (ti % 8) / 8, tv = 1 - (Math.floor(ti / 8) + 1) / 8;
        const o = out[em], base = o.p.length / 3;
        for (let k = 0; k < 4; k++) {
          const c = F.c[k];
          const px = thin ? (c[0] ? 1 - thin : thin) : c[0], pz = thin ? (c[2] ? 1 - thin : thin) : c[2];
          o.p.push(x + px, y + c[1], z + pz);
          o.n.push(nx, ny, nz);
          const u = [0.01, 0.99, 0.99, 0.01][k], v = [0.01, 0.01, 0.99, 0.99][k];
          o.uv.push(tu + u / 8, tv + v / 8);
          let ao = 1;
          if (!em && !thin) {
            const d = [0, 1, 2].map((a) => (F.n[a] ? 0 : c[a] ? 1 : -1));
            const axes = [0, 1, 2].filter((a) => !F.n[a]);
            const probe = (a, b) => { const q = [x + nx, y + ny, z + nz]; if (a) q[axes[0]] += d[axes[0]]; if (b) q[axes[1]] += d[axes[1]]; return this.get(...q) ? 1 : 0; };
            const s1 = probe(1, 0), s2 = probe(0, 1), cr = probe(1, 1);
            ao = 1 - 0.17 * (s1 && s2 ? 3 : s1 + s2 + cr);
          }
          const s = em ? (t === 'water' ? 0.62 : t === 'crystal' ? 0.82 : 1.0) : F.s * ao * (0.93 + hash3(x, y, z) * 0.1);
          o.c.push(s, s, s);
        }
        o.i.push(base, base + 1, base + 2, base, base + 2, base + 3);
      }
    }
    const group = new THREE.Group();
    out.forEach((o, em) => {
      if (!o.i.length) return;
      const g = new THREE.BufferGeometry();
      g.setAttribute('position', new THREE.Float32BufferAttribute(o.p, 3));
      g.setAttribute('normal', new THREE.Float32BufferAttribute(o.n, 3));
      g.setAttribute('uv', new THREE.Float32BufferAttribute(o.uv, 2));
      g.setAttribute('color', new THREE.Float32BufferAttribute(o.c, 3));
      g.setIndex(o.i);
      const M = em ? THREE.MeshBasicMaterial : THREE.MeshLambertMaterial;
      group.add(new THREE.Mesh(g, new M({ map: atlas, vertexColors: true })));
    });
    return group;
  }
}

/* ---------- stateless particle layer: refill every frame ---------- */
export class Particles {
  constructor(max, additive = true) {
    this.max = max; this.n = 0;
    const g = new THREE.BufferGeometry();
    this.p = new Float32Array(max * 3); this.c = new Float32Array(max * 4); this.s = new Float32Array(max * 2);
    g.setAttribute('position', new THREE.BufferAttribute(this.p, 3));
    g.setAttribute('col', new THREE.BufferAttribute(this.c, 4));
    g.setAttribute('sz', new THREE.BufferAttribute(this.s, 2));
    this.mat = new THREE.ShaderMaterial({
      uniforms: { scale: { value: 800 } }, transparent: true, depthWrite: false,
      blending: additive ? THREE.AdditiveBlending : THREE.NormalBlending,
      vertexShader: `attribute vec4 col; attribute vec2 sz; uniform float scale; varying vec4 vc; varying float sh;
        void main(){ vec4 mv=modelViewMatrix*vec4(position,1.); gl_Position=projectionMatrix*mv; sh=sz.y; vc=col;
          float px=sz.x*scale/max(.1,-mv.z); gl_PointSize=min(px,900.); vc.a*=smoothstep(.3,2.5,-mv.z); }`,
      fragmentShader: `varying vec4 vc; varying float sh;
        void main(){ vec2 q=gl_PointCoord*2.-1.; float a=0.;
          if(sh<.5){ float m=max(abs(q.x),abs(q.y)); a = m<.45?1.:.28*(1.-smoothstep(.45,1.,length(q))); }
          else if(sh<1.5){ float d=length(q); a=pow(max(0.,1.-d),1.7); }
          else if(sh<2.5){ vec2 p=floor((q+1.)*4.)/4.-.875; float d=length(vec2(p.x+p.y, (p.x-p.y)*2.)); a=d<1.?1.:0.; }
          else { a = max(0.,1.-abs(q.x)*9.)*(1.-abs(q.y)) + max(0.,1.-abs(q.y)*9.)*(1.-abs(q.x)) + pow(max(0.,1.-length(q)*2.),2.); }
          if(a*vc.a<.004) discard; gl_FragColor=vec4(vc.rgb, vc.a*a); }`,
    });
    this.obj = new THREE.Points(g, this.mat);
    this.obj.frustumCulled = false; this.obj.renderOrder = 5;
  }
  begin() { this.n = 0; }
  add(x, y, z, col, a, size, shape = 0) {
    if (this.n >= this.max || a <= 0.003) return;
    const i = this.n++;
    this.p[i * 3] = x; this.p[i * 3 + 1] = y; this.p[i * 3 + 2] = z;
    this.c[i * 4] = col.r; this.c[i * 4 + 1] = col.g; this.c[i * 4 + 2] = col.b; this.c[i * 4 + 3] = a;
    this.s[i * 2] = size; this.s[i * 2 + 1] = shape;
  }
  end() {
    const g = this.obj.geometry;
    g.setDrawRange(0, this.n);
    for (const k of ['position', 'col', 'sz']) g.attributes[k].needsUpdate = true;
  }
}

/* ---------- camera-facing ribbon (lightning, trails, ley lines) ---------- */
export class Ribbon {
  constructor(max, color) {
    this.max = max;
    const g = new THREE.BufferGeometry();
    this.p = new Float32Array(max * 6); this.c = new Float32Array(max * 6);
    g.setAttribute('position', new THREE.BufferAttribute(this.p, 3));
    g.setAttribute('color', new THREE.BufferAttribute(this.c, 3));
    const idx = [];
    for (let i = 0; i < max - 1; i++) { const a = i * 2; idx.push(a, a + 1, a + 2, a + 1, a + 3, a + 2); }
    g.setIndex(idx);
    this.col = new THREE.Color(color);
    this.obj = new THREE.Mesh(g, new THREE.MeshBasicMaterial({ vertexColors: true, transparent: true, blending: THREE.AdditiveBlending, depthWrite: false, side: THREE.DoubleSide, fog: false }));
    this.obj.frustumCulled = false; this.obj.renderOrder = 6;
  }
  set(pts, cam, width, alpha = 1, widthFn, alphaFn) {
    const n = Math.min(pts.length, this.max);
    const dir = V(), side = V(), view = V();
    for (let i = 0; i < n; i++) {
      const u = n > 1 ? i / (n - 1) : 0, p = pts[i];
      dir.subVectors(pts[Math.min(n - 1, i + 1)], pts[Math.max(0, i - 1)]);
      view.subVectors(cam.position, p);
      side.crossVectors(dir, view).normalize().multiplyScalar(width * (widthFn ? widthFn(u) : 1) * 0.5);
      this.p.set([p.x + side.x, p.y + side.y, p.z + side.z, p.x - side.x, p.y - side.y, p.z - side.z], i * 6);
      const a = alpha * (alphaFn ? alphaFn(u) : 1);
      for (let k = 0; k < 2; k++) this.c.set([this.col.r * a, this.col.g * a, this.col.b * a], i * 6 + k * 3);
    }
    const g = this.obj.geometry;
    g.setDrawRange(0, Math.max(0, n - 1) * 6);
    g.attributes.position.needsUpdate = true; g.attributes.color.needsUpdate = true;
    this.obj.visible = alpha > 0.003 && n > 1;
  }
}

/* jagged path between two points */
export function jagged(a, b, seed, depth = 6, spread = 0.18) {
  let pts = [a.clone(), b.clone()];
  let amp = a.distanceTo(b) * spread;
  for (let d = 0; d < depth; d++) {
    const next = [pts[0]];
    for (let i = 1; i < pts.length; i++) {
      const m = pts[i - 1].clone().lerp(pts[i], 0.5), s = seed + d * 101 + i * 7;
      m.x += (hash(s) - 0.5) * amp; m.y += (hash(s + 1) - 0.5) * amp * 0.4; m.z += (hash(s + 2) - 0.5) * amp;
      next.push(m, pts[i]);
    }
    pts = next; amp *= 0.55;
  }
  return pts;
}

/* ---------- talisman rings ---------- */
export function runeTex(kind, seed = 1) {
  return canvasTex(512, 512, (g) => {
    g.translate(256, 256); g.strokeStyle = '#fff'; g.fillStyle = '#fff'; g.lineWidth = 5;
    const circ = (r, w = 5) => { g.lineWidth = w; g.beginPath(); g.arc(0, 0, r, 0, 7); g.stroke(); };
    const sq = (r, rot, w = 4) => { g.save(); g.rotate(rot); g.lineWidth = w; g.strokeRect(-r, -r, r * 2, r * 2); g.restore(); };
    const chars = '道法自然金木水火土雷風山澤天地玄黃靈氣歸元長生';
    const ringText = (r, n, size) => {
      g.font = `bold ${size}px "KaiTi","SimSun",serif`; g.textAlign = 'center'; g.textBaseline = 'middle';
      for (let i = 0; i < n; i++) { g.save(); g.rotate((i / n) * Math.PI * 2); g.fillText(chars[(i * 3 + seed) % chars.length], 0, -r); g.restore(); }
    };
    if (kind === 'circle') { circ(248, 7); circ(206); ringText(227, 24, 30); circ(150, 3); for (let i = 0; i < 48; i++) { g.rotate(Math.PI / 24); g.fillRect(-4, -200, 8, i % 3 ? 14 : 36); } }
    else if (kind === 'square') { sq(172, 0, 7); sq(172, Math.PI / 4, 7); sq(120, Math.PI / 8); circ(246, 4); ringText(146, 8, 36); }
    else if (kind === 'bagua') {
      circ(240, 6); circ(120, 4);
      for (let i = 0; i < 8; i++) { g.save(); g.rotate((i / 8) * Math.PI * 2); for (let k = 0; k < 3; k++) { if ((i >> k) & 1) g.fillRect(-46, -224 + k * 26, 92, 14); else { g.fillRect(-46, -224 + k * 26, 38, 14); g.fillRect(8, -224 + k * 26, 38, 14); } } g.restore(); }
      ringText(92, 8, 36);
    } else { circ(250, 10); circ(232, 3); }
  }, false);
}
export function ring(tex, color, size, opacity = 1) {
  const m = new THREE.Mesh(new THREE.PlaneGeometry(1, 1), new THREE.MeshBasicMaterial({ map: tex, color, transparent: true, opacity, blending: THREE.AdditiveBlending, depthWrite: false, side: THREE.DoubleSide, fog: false }));
  m.rotation.x = -Math.PI / 2; m.scale.setScalar(size); m.renderOrder = 4;
  return m;
}
export function setRing(m, x, y, z, size, spin, alpha) {
  m.position.set(x, y, z); m.scale.setScalar(Math.max(0.001, size)); m.rotation.z = spin;
  m.material.opacity = alpha; m.visible = alpha > 0.003;
}

/* ---------- sky dome ---------- */
export function makeSky() {
  const mat = new THREE.ShaderMaterial({
    side: THREE.BackSide, depthWrite: false,
    uniforms: { top: { value: new THREE.Color() }, mid: { value: new THREE.Color() }, bot: { value: new THREE.Color() }, sunCol: { value: new THREE.Color() }, sunDir: { value: V(0, 1, 0) }, stars: { value: 0 }, flash: { value: 0 }, storm: { value: 0 }, time: { value: 0 } },
    vertexShader: `varying vec3 d; void main(){ d=position; vec4 p=projectionMatrix*viewMatrix*vec4(position+cameraPosition,1.); gl_Position=p.xyww; }`,
    fragmentShader: `uniform vec3 top,mid,bot,sunCol,sunDir; uniform float stars,flash,storm,time; varying vec3 d;
      float h(vec2 p){return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5453);}
      float n(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(h(i),h(i+vec2(1,0)),f.x),mix(h(i+vec2(0,1)),h(i+vec2(1,1)),f.x),f.y);}
      void main(){ vec3 v=normalize(d);
        vec3 c=v.y>0.?mix(mid,top,pow(v.y,.55)):mix(mid,bot,pow(-v.y,.6));
        float s=max(0.,dot(v,normalize(sunDir)));
        c+=sunCol*(pow(s,12.)*.35+pow(s,120.)*.5);
        vec3 r=normalize(sunDir); vec3 a=normalize(cross(r,vec3(0,1,0))); vec3 b=cross(a,r);
        if(s>.9 && max(abs(dot(v,a)),abs(dot(v,b)))<.035) c=sunCol*1.6;
        vec3 q=floor(v*180.); float st=step(.9965,h(q.xy+q.z*7.3));
        c+=st*stars*smoothstep(0.,.25,v.y)*(.6+.4*sin(time*3.+h(q.xz)*40.));
        if(storm>0.){ vec2 p=v.xz/(abs(v.y)+.18); float a2=atan(p.y,p.x)+time*.07+length(p)*.5; vec2 w=vec2(cos(a2),sin(a2))*length(p);
          w=floor(w*14.)/14.; float f=n(w*1.6)*.55+n(w*4.+time*.2)*.3+n(w*9.)*.15;
          vec3 cl=mix(vec3(.03,.015,.075),vec3(.2,.08,.33),smoothstep(.35,.75,f));
          cl+=vec3(.35,.45,1.)*flash*pow(f,2.5)*1.8;
          c=mix(c,cl,storm*smoothstep(-.02,.25,v.y)); }
        gl_FragColor=vec4(c,1.); }`,
  });
  const m = new THREE.Mesh(new THREE.BoxGeometry(2, 2, 2), mat);
  m.frustumCulled = false; m.renderOrder = -10;
  return m;
}

/* ---------- post pipeline: bloom, god rays, DoF, motion blur, titles ---------- */
const VS = `varying vec2 uv0; void main(){ uv0=uv; gl_Position=vec4(position.xy,0.,1.); }`;
export class Post {
  constructor(renderer, overlay) {
    this.r = renderer;
    this.cam = new THREE.OrthographicCamera(-1, 1, 1, -1, 0, 1);
    this.quad = new THREE.Mesh(new THREE.PlaneGeometry(2, 2));
    this.qs = new THREE.Scene(); this.qs.add(this.quad);
    const mk = (fs, u) => new THREE.ShaderMaterial({ vertexShader: VS, fragmentShader: 'varying vec2 uv0;' + fs, uniforms: u, depthTest: false, depthWrite: false });
    this.bright = mk(`uniform sampler2D t; void main(){ vec3 c=texture2D(t,uv0).rgb; float l=max(c.r,max(c.g,c.b)); gl_FragColor=vec4(c*smoothstep(.82,1.5,l),1.); }`, { t: { value: null } });
    this.down = mk(`uniform sampler2D t; uniform vec2 px; void main(){ vec3 c=texture2D(t,uv0).rgb*4.;
      c+=texture2D(t,uv0+px).rgb+texture2D(t,uv0-px).rgb+texture2D(t,uv0+vec2(px.x,-px.y)).rgb+texture2D(t,uv0-vec2(px.x,-px.y)).rgb; gl_FragColor=vec4(c/8.,1.); }`, { t: { value: null }, px: { value: new THREE.Vector2() } });
    this.up = mk(`uniform sampler2D t,u; uniform vec2 px; void main(){ vec3 c=texture2D(u,uv0).rgb;
      vec3 s=texture2D(t,uv0+vec2(px.x,0)).rgb+texture2D(t,uv0-vec2(px.x,0)).rgb+texture2D(t,uv0+vec2(0,px.y)).rgb+texture2D(t,uv0-vec2(0,px.y)).rgb;
      gl_FragColor=vec4(c+s*.25,1.); }`, { t: { value: null }, u: { value: null }, px: { value: new THREE.Vector2() } });
    this.final = mk(`uniform sampler2D tScene,tBloom,tDepth,tOver; uniform mat4 invVP,prevVP; uniform vec2 sun; uniform float rays,focus,dof,near,far,bloom,fade,flash,time,mblur,aspect; uniform vec3 rayCol,flashCol;
      float lin(float d){ return near*far/(far-d*(far-near)); }
      void main(){
        float d=texture2D(tDepth,uv0).x; float z=lin(d);
        vec4 w=invVP*vec4(uv0*2.-1.,d*2.-1.,1.); w/=w.w; vec4 pp=prevVP*w; vec2 vel=(uv0-(pp.xy/pp.w*.5+.5))*mblur;
        float vl=length(vel); if(vl>.03) vel*=.03/vl;
        float coc=clamp((z-focus)/(focus*2.2),-1.,1.); coc=abs(coc)*dof*.0065;
        vec3 c=vec3(0);
        for(int i=0;i<16;i++){ float fi=float(i); float r=sqrt((fi+.5)/16.); float a=fi*2.39996;
          vec2 o=vec2(cos(a)/aspect,sin(a))*r*coc + vel*((fi+.5)/16.-.5);
          c+=texture2D(tScene,uv0+o).rgb; }
        c/=16.;
        c+=texture2D(tBloom,uv0).rgb*bloom;
        if(rays>0.){ vec2 st=(sun-uv0)/40.; vec2 p=uv0; float dec=1.; vec3 g=vec3(0);
          float j=fract(sin(dot(uv0,vec2(12.9,78.2)))*43758.5);
          p+=st*j;
          for(int i=0;i<40;i++){ p+=st; float sd=step(.99999,texture2D(tDepth,p).x); vec3 s=texture2D(tScene,p).rgb;
            float near1=1.-smoothstep(.0,.55,length((p-sun)*vec2(aspect,1.)));
            g+=s*sd*near1*dec; dec*=.965; }
          c+=g*rayCol*rays*.05; }
        c+=flashCol*flash;
        vec3 hi=max(c-.75,0.); c=min(c,.75)+.25*(1.-exp(-hi*2.6));
        float l=dot(c,vec3(.3,.59,.11)); c=mix(vec3(l),c,1.1);
        vec2 q=uv0-.5; c*=1.-dot(q,q)*.55;
        c+=(fract(sin(dot(uv0+fract(time),vec2(12.9898,78.233)))*43758.5453)-.5)*.018;
        c*=fade;
        c*=step(abs(q.y),.438);
        vec4 o=texture2D(tOver,uv0); c=mix(c,o.rgb,o.a);
        gl_FragColor=vec4(c,1.); }`, {
      tScene: { value: null }, tBloom: { value: null }, tDepth: { value: null }, tOver: { value: overlay }, invVP: { value: new THREE.Matrix4() }, prevVP: { value: new THREE.Matrix4() },
      sun: { value: new THREE.Vector2() }, rays: { value: 0 }, rayCol: { value: new THREE.Color(1, 1, 1) }, focus: { value: 10 }, dof: { value: 1 }, near: { value: 0.1 }, far: { value: 1500 },
      bloom: { value: 1 }, fade: { value: 1 }, flash: { value: 0 }, flashCol: { value: new THREE.Color(1, 1, 1) }, time: { value: 0 }, mblur: { value: 0.6 }, aspect: { value: 16 / 9 },
    });
  }
  resize(w, h) {
    const o = { type: THREE.HalfFloatType, depthBuffer: false };
    for (const t of [this.scene, ...(this.a || []), ...(this.b || [])]) t && t.dispose();
    this.scene = new THREE.WebGLRenderTarget(w, h, { type: THREE.HalfFloatType, samples: 4 });
    this.scene.depthTexture = new THREE.DepthTexture(w, h, THREE.UnsignedIntType);
    this.a = []; this.b = [];
    for (let i = 0; i < 6; i++) {
      const W = Math.max(2, w >> (i + 1)), H = Math.max(2, h >> (i + 1));
      this.a.push(new THREE.WebGLRenderTarget(W, H, o)); this.b.push(new THREE.WebGLRenderTarget(W, H, o));
    }
    this.final.uniforms.aspect.value = w / h;
  }
  pass(mat, target) { this.quad.material = mat; this.r.setRenderTarget(target); this.r.render(this.qs, this.cam); }
  render(scene, camera) {
    this.r.setRenderTarget(this.scene); this.r.render(scene, camera);
    this.bright.uniforms.t.value = this.scene.texture; this.pass(this.bright, this.a[0]);
    for (let i = 1; i < 6; i++) { this.down.uniforms.t.value = this.a[i - 1].texture; this.down.uniforms.px.value.set(1 / this.a[i - 1].width, 1 / this.a[i - 1].height); this.pass(this.down, this.a[i]); }
    let prev = this.a[5];
    for (let i = 4; i >= 0; i--) {
      const u = this.up.uniforms; u.t.value = prev.texture; u.u.value = this.a[i].texture; u.px.value.set(1.5 / prev.width, 1.5 / prev.height);
      this.pass(this.up, this.b[i]); prev = this.b[i];
    }
    const f = this.final.uniforms;
    f.tScene.value = this.scene.texture; f.tDepth.value = this.scene.depthTexture; f.tBloom.value = prev.texture;
    f.near.value = camera.near; f.far.value = camera.far;
    this.pass(this.final, null);
  }
}
