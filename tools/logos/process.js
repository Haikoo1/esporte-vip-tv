// Converte as folhas de logos do site (fundo branco, grade cinza) para PNG com fundo transparente,
// feitas para fundo escuro: preto/cinza vira branco, cores fortes ficam vivas e claras.
// Uso: node process.js   (lê src/grade-*.png, grava ../../app/src/main/assets/logos/grade-*.png)
const fs = require("fs");
const zlib = require("zlib");
const path = require("path");

function readPng(file) {
  const b = fs.readFileSync(file);
  let p = 8, w, h, depth, ctype, plte = null, trns = null; const idat = [];
  while (p < b.length) {
    const len = b.readUInt32BE(p), type = b.toString("ascii", p + 4, p + 8), d = b.subarray(p + 8, p + 8 + len);
    if (type === "IHDR") { w = d.readUInt32BE(0); h = d.readUInt32BE(4); depth = d[8]; ctype = d[9]; if (d[12]) throw new Error("interlaced"); }
    else if (type === "PLTE") plte = d; else if (type === "tRNS") trns = d; else if (type === "IDAT") idat.push(d);
    p += 12 + len;
  }
  if (depth !== 8) throw new Error("depth " + depth);
  const ch = { 0: 1, 2: 3, 3: 1, 4: 2, 6: 4 }[ctype];
  const raw = zlib.inflateSync(Buffer.concat(idat));
  const stride = w * ch, out = Buffer.alloc(h * stride);
  for (let y = 0; y < h; y++) {
    const f = raw[y * (stride + 1)], src = raw.subarray(y * (stride + 1) + 1, (y + 1) * (stride + 1));
    for (let x = 0; x < stride; x++) {
      const a = x >= ch ? out[y * stride + x - ch] : 0, up = y ? out[(y - 1) * stride + x] : 0, c = x >= ch && y ? out[(y - 1) * stride + x - ch] : 0;
      let v = src[x];
      if (f === 1) v += a; else if (f === 2) v += up; else if (f === 3) v += (a + up) >> 1;
      else if (f === 4) { const pa = Math.abs(up - c), pb = Math.abs(a - c), pc = Math.abs(a + up - 2 * c), pr = pa <= pb && pa <= pc ? a : pb <= pc ? up : c; v += pr; }
      out[y * stride + x] = v & 255;
    }
  }
  const rgba = new Uint8ClampedArray(w * h * 4);
  for (let i = 0; i < w * h; i++) {
    if (ctype === 3) { const k = out[i]; rgba.set([plte[k * 3], plte[k * 3 + 1], plte[k * 3 + 2], trns && k < trns.length ? trns[k] : 255], i * 4); }
    else if (ctype === 2) rgba.set([out[i * 3], out[i * 3 + 1], out[i * 3 + 2], 255], i * 4);
    else if (ctype === 6) rgba.set(out.subarray(i * 4, i * 4 + 4), i * 4);
    else if (ctype === 0) rgba.set([out[i], out[i], out[i], 255], i * 4);
    else rgba.set([out[i * 2], out[i * 2], out[i * 2], out[i * 2 + 1]], i * 4);
  }
  return { w, h, rgba };
}

function writePng(file, w, h, rgba) {
  const raw = Buffer.alloc(h * (w * 4 + 1));
  for (let y = 0; y < h; y++) { raw[y * (w * 4 + 1)] = 0; Buffer.from(rgba.buffer, y * w * 4, w * 4).copy(raw, y * (w * 4 + 1) + 1); }
  const chunk = (t, d) => { const l = Buffer.alloc(4); l.writeUInt32BE(d.length); const td = Buffer.concat([Buffer.from(t), d]); const c = Buffer.alloc(4); c.writeUInt32BE(zlib.crc32(td) >>> 0); return Buffer.concat([l, td, c]); };
  const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(w, 0); ihdr.writeUInt32BE(h, 4); ihdr[8] = 8; ihdr[9] = 6;
  fs.writeFileSync(file, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk("IHDR", ihdr), chunk("IDAT", zlib.deflateSync(raw, { level: 9 })), chunk("IEND", Buffer.alloc(0))]));
}

function rgb2hsl(r, g, b) {
  r /= 255; g /= 255; b /= 255;
  const mx = Math.max(r, g, b), mn = Math.min(r, g, b), l = (mx + mn) / 2; let h = 0, s = 0;
  if (mx !== mn) {
    const d = mx - mn; s = l > 0.5 ? d / (2 - mx - mn) : d / (mx + mn);
    h = mx === r ? (g - b) / d + (g < b ? 6 : 0) : mx === g ? (b - r) / d + 2 : (r - g) / d + 4; h /= 6;
  }
  return [h, s, l];
}
function hsl2rgb(h, s, l) {
  if (s === 0) return [l * 255, l * 255, l * 255];
  const q = l < 0.5 ? l * (1 + s) : l + s - l * s, p = 2 * l - q;
  const f = (t) => { t = (t + 1) % 1; return 255 * (t < 1 / 6 ? p + (q - p) * 6 * t : t < 0.5 ? q : t < 2 / 3 ? p + (q - p) * (2 / 3 - t) * 6 : p); };
  return [f(h + 1 / 3), f(h), f(h - 1 / 3)];
}

function convert({ w, h, rgba }) {
  // 1) Linhas da grade: colunas e linhas quase todas cinza (#C7C7C7) são apagadas.
  const gray = (i) => Math.abs(rgba[i] - 199) < 10 && Math.abs(rgba[i + 1] - 199) < 10 && Math.abs(rgba[i + 2] - 199) < 10;
  const kill = new Uint8Array(w * h);
  for (let x = 0; x < w; x++) { let n = 0; for (let y = 0; y < h; y++) if (gray((y * w + x) * 4)) n++; if (n > h * 0.7) for (let y = 0; y < h; y++) kill[y * w + x] = 1; }
  for (let y = 0; y < h; y++) { let n = 0; for (let x = 0; x < w; x++) if (gray((y * w + x) * 4)) n++; if (n > w * 0.7) for (let x = 0; x < w; x++) kill[y * w + x] = 1; }
  const out = new Uint8ClampedArray(w * h * 4);
  for (let i = 0; i < w * h; i++) {
    let r = rgba[i * 4], g = rgba[i * 4 + 1], b = rgba[i * 4 + 2], a = rgba[i * 4 + 3] / 255;
    // pixels vizinhos de uma linha apagada também são fundo
    if (kill[i] || a === 0) continue;
    // 2) "cor para alfa" sobre o branco: quanto mais longe do branco, mais opaco.
    const d = Math.max(255 - r, 255 - g, 255 - b);
    const alpha = Math.min(1, Math.max(0, (d - 14) / 70)) * a;
    if (alpha <= 0) continue;
    // 3) cor normal: tira o branco misturado nas bordas; só preto/cinza viram branco (somem no fundo escuro)
    //    e cores muito escuras clareiam um pouco.
    let [hh, sat, l] = rgb2hsl(r, g, b);
    if (sat < 0.28 && l < 0.85) { r = g = b = 255; }
    else {
      const un = (c) => Math.max(0, Math.min(255, (c - 255 * (1 - alpha)) / alpha));
      [r, g, b] = [un(r), un(g), un(b)];
      [hh, sat, l] = rgb2hsl(r, g, b);
      if (l < 0.4) [r, g, b] = hsl2rgb(hh, sat, 0.4);
    }
    out.set([r, g, b, Math.round(alpha * 255)], i * 4);
  }
  return out;
}

const dest = path.join(__dirname, "../../app/src/main/assets/logos");
fs.mkdirSync(dest, { recursive: true });
for (const f of fs.readdirSync(path.join(__dirname, "src")).filter((x) => /^grade-.*\.png$/.test(x))) {
  const img = readPng(path.join(__dirname, "src", f));
  writePng(path.join(dest, f), img.w, img.h, convert(img));
  console.log(f, img.w + "x" + img.h, fs.statSync(path.join(dest, f)).size);
}

// Prévia sobre fundo escuro, para conferir o resultado a olho.
if (process.argv[2] === "preview") {
  for (const n of ["br", "b2"]) {
    const img = readPng(path.join(dest, `grade-${n}.png`));
    const o = new Uint8ClampedArray(img.w * img.h * 4);
    for (let i = 0; i < img.w * img.h; i++) {
      const a = img.rgba[i * 4 + 3] / 255;
      for (let c = 0; c < 3; c++) o[i * 4 + c] = img.rgba[i * 4 + c] * a + [11, 15, 23][c] * (1 - a);
      o[i * 4 + 3] = 255;
    }
    writePng(path.join(__dirname, `preview-${n}.png`), img.w, img.h, o);
  }
}
