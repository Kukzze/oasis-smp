// Side-by-side contact sheet (original | new) of selected textures, upscaled with nearest neighbour.
'use strict';
const fs = require('fs');
const { decode, encode } = require('./png');
const [srcDir, newDir, out, ...rels] = process.argv.slice(2);
const SCALE = 4, CELL = 64 * SCALE, GAP = 8;
const W = 2 * CELL + 3 * GAP, H = rels.length * (CELL + GAP) + GAP;
const img = { width: W, height: H, data: Buffer.alloc(W * H * 4) };
for (let i = 0; i < img.data.length; i += 4) { img.data[i] = 40; img.data[i + 1] = 40; img.data[i + 2] = 48; img.data[i + 3] = 255; }
rels.forEach((rel, row) => {
  [srcDir, newDir].forEach((dir, col) => {
    const t = decode(fs.readFileSync(`${dir}/${rel}`));
    const s = Math.min(SCALE, Math.floor(CELL / Math.max(t.width, t.height)));
    for (let y = 0; y < t.height * s; y++) for (let x = 0; x < t.width * s; x++) {
      const si = (Math.floor(y / s) * t.width + Math.floor(x / s)) * 4;
      if (t.data[si + 3] < 10) continue;
      const di = ((GAP + row * (CELL + GAP) + y) * W + GAP + col * (CELL + GAP) + x) * 4;
      t.data.copy(img.data, di, si, si + 4);
    }
  });
});
fs.writeFileSync(out, encode(img));
