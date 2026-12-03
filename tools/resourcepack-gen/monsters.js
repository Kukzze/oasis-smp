// Redesigned hostile mobs for the Gamer's Oasis pack: hand-drawn faces, rot, blood, cracks and embers painted over
// the vanilla 26.3 art, plus soft top-down shading on every box so the models read with more depth.
// Passive mobs are left vanilla. Reads vanilla textures from src/ and writes into mobs/.
// Order: run indian.js, then this, then package.js. Both write into mobs/.
// Usage: node monsters.js
'use strict';
const fs = require('fs');
const path = require('path');
const { decode, encode } = require('./png');

const WORK = path.resolve(__dirname, '..');
const SRC = path.join(WORK, 'src', 'assets', 'minecraft', 'textures', 'entity');
const OUT = path.join(WORK, 'mobs', 'assets', 'minecraft', 'textures', 'entity');

const hex = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16));
const clamp = (v) => Math.max(0, Math.min(255, Math.round(v)));
const mix = (a, b, t) => [0, 1, 2].map((k) => a[k] + (b[k] - a[k]) * t);
const lum = (c) => (0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]) / 255;
const scale = (c, m) => [c[0] * m, c[1] * m, c[2] * m];

function hsv([r, g, b]) {
  r /= 255; g /= 255; b /= 255;
  const mx = Math.max(r, g, b);
  const d = mx - Math.min(r, g, b);
  let h = 0;
  if (d) {
    if (mx === r) h = ((g - b) / d) % 6;
    else if (mx === g) h = (b - r) / d + 2;
    else h = (r - g) / d + 4;
    h *= 60;
    if (h < 0) h += 360;
  }
  return [h, mx ? d / mx : 0, mx];
}

function rgb(h, s, v) {
  h = ((h % 360) + 360) % 360;
  s = Math.max(0, Math.min(1, s));
  v = Math.max(0, Math.min(1, v));
  const c = v * s;
  const x = c * (1 - Math.abs(((h / 60) % 2) - 1));
  const m = v - c;
  const [r, g, b] = h < 60 ? [c, x, 0] : h < 120 ? [x, c, 0] : h < 180 ? [0, c, x] : h < 240 ? [0, x, c] : h < 300 ? [x, 0, c] : [c, 0, x];
  return [(r + m) * 255, (g + m) * 255, (b + m) * 255];
}

// Hue shift, saturation and value scale, then contrast around mid grey.
function adjust(c, { dh = 0, ks = 1, kv = 1, contrast = 1 } = {}) {
  const [h, s, v] = hsv(c);
  return rgb(h + dh, s * ks, 0.5 + (v * kv - 0.5) * contrast);
}

function rng(seed) {
  let a = seed >>> 0;
  return () => {
    a = (a + 0x6d2b79f5) >>> 0;
    let t = a;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

function ramp(...stops) {
  const S = stops.map(hex);
  return (t) => {
    t = Math.max(0, Math.min(1, t));
    const s = t * (S.length - 1);
    const i = Math.min(S.length - 2, Math.floor(s));
    return mix(S[i], S[i + 1], s - i);
  };
}

let written = 0;

class Tex {
  constructor(rel) {
    this.rel = rel;
    Object.assign(this, decode(fs.readFileSync(path.join(SRC, rel))));
  }
  idx(x, y) { return (y * this.width + x) * 4; }
  get(x, y) { const i = this.idx(x, y); return [this.data[i], this.data[i + 1], this.data[i + 2], this.data[i + 3]]; }
  set(x, y, c, a = 255) {
    const i = this.idx(x, y);
    this.data[i] = clamp(c[0]); this.data[i + 1] = clamp(c[1]); this.data[i + 2] = clamp(c[2]); this.data[i + 3] = a;
  }
  opaque(x, y) { return x >= 0 && y >= 0 && x < this.width && y < this.height && this.data[this.idx(x, y) + 3] > 8; }
  // fn(colour, x, y, rx, ry) returns a new colour or nothing; alpha is kept
  each([x0, y0, w, h], fn) {
    for (let y = y0; y < y0 + h; y++) {
      for (let x = x0; x < x0 + w; x++) {
        if (!this.opaque(x, y)) continue;
        const c = this.get(x, y);
        const out = fn(c, x, y, x - x0, y - y0);
        if (out) this.set(x, y, out, c[3]);
      }
    }
  }
  all(fn) { this.each([0, 0, this.width, this.height], fn); }
  // Pixel art: one string per row, '.' keeps the existing pixel.
  draw(x0, y0, rows, pal) {
    rows.forEach((row, y) => [...row].forEach((ch, x) => {
      if (ch === '.') return;
      if (!pal[ch]) throw new Error(`${this.rel}: no colour for '${ch}'`);
      this.set(x0 + x, y0 + y, hex(pal[ch]));
    }));
  }
  // A small blot that drips downwards, kept inside rect.
  splat(rect, x, y, n, colour, r, strength = 0.85) {
    const [rx, ry, rw, rh] = rect;
    const c = hex(colour);
    for (let k = 0; k < n; k++) {
      if (x >= rx && y >= ry && x < rx + rw && y < ry + rh && this.opaque(x, y)) {
        const old = this.get(x, y);
        this.set(x, y, mix(old, c, strength * (0.8 + r() * 0.2)), old[3]);
      }
      const d = r();
      if (d < 0.35) x += r() < 0.5 ? -1 : 1;
      else if (d < 0.85) y += 1;
      else y -= 1;
    }
  }
  // Thin cracks wandering downwards from random points inside rect.
  cracks(rect, count, colour, r, len = 4) {
    const [rx, ry, rw, rh] = rect;
    const c = hex(colour);
    for (let n = 0; n < count; n++) {
      let x = rx + Math.floor(r() * rw);
      let y = ry + Math.floor(r() * rh);
      for (let k = 0; k < len; k++) {
        if (x < rx || y < ry || x >= rx + rw || y >= ry + rh) break;
        if (this.opaque(x, y)) this.set(x, y, c, this.get(x, y)[3]);
        y += 1;
        if (r() < 0.45) x += r() < 0.5 ? -1 : 1;
      }
    }
  }
  save() {
    const file = path.join(OUT, this.rel);
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, encode(this));
    written++;
  }
}

// Texture rectangles of a model box at texture offset (u, v) with size w x h x d.
const faces = (u, v, w, h, d) => ({
  top: [u + d, v, w, d], bottom: [u + d + w, v, w, d],
  right: [u, v + d, d, h], front: [u + d, v + d, w, h], left: [u + d + w, v + d, d, h], back: [u + 2 * d + w, v + d, w, h],
});

// Light from above: sides fade darker towards the bottom with slightly darker edges, tops brighter, undersides darker.
function shade(t, box, k = 1) {
  const f = faces(...box);
  for (const side of ['right', 'front', 'left', 'back']) {
    const [, , w, h] = f[side];
    t.each(f[side], (c, x, y, rx, ry) => {
      let m = 1.05 - 0.2 * k * (ry / Math.max(1, h - 1));
      if (rx === 0 || rx === w - 1) m -= 0.04 * k;
      return scale(c, m);
    });
  }
  t.each(f.top, (c) => scale(c, 1 + 0.06 * k));
  t.each(f.bottom, (c) => scale(c, 1 - 0.22 * k));
}

const HUMANOID = { head: [0, 0, 8, 8, 8], body: [16, 16, 8, 12, 4], arm: [40, 16, 4, 12, 4], leg: [0, 16, 4, 12, 4] };
const BONY = { head: [0, 0, 8, 8, 8], body: [16, 16, 8, 12, 4], arm: [40, 16, 2, 12, 2], leg: [0, 16, 2, 12, 2] };
function shadeAll(t, boxes, headK = 0.6) {
  for (const [name, box] of Object.entries(boxes)) shade(t, box, name === 'head' ? headK : 1);
}

// ------------------------------------------------------------------ zombies

const ZOMBIE_FACE = {
  rows: ['SLLHLLSD', 'LSRSSLSS', 'DKKSSKKD', 'KXEDDEXK', 'DXXSSXXD', 'SDSKKSRS', 'DMTMTMTD', 'DKMMMMKD'],
  pal: { S: '#5b7f45', L: '#6c9154', H: '#80a565', D: '#3e5f30', K: '#24381c', X: '#0c100a', E: '#ff5a2e', R: '#6d6b3f', M: '#1d0c0a', T: '#cfc6a0' },
};

// Rotting skin, a grimy torn shirt and muddy trousers.
function zombieColours(t, r) {
  t.all((c) => {
    const [h, s, v] = hsv(c);
    if (v < 0.14) return mix(c, [8, 10, 8], 0.5);
    if (h >= 60 && h < 160) {
      let out = adjust(c, { dh: -6, ks: 0.85, kv: 0.86, contrast: 1.1 });
      const n = r();
      if (n < 0.12) out = mix(out, hex('#6d6b3f'), 0.35);
      else if (n < 0.2) out = scale(out, 0.82);
      return out;
    }
    if (h >= 160 && h < 215) {
      const out = adjust(c, { dh: -8, ks: 0.5, kv: 0.7, contrast: 1.05 });
      return r() < 0.15 ? mix(out, hex('#3a3428'), 0.3) : out;
    }
    if (h >= 215 && h < 300) {
      const out = adjust(c, { ks: 0.55, kv: 0.72, contrast: 1.05 });
      return r() < 0.12 ? scale(out, 0.85) : out;
    }
    return null;
  });
}

function zombie() {
  const t = new Tex('zombie/zombie.png');
  const r = rng(101);
  zombieColours(t, r);
  const skin = { s: '#567a41', d: '#33502a' };
  // torn shirt showing skin, front and back
  t.draw(25, 22, ['.dd', 'dss', '.ds'], skin);
  t.draw(36, 27, ['dd.', 'sss', '.s.'], skin);
  // blood on the shirt and hands
  const front = [20, 20, 8, 12];
  const back = [32, 20, 8, 12];
  t.splat(front, 21, 22, 8, '#5a1410', r);
  t.splat(front, 26, 27, 6, '#7c1d16', r);
  t.splat(back, 34, 23, 6, '#5a1410', r);
  t.each([48, 16, 4, 4], (c) => mix(c, hex('#4a1a12'), 0.3));
  // torn knee and mud on the trouser legs
  t.draw(5, 26, ['ddd', 'sss'], skin);
  t.each([0, 29, 16, 3], (c, x, y) => mix(c, hex('#3b2f22'), [0.2, 0.35, 0.5][y - 29]));
  // bone showing through a wound on both arms, a gash on the scalp
  const wound = { r: '#7a1a14', b: '#d8d0b0' };
  t.draw(41, 26, ['rbr', 'rbr', '.r.'], wound);
  t.draw(49, 25, ['rb', 'rb', 'r.'], wound);
  t.draw(11, 2, ['rR', 'Rr', '.r'], { r: '#7a1a14', R: '#4a0d0a' });
  t.draw(8, 8, ZOMBIE_FACE.rows, ZOMBIE_FACE.pal);
  shadeAll(t, HUMANOID);
  t.save();
}

const HUSK_FACE = {
  rows: ['WWWWWWWW', 'wwwwwwww', 'DKKSSKKD', 'KXADDAXK', 'DXXSSXXD', 'SDSKKSDS', 'DMTMTMMD', 'DSMMMMSD'],
  pal: { S: '#a89160', D: '#7a6a48', K: '#4e4330', X: '#120e08', A: '#ffb52e', M: '#24180c', T: '#e2d6b0', W: '#e6dbb8', w: '#a39470' },
};

function huskColours(t, r) {
  t.all((c) => {
    let out = adjust(c, { ks: 0.8, kv: 0.9, contrast: 1.08 });
    const n = r();
    if (n < 0.1) out = mix(out, hex('#8a7a55'), 0.3);
    else if (n < 0.16) out = mix(out, hex('#3f3526'), 0.35);
    return out;
  });
}

// Desert mummy: bandaged limbs and chest, amber eyes.
function husk() {
  const t = new Tex('zombie/husk.png');
  const r = rng(202);
  huskColours(t, r);
  const light = hex('#ddd1ac');
  const dark = hex('#a8996f');
  const wrap = (rect, start) => t.each(rect, (c, x, y) => {
    if (r() < 0.15) return null; // frayed gaps
    const k = (y + Math.floor(x / 4)) % 4;
    if (y < start) return null;
    return k === 0 ? light : k === 1 ? dark : null;
  });
  wrap([40, 20, 16, 12], 21);
  wrap([0, 20, 16, 10], 21);
  for (const row of [3, 8]) {
    t.each([20, 20 + row, 8, 1], () => light);
    t.each([20, 21 + row, 8, 1], (c) => mix(c, dark, 0.7));
    t.each([32, 20 + row, 8, 1], () => light);
  }
  t.splat([20, 20, 8, 12], 22, 24, 5, '#5c2a12', r, 0.6);
  t.draw(8, 8, HUSK_FACE.rows, HUSK_FACE.pal);
  shadeAll(t, HUMANOID);
  t.save();
}

function babyOf(rel, colours, seed) {
  const t = new Tex(rel);
  colours(t, rng(seed));
  t.save();
}

// ------------------------------------------------------------------ skeletons

const SKULL = ['AABAAABA', 'ACAABACA', 'BAAAAAAB', 'AXXAAXXA', 'BXPCCPXB', 'ABAXXABA', 'KTKTTKTK', 'BBAAAABB'];

function boneMob(rel, o) {
  const t = new Tex(rel);
  const r = rng(o.seed);
  t.all((c) => {
    const l = lum(c);
    if (l < o.lo) return mix(hex(o.pal.X), c, 0.25);
    return o.ramp((l - o.lo) / (o.hi - o.lo) + (r() - 0.5) * 0.06);
  });
  for (const rect of [[8, 0, 8, 8], [0, 8, 8, 8], [16, 8, 16, 8], [0, 18, 8, 12], [40, 18, 8, 12], [16, 20, 24, 12]]) {
    t.cracks(rect, o.cracks, o.crack, r, 3);
    if (o.ember) t.cracks(rect, 1, o.ember, r, 2);
  }
  t.draw(8, 8, SKULL, o.pal);
  shadeAll(t, BONY);
  t.save();
}

// ------------------------------------------------------------------ creeper

function creeper() {
  const t = new Tex('creeper/creeper.png');
  const r = rng(303);
  const leaf = ramp('#0f2a0c', '#1d4718', '#2c6a25', '#438f37', '#64b552', '#93d677');
  t.all((c) => leaf(Math.min(0.92, (lum(c) - 0.1) / 0.75) + (r() - 0.5) * 0.08));
  // darker moss patches, kept off the face
  for (let n = 0; n < 14; n++) {
    const x = Math.floor(r() * 64);
    const y = Math.floor(r() * 32);
    if (x >= 8 && x < 16 && y >= 8 && y < 16) continue;
    t.splat([0, 0, 64, 32], x, y, 5, '#173d14', r, 0.55);
  }
  t.draw(8, 8, ['........', '........', '.KK..KK.', '.KR..RK.', '...KK...', '..KMMK..', '..MMMM..', '..M..M..'],
    { K: '#0a1608', M: '#040703', R: '#5a0d08' });
  shadeAll(t, { head: [0, 0, 8, 8, 8], body: [16, 16, 8, 12, 4], leg: [0, 16, 4, 6, 4] });
  t.save();
}

// ------------------------------------------------------------------ spiders

function spider(rel, colours, marking, seed) {
  const t = new Tex(rel);
  const r = rng(seed);
  t.all((c) => {
    const [h, s] = hsv(c);
    if (s > 0.6 && (h < 20 || h > 340)) return null; // eyes, lit by the glowing layer
    return colours(Math.min(1, (lum(c) - 0.05) / 0.55) + (r() - 0.5) * 0.1);
  });
  // hourglass on the back of the abdomen
  t.draw(15, 16, ['RRRR', '.RR.', '.rr.', '.RR.', 'RRRR'], marking);
  shadeAll(t, { head: [32, 4, 8, 8, 8], neck: [0, 0, 6, 6, 6], body: [0, 12, 10, 8, 12], leg: [18, 0, 16, 2, 2] }, 0.8);
  t.save();
}

function spiderEyes() {
  const t = new Tex('spider/spider_eyes.png');
  t.all((c) => hex(c[0] >= 200 ? '#ff6a3d' : c[0] >= 140 ? '#ff2a1a' : '#b80f0b'));
  t.save();
}

// ------------------------------------------------------------------ enderman

function enderman() {
  const t = new Tex('enderman/enderman.png');
  const r = rng(404);
  t.all((c) => {
    if (lum(c) > 0.5) return hex('#e07bff');
    const n = r();
    if (n < 0.05) return mix(c, hex('#2a1240'), 0.8);
    if (n < 0.08) return mix(c, hex('#3f1f63'), 0.7);
    return null;
  });
  shadeAll(t, { head: [0, 0, 8, 8, 8], jaw: [0, 16, 8, 8, 8], body: [32, 16, 8, 12, 4], limb: [56, 0, 2, 30, 2] }, 0.5);
  t.save();
}

function endermanEyes() {
  const t = new Tex('enderman/enderman_eyes.png');
  t.all((c) => hex(c[0] > 210 ? '#ffb8ff' : '#d02cff'));
  // a dim glow under each eye
  for (const x of [9, 14]) t.set(x, 13, hex('#6b1594'));
  t.save();
}

// ------------------------------------------------------------------ run

zombie();
babyOf('zombie/zombie_baby.png', zombieColours, 111);
husk();
babyOf('zombie/husk_baby.png', huskColours, 222);
boneMob('skeleton/skeleton.png', {
  seed: 505, lo: 0.42, hi: 0.92, cracks: 2, crack: '#7d7362',
  ramp: ramp('#4e463a', '#8d8370', '#bdb39a', '#ddd5bf', '#f1ebda'),
  pal: { A: '#ddd5bf', B: '#bdb39a', C: '#8d8370', X: '#0d0b0a', P: '#a9e7ff', K: '#2a2520', T: '#efe8d4' },
});
boneMob('skeleton/stray.png', {
  seed: 606, lo: 0.42, hi: 0.92, cracks: 2, crack: '#6f8796',
  ramp: ramp('#3b4a55', '#7c8f9c', '#b3c6d1', '#d9e7ee', '#f4fbff'),
  pal: { A: '#d6e4ec', B: '#aebfca', C: '#6f8796', X: '#081016', P: '#5fe1ff', K: '#1d2a33', T: '#eef8fd' },
});
boneMob('skeleton/wither_skeleton.png', {
  seed: 707, lo: 0.06, hi: 0.34, cracks: 1, crack: '#151312', ember: '#e0480f',
  ramp: ramp('#0b0a0a', '#1c1a19', '#2e2b29', '#45403c', '#5c5651'),
  pal: { A: '#3b3734', B: '#2a2725', C: '#c2340b', X: '#050404', P: '#ff8a1f', K: '#120f0e', T: '#55504c' },
});
creeper();
spider('spider/spider.png', ramp('#0c0807', '#1d1411', '#33231c', '#4d372b', '#6b5040'), { R: '#b3171b', r: '#7a0e11' }, 808);
spider('spider/cave_spider.png', ramp('#04100f', '#0a2422', '#123a37', '#1d5651', '#2e756d'), { R: '#7bdc3a', r: '#4a9a1f' }, 909);
spiderEyes();
enderman();
endermanEyes();
console.log(`monster textures written: ${written}`);
