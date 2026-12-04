// 生成 1200×630 的社交分享图（og:image）
// 纯 JS 绘制：渐变底 + 光晕 + 像素字体标题 + 品牌角标，输出 PNG
import fs from "node:fs";
import zlib from "node:zlib";

const W = 1200, H = 630;
const buf = new Uint8ClampedArray(W * H * 4);

const hex = (h) => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];
const C = {
  bg1: hex("#080c14"), bg2: hex("#0f1726"),
  mint: hex("#5bf0c4"), violet: hex("#8b7cff"),
  text: hex("#e9f0fa"), muted: hex("#7c8ba1"),
};

const mix = (a, b, t) => [
  a[0] + (b[0] - a[0]) * t,
  a[1] + (b[1] - a[1]) * t,
  a[2] + (b[2] - a[2]) * t,
];

function blend(x, y, col, a) {
  if (x < 0 || y < 0 || x >= W || y >= H || a <= 0) return;
  const i = (y * W + x) * 4;
  const k = Math.min(1, a);
  buf[i] = buf[i] * (1 - k) + col[0] * k;
  buf[i + 1] = buf[i + 1] * (1 - k) + col[1] * k;
  buf[i + 2] = buf[i + 2] * (1 - k) + col[2] * k;
  buf[i + 3] = 255;
}

// ---- 背景 ----
for (let y = 0; y < H; y++) {
  for (let x = 0; x < W; x++) {
    const t = Math.min(1, Math.max(0, (x / W) * 0.45 + (y / H) * 0.55));
    const c = mix(C.bg1, C.bg2, t);
    const i = (y * W + x) * 4;
    buf[i] = c[0]; buf[i + 1] = c[1]; buf[i + 2] = c[2]; buf[i + 3] = 255;
  }
}
// 光晕
function glow(cx, cy, r, col, strength) {
  for (let y = Math.max(0, cy - r); y < Math.min(H, cy + r); y++) {
    for (let x = Math.max(0, cx - r); x < Math.min(W, cx + r); x++) {
      const d = Math.hypot(x - cx, y - cy) / r;
      if (d > 1) continue;
      blend(x, y, col, Math.pow(1 - d, 2.2) * strength);
    }
  }
}
glow(180, 60, 620, C.mint, 0.20);
glow(1080, 620, 640, C.violet, 0.18);

// 网格
for (let y = 0; y < H; y += 48) for (let x = 0; x < W; x++) blend(x, y, [255, 255, 255], 0.018);
for (let x = 0; x < W; x += 48) for (let y = 0; y < H; y++) blend(x, y, [255, 255, 255], 0.018);

// ---- 圆角矩形 ----
function roundRect(x0, y0, w, h, r, col, alpha = 1, gradient = null) {
  for (let y = y0; y < y0 + h; y++) {
    for (let x = x0; x < x0 + w; x++) {
      const dx = Math.max(x0 + r - x, 0, x - (x0 + w - r));
      const dy = Math.max(y0 + r - y, 0, y - (y0 + h - r));
      const d = Math.hypot(dx, dy);
      if (d <= r) {
        let c = col;
        if (gradient) c = mix(gradient[0], gradient[1], Math.min(1, Math.max(0, ((x - x0) / w) * 0.5 + ((y - y0) / h) * 0.5)));
        const edge = Math.min(1, r - d);
        blend(x, y, c, alpha * Math.min(1, edge));
      }
    }
  }
}

// ---- 线（粗） ----
function seg(x1, y1, x2, y2, width, col, alpha = 1) {
  const minX = Math.min(x1, x2) - width, maxX = Math.max(x1, x2) + width;
  const minY = Math.min(y1, y2) - width, maxY = Math.max(y1, y2) + width;
  for (let y = Math.floor(minY); y <= Math.ceil(maxY); y++) {
    for (let x = Math.floor(minX); x <= Math.ceil(maxX); x++) {
      const vx = x2 - x1, vy = y2 - y1;
      let t = ((x - x1) * vx + (y - y1) * vy) / (vx * vx + vy * vy);
      t = Math.max(0, Math.min(1, t));
      const px = x1 + t * vx, py = y1 + t * vy;
      const d = Math.hypot(x - px, y - py);
      if (d <= width) blend(x, y, col, alpha * Math.min(1, width - d + 0.5));
    }
  }
}

// ---- 5x7 像素字体 ----
const GLYPHS = {
  A: [".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"],
  B: ["####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."],
  C: [".###.", "#...#", "#....", "#....", "#....", "#...#", ".###."],
  D: ["####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."],
  E: ["#####", "#....", "#....", "####.", "#....", "#....", "#####"],
  F: ["#####", "#....", "#....", "####.", "#....", "#....", "#...."],
  G: [".###.", "#...#", "#....", "#.###", "#...#", "#...#", ".###."],
  H: ["#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"],
  I: [".###.", "..#..", "..#..", "..#..", "..#..", "..#..", ".###."],
  J: ["..###", "...#.", "...#.", "...#.", "...#.", "#..#.", ".##.."],
  K: ["#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"],
  L: ["#....", "#....", "#....", "#....", "#....", "#....", "#####"],
  M: ["#...#", "##.##", "#.#.#", "#...#", "#...#", "#...#", "#...#"],
  N: ["#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#", "#...#"],
  O: [".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
  P: ["####.", "#...#", "#...#", "####.", "#....", "#....", "#...."],
  Q: [".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"],
  R: ["####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"],
  S: [".####", "#....", "#....", ".###.", "....#", "....#", "####."],
  T: ["#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."],
  U: ["#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
  V: ["#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#.."],
  W: ["#...#", "#...#", "#...#", "#.#.#", "#.#.#", "##.##", "#...#"],
  X: ["#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#"],
  Y: ["#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."],
  Z: ["#####", "....#", "...#.", "..#..", ".#...", "#....", "#####"],
  0: [".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."],
  1: ["..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."],
  2: [".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"],
  3: ["####.", "....#", "....#", ".###.", "....#", "....#", "####."],
  4: ["...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."],
  5: ["#####", "#....", "####.", "....#", "....#", "#...#", ".###."],
  6: [".###.", "#....", "#....", "####.", "#...#", "#...#", ".###."],
  7: ["#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."],
  8: [".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."],
  9: [".###.", "#...#", "#...#", ".####", "....#", "....#", ".###."],
  " ": [".....", ".....", ".....", ".....", ".....", ".....", "....."],
  ".": [".....", ".....", ".....", ".....", ".....", ".##..", ".##.."],
  "-": [".....", ".....", ".....", "#####", ".....", ".....", "....."],
  "·": [".....", ".....", "..#..", ".###.", "..#..", ".....", "....."],
  "/": ["....#", "...#.", "...#.", "..#..", ".#...", ".#...", "#...."],
  ":": [".....", ".##..", ".##..", ".....", ".##..", ".##..", "....."],
  "+": [".....", "..#..", "..#..", "#####", "..#..", "..#..", "....."],
};
const FONT = {};
for (const [k, rows] of Object.entries(GLYPHS)) FONT[k] = rows.join("");
for (const [k, v] of Object.entries(FONT)) {
  if (v.length !== 35) throw new Error("glyph " + k + " len " + v.length);
}


function textWidth(s, scale, gap = 1) {
  return s.length * 5 * scale + (s.length - 1) * gap * scale;
}

function drawText(s, x, y, scale, col, alpha = 1) {
  const gap = 1;
  let cx = x;
  for (const ch of s.toUpperCase()) {
    const g = FONT[ch] || FONT[" "];
    for (let r = 0; r < 7; r++) {
      for (let c = 0; c < 5; c++) {
        if (g[r * 5 + c] !== "#") continue;
        const px0 = cx + c * scale, py0 = y + r * scale;
        for (let dy = 0; dy < scale; dy++)
          for (let dx = 0; dx < scale; dx++) blend(px0 + dx, py0 + dy, col, alpha);
      }
    }
    cx += (5 + gap) * scale;
  }
  return cx;
}

// ---- 左上角 logo ----
roundRect(72, 72, 132, 132, 30, null, 1, [C.mint, C.violet]);
const ink = [0x04, 0x14, 0x0f];
seg(105, 112, 138, 138, 9, ink);
seg(138, 138, 105, 164, 9, ink);
seg(148, 164, 172, 164, 9, ink);

// ---- 标题 ----
drawText("FANTNEL BOX", 232, 92, 8, C.text);
drawText("LINUX IN ONE APK", 232, 176, 3, C.mint, 0.95);

// 分隔线
for (let x = 72; x < 1128; x++) blend(x, 250, [255, 255, 255], 0.10);

// ---- 三个 chip ----
const chips = ["UBUNTU 24.04", ".NET SDK 10", "NO ROOT"];
let cx = 72;
for (const label of chips) {
  const tw = textWidth(label, 2);
  const cw = tw + 36;
  roundRect(cx, 288, cw, 46, 12, [255, 255, 255], 0.04);
  // 边框
  for (let x = cx; x < cx + cw; x++) { blend(x, 288, C.muted, 0.28); blend(x, 288 + 45, C.muted, 0.28); }
  for (let y = 288; y < 288 + 46; y++) { blend(cx, y, C.muted, 0.28); blend(cx + cw - 1, y, C.muted, 0.28); }
  drawText(label, cx + 18, 288 + 12, 2, C.text, 0.85);
  cx += cw + 14;
}

// ---- 右下角水印 ----
seg(1040, 470, 1082, 508, 10, C.mint, 0.22);
seg(1082, 508, 1040, 546, 10, C.mint, 0.22);
seg(1094, 546, 1122, 546, 10, C.mint, 0.22);

// 底部域名
drawText("FANTNEL-BOX-WEB", 72, 548, 2, C.muted, 0.75);
drawText("PROOT · ARM64 · 330MB", 760, 548, 2, C.muted, 0.55);

// ---- PNG 编码 ----
const raw = Buffer.alloc(H * (W * 4 + 1));
for (let y = 0; y < H; y++) {
  raw[y * (W * 4 + 1)] = 0;
  Buffer.from(buf.buffer, y * W * 4, W * 4).copy(raw, y * (W * 4 + 1) + 1);
}
const crcTable = (() => {
  const t = new Int32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    t[n] = c;
  }
  return t;
})();
const crc32 = (b) => {
  let c = 0xffffffff;
  for (const x of b) c = crcTable[(c ^ x) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
};
const chunk = (type, data) => {
  const len = Buffer.alloc(4); len.writeUInt32BE(data.length);
  const body = Buffer.concat([Buffer.from(type, "latin1"), data]);
  const crc = Buffer.alloc(4); crc.writeUInt32BE(crc32(body));
  return Buffer.concat([len, body, crc]);
};
const ihdr = Buffer.alloc(13);
ihdr.writeUInt32BE(W, 0); ihdr.writeUInt32BE(H, 4);
ihdr[8] = 8; ihdr[9] = 6;
const png = Buffer.concat([
  Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
  chunk("IHDR", ihdr),
  chunk("IDAT", zlib.deflateSync(raw, { level: 9 })),
  chunk("IEND", Buffer.alloc(0)),
]);
fs.writeFileSync(process.argv[2], png);
console.log("share.png", png.length, "bytes");
