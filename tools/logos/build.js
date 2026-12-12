// Gera uma PNG transparente por logo (assets/logo/) a partir das folhas originais do site (tools/logos/src).
// Logos "de tipografia" ficam brancas; logos preenchidas (mascotes, emblemas) mantêm as cores.
// chans.json: [nome, classes, folha, posição, tamanho-css, w, h] extraído do site. Também grava "l" em assets/canais.json.
const fs = require("fs"), zlib = require("zlib"), path = require("path");
eval(fs.readFileSync(path.join(__dirname, "process.js"), "utf8").split("function convert")[0].replace(/const (fs|zlib|path) = require\([^)]*\);/g, ""));
const root = path.join(__dirname, "../../app/src/main/assets");
const out = path.join(root, "logo"); fs.rmSync(out, { recursive: true, force: true }); fs.mkdirSync(out, { recursive: true });
const chans = JSON.parse(JSON.parse(fs.readFileSync(path.join(__dirname, "chans.json"), "utf8")));
const clamp = (v) => Math.max(0, Math.min(1, v));

function killMask(png) { // linhas cinza da grade
  const { w, h, rgba } = png;
  const gray = (i) => Math.abs(rgba[i] - 199) < 10 && Math.abs(rgba[i + 1] - 199) < 10 && Math.abs(rgba[i + 2] - 199) < 10;
  const kill = new Uint8Array(w * h);
  for (let x = 0; x < w; x++) { let n = 0; for (let y = 0; y < h; y++) if (gray((y * w + x) * 4)) n++; if (n > h * 0.7) for (let y = 0; y < h; y++) kill[y * w + x] = 1; }
  for (let y = 0; y < h; y++) { let n = 0; for (let x = 0; x < w; x++) if (gray((y * w + x) * 4)) n++; if (n > w * 0.7) for (let x = 0; x < w; x++) kill[y * w + x] = 1; }
  return kill;
}

function cell(png, kill, x0, y0, w, h) {
  const px = new Uint8ClampedArray(w * h * 4), d = new Float32Array(w * h), k = new Uint8Array(w * h);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const sx = x0 + x, sy = y0 + y, o = y * w + x;
    if (sx >= png.w || sy >= png.h) { k[o] = 1; continue; }
    const i = (sy * png.w + sx) * 4;
    px.set([png.rgba[i], png.rgba[i + 1], png.rgba[i + 2], 255], o * 4);
    d[o] = Math.max(255 - png.rgba[i], 255 - png.rgba[i + 1], 255 - png.rgba[i + 2]);
    k[o] = kill[sy * png.w + sx];
  }
  // fundo = branco/grade ligado à borda da célula
  const bg = (o) => k[o] || d[o] <= 18, reach = new Uint8Array(w * h), st = [];
  const push = (x, y) => { const o = y * w + x; if (!reach[o] && bg(o)) { reach[o] = 1; st.push(o); } };
  for (let x = 0; x < w; x++) { push(x, 0); push(x, h - 1); }
  for (let y = 0; y < h; y++) { push(0, y); push(w - 1, y); }
  while (st.length) { const o = st.pop(), x = o % w, y = (o / w) | 0; if (x > 0) push(x - 1, y); if (x < w - 1) push(x + 1, y); if (y > 0) push(x, y - 1); if (y < h - 1) push(x, y + 1); }
  const near = (set, o) => { const x = o % w, y = (o / w) | 0; for (let dy = -1; dy <= 1; dy++) for (let dx = -1; dx <= 1; dx++) { const xx = x + dx, yy = y + dy; if (xx >= 0 && yy >= 0 && xx < w && yy < h && set[yy * w + xx]) return true; } return false; };
  const e1 = new Uint8Array(w * h), e2 = new Uint8Array(w * h);
  for (let o = 0; o < w * h; o++) if (!reach[o] && near(reach, o)) e1[o] = 1;
  for (let o = 0; o < w * h; o++) if (!reach[o] && !e1[o] && d[o] < 90 && near(e1, o)) e2[o] = 1;
  return { px, d, reach, e1, e2, w, h };
}

function color(c) { // cores originais, bordas sem halo branco
  const { px, d, reach, e1, e2, w, h } = c, out = new Uint8ClampedArray(w * h * 4);
  for (let o = 0; o < w * h; o++) {
    if (reach[o]) continue;
    let a = 1;
    if (e1[o] || e2[o]) a = clamp(d[o] / (e1[o] ? 110 : 150));
    if (a < 0.04) continue;
    for (let ch = 0; ch < 3; ch++) out[o * 4 + ch] = Math.max(0, Math.min(255, (px[o * 4 + ch] - 255 * (1 - a)) / a));
    out[o * 4 + 3] = Math.round(a * 255);
  }
  return out;
}

function white(c) { // só a forma, em branco
  const { d, reach, w, h } = c, out = new Uint8ClampedArray(w * h * 4);
  for (let o = 0; o < w * h; o++) {
    const a = reach[o] && d[o] <= 18 ? 0 : clamp((d[o] - 12) / 90);
    if (a < 0.04) continue;
    out.set([255, 255, 255, Math.round(a * 255)], o * 4);
  }
  return out;
}

function filled(c, col) { // preenchida (mascote/emblema) ou tipografia?
  const { w, h } = c; let n = 0; const hue = new Array(12).fill(0); let colored = 0;
  for (let o = 0; o < w * h; o++) {
    if (col[o * 4 + 3] < 128) continue; n++;
    const [hh, s, l] = rgb2hsl(col[o * 4], col[o * 4 + 1], col[o * 4 + 2]);
    if (s > 0.3 && l > 0.12 && l < 0.92) { hue[Math.floor(hh * 12) % 12]++; colored++; }
  }
  const coverage = n / (w * h), buckets = hue.filter((v) => v > Math.max(12, n * 0.08)).length;
  return { is: (coverage > FILL_COVER && colored / n >= 0.15) || buckets >= FILL_HUES, coverage, buckets };
}
const FILL_COVER = +(process.env.FILL_COVER || 0.42), FILL_HUES = +(process.env.FILL_HUES || 3);

const sheets = {}, byName = {}, done = new Set(), info = [];
for (const [name, , sheet, pos, size] of chans) {
  const id = sheet.replace("grade-", "").replace(".png", "");
  if (!sheets[id]) { const png = readPng(path.join(__dirname, "src", sheet)); sheets[id] = { png, kill: killMask(png) }; }
  const s = sheets[id], k = s.png.w / parseFloat(size), ky = s.png.h / parseFloat(size.split(" ")[1]);
  const [px, py] = pos.split(" ").map(parseFloat);
  const file = `${id}_${-px}_${-py}`;
  if (!done.has(file)) {
    done.add(file);
    const w = Math.round(70 * k), h = Math.round(48 * ky);
    const c = cell(s.png, s.kill, Math.round(-px * k), Math.round(-py * ky), w, h);
    const col = color(c), f = filled(c, col), res = f.is ? col : white(c);
    let any = false; for (let i = 3; i < res.length; i += 4) if (res[i] > 40) { any = true; break; }
    if (any) { writePng(path.join(out, file + ".png"), w, h, res); info.push({ file, name, ...f }); done.add(file + "+"); }
  }
  if (done.has(file + "+") && !(name in byName)) byName[name] = file;
}
const cj = path.join(root, "canais.json"), cat = JSON.parse(fs.readFileSync(cj, "utf8"));
let n = 0, m = 0;
for (const g of cat) for (const c of g.ch) { m++; delete c.l; if (byName[c.n]) { c.l = byName[c.n]; n++; } }
fs.writeFileSync(cj, JSON.stringify(cat));
fs.writeFileSync(path.join(__dirname, "last-run.json"), JSON.stringify(info));
console.log("logos", info.length, "cheias", info.filter((i) => i.is).length, "| canais com logo", n, "de", m);
