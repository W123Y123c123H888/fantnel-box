import fs from 'node:fs';
import zlib from 'node:zlib';

const N = 192, SS = 4, W = N * SS;
const img = new Float32Array(W * W * 4);

const c1 = [0x5b, 0xf0, 0xc4];
const c2 = [0x8b, 0x7c, 0xff];
const ink = [0x04, 0x14, 0x0f];

const R = 0.235 * W;         // 圆角半径
const m = W * 0.0;           // 边距

function segDist(px, py, ax, ay, bx, by) {
  const vx = bx - ax, vy = by - ay;
  const wx = px - ax, wy = py - ay;
  let t = (wx * vx + wy * vy) / (vx * vx + vy * vy);
  t = Math.max(0, Math.min(1, t));
  const dx = px - (ax + t * vx), dy = py - (ay + t * vy);
  return Math.hypot(dx, dy);
}

function insideRoundRect(px, py, x0, y0, x1, y1, r) {
  const cx = Math.min(Math.max(px, x0 + r), x1 - r);
  const cy = Math.min(Math.max(py, y0 + r), y1 - r);
  return Math.hypot(px - cx, py - cy) <= r || (px >= x0 + r && px <= x1 - r && py >= y0 && py <= y1) ||
    (py >= y0 + r && py <= y1 - r && px >= x0 && px <= x1);
}

for (let y = 0; y < W; y++) {
  for (let x = 0; x < W; x++) {
    const i = (y * W + x) * 4;
    const inBg = insideRoundRect(x, y, m, m, W - m, W - m, R);
    if (!inBg) { img[i + 3] = 0; continue; }
    const t = Math.min(1, Math.max(0, ((x / W) * 0.55 + (y / W) * 0.45)));
    let r = c1[0] + (c2[0] - c1[0]) * t;
    let g = c1[1] + (c2[1] - c1[1]) * t;
    let b = c1[2] + (c2[2] - c1[2]) * t;

    const sw = W * 0.055;
    const d1 = segDist(x, y, W * 0.32, W * 0.30, W * 0.50, W * 0.50);
    const d2 = segDist(x, y, W * 0.50, W * 0.50, W * 0.32, W * 0.70);
    const d3 = segDist(x, y, W * 0.56, W * 0.70, W * 0.71, W * 0.70);
    const d = Math.min(d1, d2, d3);
    const a = Math.max(0, Math.min(1, (sw - d) / (W * 0.004)));
    if (a > 0) {
      r = r * (1 - a) + ink[0] * a;
      g = g * (1 - a) + ink[1] * a;
      b = b * (1 - a) + ink[2] * a;
    }
    img[i] = r; img[i + 1] = g; img[i + 2] = b; img[i + 3] = 255;
  }
}

// 下采样
const out = Buffer.alloc(N * N * 4);
for (let y = 0; y < N; y++) {
  for (let x = 0; x < N; x++) {
    let r = 0, g = 0, b = 0, a = 0;
    for (let sy = 0; sy < SS; sy++) {
      for (let sx = 0; sx < SS; sx++) {
        const i = ((y * SS + sy) * W + (x * SS + sx)) * 4;
        r += img[i]; g += img[i + 1]; b += img[i + 2]; a += img[i + 3];
      }
    }
    const n = SS * SS;
    const o = (y * N + x) * 4;
    out[o] = Math.round(r / n);
    out[o + 1] = Math.round(g / n);
    out[o + 2] = Math.round(b / n);
    out[o + 3] = Math.round(a / n);
  }
}

const raw = Buffer.alloc(N * (N * 4 + 1));
for (let y = 0; y < N; y++) {
  raw[y * (N * 4 + 1)] = 0;
  out.copy(raw, y * (N * 4 + 1) + 1, y * N * 4, (y + 1) * N * 4);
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

function crc32(buf) {
  let c = 0xffffffff;
  for (const b of buf) c = crcTable[(c ^ b) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}

function chunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length);
  const td = Buffer.concat([Buffer.from(type, 'latin1'), data]);
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(td));
  return Buffer.concat([len, td, crc]);
}

const ihdr = Buffer.alloc(13);
ihdr.writeUInt32BE(N, 0);
ihdr.writeUInt32BE(N, 4);
ihdr[8] = 8; ihdr[9] = 6; ihdr[10] = 0; ihdr[11] = 0; ihdr[12] = 0;

const png = Buffer.concat([
  Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
  chunk('IHDR', ihdr),
  chunk('IDAT', zlib.deflateSync(raw, { level: 9 })),
  chunk('IEND', Buffer.alloc(0)),
]);

fs.writeFileSync(process.argv[2], png);
console.log('icon', png.length, 'bytes');
