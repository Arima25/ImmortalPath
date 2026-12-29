// node render.mjs shots 3 12 25 ...   |   node render.mjs video
import puppeteer from 'puppeteer-core';
import { createServer } from 'node:http';
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';

const [mode, ...args] = process.argv.slice(2);
const server = createServer((req, res) => {
  if (req.method === 'POST') {
    const chunks = [];
    req.on('data', (c) => chunks.push(c));
    req.on('end', () => { writeFileSync('dist/immortal-path.mp4', Buffer.concat(chunks)); res.end('ok'); });
    return;
  }
  res.setHeader('content-type', 'text/html; charset=utf-8');
  res.end(readFileSync('dist/immortal-path.html'));
}).listen(0, '127.0.0.1');
await new Promise((r) => server.on('listening', r));

const browser = await puppeteer.launch({
  executablePath: 'C:/Program Files/Google/Chrome/Application/chrome.exe',
  headless: true, protocolTimeout: 0,
  args: ['--use-angle=d3d11', '--enable-gpu', '--ignore-gpu-blocklist'],
});
const page = await browser.newPage();
let failed = false;
page.on('console', (m) => console.log('[page]', m.text().slice(0, 600)));
page.on('pageerror', (e) => { failed = true; console.log('[error]', e.message); });
await page.setViewport({ width: 1280, height: 720 });
await page.goto(`http://127.0.0.1:${server.address().port}/`);
await page.waitForFunction('window.film', { timeout: 90000 }).catch((e) => { console.log(e.message); failed = true; });

if (!failed && mode === 'shots') {
  mkdirSync('shots', { recursive: true });
  await page.evaluate(() => { window.film.setExporting(true); window.film.resize(960, 540); });
  for (const t of args.map(Number)) {
    const start = Date.now();
    const url = await page.evaluate((t) => { window.film.draw(t); return document.getElementById('c').toDataURL('image/jpeg', 0.9); }, t);
    writeFileSync(`shots/t${t}.jpg`, Buffer.from(url.split(',')[1], 'base64'));
    console.log('shot', t, Date.now() - start, 'ms');
  }
} else if (!failed) {
  const size = await page.evaluate(async () => {
    let next = 0;
    const blob = await window.film.exportMP4({ onProgress: (p) => { if (p >= next) { console.log('progress ' + Math.round(p * 100) + '%'); next += 0.1; } } });
    await fetch('/save', { method: 'POST', body: blob });
    return blob.size;
  });
  console.log('saved dist/immortal-path.mp4', (size / 1e6).toFixed(1), 'MB');
}
await browser.close();
server.close();
if (failed) process.exitCode = 1;
