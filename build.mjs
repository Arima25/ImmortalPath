import { build } from 'esbuild';
import { writeFileSync, mkdirSync } from 'node:fs';

const res = await build({ entryPoints: ['src/main.js'], bundle: true, minify: true, format: 'iife', write: false });
const js = res.outputFiles[0].text.replace(/<\/script/g, '<\\/script');
const html = `<!doctype html>
<meta charset="utf-8"><title>Cultivation: Immortal Path — Cinematic</title>
<style>
html,body{margin:0;height:100%;background:#000;color:#dff6fa;font:14px Georgia,serif;overflow:hidden}
body{display:flex;align-items:center;justify-content:center}
#start{position:fixed;inset:0;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:18px;background:rgba(3,8,20,.55)}
#start[hidden]{display:none}
#start h1{margin:0;font:bold 56px KaiTi,STKaiti,serif;color:#fff1cc;text-shadow:0 0 24px #000}
button{background:#0d2233cc;color:#dff6fa;border:1px solid #4fb8c4;padding:6px 12px;font:inherit;cursor:pointer}
#go{font-size:20px;padding:12px 34px}
#bar{position:fixed;left:0;right:0;bottom:0;padding:10px 14px;background:linear-gradient(transparent,#000d);display:flex;flex-direction:column;gap:6px;opacity:0;transition:opacity .3s}
#bar:hover,#bar:focus-within{opacity:1}
.row{display:flex;gap:8px;align-items:center;flex-wrap:wrap}
#seek{flex:1}
</style>
<canvas id="c"></canvas>
<div id="start"><h1>修仙 · 長生路</h1><div>Cultivation: Immortal Path — 118 second cinematic concept</div><button id="go">▶ Play with sound</button></div>
<div id="bar">
  <div class="row" id="chapters"></div>
  <div class="row"><button id="play">▶</button><input id="seek" type="range" min="0" step="0.05" value="0"><span id="time"></span><button id="mute">🔊</button><button id="full">⛶</button><button id="export">Export MP4</button></div>
</div>
<script>${js}</script>`;
mkdirSync('dist', { recursive: true });
writeFileSync('dist/immortal-path.html', html);
console.log('dist/immortal-path.html', (html.length / 1024 | 0) + ' KB');
