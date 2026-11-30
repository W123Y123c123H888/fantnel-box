// 打包成 ustar(.tar.gz)：保留符号链接/权限，长文件名用 GNU LongLink。
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';

const rootDir = process.argv[2];
const outFile = process.argv[3];
const level = Number(process.argv[4] || 6);

const out = fs.createWriteStream(outFile);
const gz = zlib.createGzip({ level, chunkSize: 1 << 20 });
gz.pipe(out);

const sleep = ms => new Promise(r => setTimeout(r, ms));

function oct(n, len) {
  return Math.trunc(n).toString(8).padStart(len - 1, '0') + '\0';
}

function pad(buf, size) {
  const rest = size % 512;
  return rest === 0 ? buf : Buffer.concat([buf, Buffer.alloc(512 - rest)]);
}

function baseHeader(name, mode, size, mtime, type, linkname) {
  const h = Buffer.alloc(512);
  h.write(name, 0, 100, 'latin1');
  h.write(oct(mode & 0o7777, 8), 100, 'latin1');
  h.write(oct(0, 8), 108, 'latin1');
  h.write(oct(0, 8), 116, 'latin1');
  h.write(oct(size, 12), 124, 'latin1');
  h.write(oct(mtime, 12), 136, 'latin1');
  h.write('        ', 148, 'latin1');
  h.write(type, 156, 'latin1');
  h.write((linkname || '').slice(0, 100), 157, 'latin1');
  h.write('ustar\0', 257, 'latin1');
  h.write('00', 263, 'latin1');
  h.write('root', 265, 'latin1');
  h.write('root', 297, 'latin1');
  h.write(oct(0, 8), 329, 'latin1');
  h.write(oct(0, 8), 337, 'latin1');
  let sum = 0;
  for (const b of h) sum += b;
  h.write(sum.toString(8).padStart(6, '0') + '\0 ', 148, 'latin1');
  return h;
}

async function write(buf) {
  if (!gz.write(buf)) await new Promise(r => gz.once('drain', r));
}

async function addEntry(rel, full, st) {
  let name = rel;
  if (st.isDirectory()) name = name.replace(/\/$/, '') + '/';
  const link = st.isSymbolicLink() ? fs.readlinkSync(full) : '';
  if (Buffer.byteLength(name) > 100) {
    await write(baseHeader('././@LongLink', 0o644, Buffer.byteLength(name) + 1, st.mtimeMs,
      'L', ''));
    await write(pad(Buffer.from(name + '\0', 'latin1'), Buffer.byteLength(name) + 1));
    name = name.slice(0, 100);
  }
  if (Buffer.byteLength(link) > 100) {
    await write(baseHeader('././@LongLink', 0o644, Buffer.byteLength(link) + 1, st.mtimeMs,
      'K', ''));
    await write(pad(Buffer.from(link + '\0', 'latin1'), Buffer.byteLength(link) + 1));
  }

  if (st.isSymbolicLink()) {
    await write(baseHeader(name, 0o777, 0, st.mtimeMs, '2', link));
    return;
  }
  if (st.isDirectory()) {
    await write(baseHeader(name, (st.mode & 0o7777) | 0o111, 0, st.mtimeMs, '5', ''));
    const kids = fs.readdirSync(full).sort();
    for (const k of kids) {
      const cf = path.join(full, k);
      const cs = fs.lstatSync(cf);
      if (cs.isFIFO() || cs.isSocket() || cs.isBlockDevice() || cs.isCharacterDevice()) continue;
      await addEntry(rel.replace(/\/$/, '') + '/' + k, cf, cs);
    }
    return;
  }
  if (st.isFile()) {
    const size = st.size;
    await write(baseHeader(name, st.mode & 0o7777, size, st.mtimeMs, '0', ''));
    const fd = fs.openSync(full, 'r');
    try {
      const buf = Buffer.alloc(1 << 20);
      let left = size;
      while (left > 0) {
        const n = fs.readSync(fd, buf, 0, Math.min(buf.length, left), null);
        if (n <= 0) break;
        await write(Buffer.from(buf.subarray(0, n)));
        left -= n;
      }
      if (left > 0) await write(Buffer.alloc(left));
    } finally {
      fs.closeSync(fd);
    }
    const rest = size % 512;
    if (rest) await write(Buffer.alloc(512 - rest));
  }
}

const t0 = Date.now();
const only = process.env.ONLY ? process.env.ONLY.split(',').filter(Boolean) : null;
if (only) {
  for (const n of only) {
    const full = path.join(rootDir, n);
    await addEntry(n, full, fs.lstatSync(full));
  }
} else {
  await addEntry('.', rootDir, fs.lstatSync(rootDir));
}
await write(Buffer.alloc(1024));
gz.end();
await new Promise(r => out.on('finish', r));
console.log(`done ${outFile} ${(fs.statSync(outFile).size / 1048576).toFixed(1)} MB in ${((Date.now() - t0) / 1000).toFixed(0)}s`);
