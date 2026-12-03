// Procedural pixel-art textures for the Oasis SMP Arsenal resource pack.
// Every texture is drawn from implicit shapes, then outlined, and encoded as PNG without dependencies.
'use strict';
const zlib = require('zlib');

// ---------- PNG encoding ----------
const CRC_TABLE = (() => {
  const t = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    t[n] = c >>> 0;
  }
  return t;
})();
function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}
function chunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length);
  const td = Buffer.concat([Buffer.from(type, 'ascii'), data]);
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(td));
  return Buffer.concat([len, td, crc]);
}
function encodePng(img) {
  const { w, h, px } = img;
  const raw = Buffer.alloc(h * (w * 4 + 1));
  for (let y = 0; y < h; y++) {
    raw[y * (w * 4 + 1)] = 0;
    for (let x = 0; x < w; x++) {
      const s = (y * w + x) * 4;
      const d = y * (w * 4 + 1) + 1 + x * 4;
      raw[d] = px[s]; raw[d + 1] = px[s + 1]; raw[d + 2] = px[s + 2]; raw[d + 3] = px[s + 3];
    }
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(w, 0);
  ihdr.writeUInt32BE(h, 4);
  ihdr[8] = 8; ihdr[9] = 6; ihdr[10] = 0; ihdr[11] = 0; ihdr[12] = 0;
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', ihdr),
    chunk('IDAT', zlib.deflateSync(raw, { level: 9 })),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

// ---------- canvas helpers ----------
function hex(c, a = 255) {
  const n = parseInt(c.replace('#', ''), 16);
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255, a];
}
function canvas(w, h) { return { w, h, px: new Uint8Array(w * h * 4) }; }
function get(img, x, y) {
  if (x < 0 || y < 0 || x >= img.w || y >= img.h) return [0, 0, 0, 0];
  const i = (y * img.w + x) * 4;
  return [img.px[i], img.px[i + 1], img.px[i + 2], img.px[i + 3]];
}
function put(img, x, y, c) {
  if (x < 0 || y < 0 || x >= img.w || y >= img.h || !c) return;
  const i = (y * img.w + x) * 4;
  img.px[i] = c[0]; img.px[i + 1] = c[1]; img.px[i + 2] = c[2]; img.px[i + 3] = c[3] === undefined ? 255 : c[3];
}
function mix(a, b, t) {
  t = Math.max(0, Math.min(1, t));
  return [0, 1, 2, 3].map((i) => Math.round(a[i] + (b[i] - a[i]) * t));
}
// Paint pixels where the shape function returns a colour; coordinates are pixel centres.
function paint(img, fn) {
  for (let y = 0; y < img.h; y++) {
    for (let x = 0; x < img.w; x++) {
      const c = fn(x + 0.5, y + 0.5, x, y);
      if (c) put(img, x, y, c);
    }
  }
}
// Diagonal frame: "along" runs from the bottom-left corner to the top-right corner,
// "perp" is positive toward the bottom-right. This keeps handheld items pointing the vanilla way.
function diag(fn, size = 32) {
  const s = size / 32;
  return (px, py, x, y) => {
    const ax = px / s;
    const ay = py / s;
    const along = (ax - ay + 29) / Math.SQRT2;
    const perp = (ax + ay - 32) / Math.SQRT2;
    return fn(along, perp, x, y);
  };
}
// Dark outline around every opaque region (4-neighbour), drawn into transparent pixels only.
function outline(img, color, skip) {
  const marks = [];
  for (let y = 0; y < img.h; y++) {
    for (let x = 0; x < img.w; x++) {
      if (get(img, x, y)[3] !== 0) continue;
      for (const [dx, dy] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) {
        const n = get(img, x + dx, y + dy);
        if (n[3] > 0 && !(skip && skip(x + dx, y + dy))) { marks.push([x, y]); break; }
      }
    }
  }
  for (const [x, y] of marks) put(img, x, y, color);
}
// Add a soft glow halo (semi-transparent) around opaque pixels of the given colour family.
function glow(img, color, radius = 1) {
  const marks = [];
  for (let y = 0; y < img.h; y++) {
    for (let x = 0; x < img.w; x++) {
      if (get(img, x, y)[3] !== 0) continue;
      let best = 0;
      for (let dy = -radius; dy <= radius; dy++) {
        for (let dx = -radius; dx <= radius; dx++) {
          const n = get(img, x + dx, y + dy);
          if (n[3] === 255) best = Math.max(best, 1 - Math.hypot(dx, dy) / (radius + 1));
        }
      }
      if (best > 0) marks.push([x, y, best]);
    }
  }
  for (const [x, y, b] of marks) put(img, x, y, [color[0], color[1], color[2], Math.round(90 + 110 * b)]);
}
// Vertical strip of animation frames.
function strip(frames) {
  const w = frames[0].w;
  const h = frames[0].h;
  const out = canvas(w, h * frames.length);
  frames.forEach((f, i) => {
    for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) put(out, x, y + i * h, get(f, x, y));
  });
  return out;
}
const noise = (x, y, seed = 0) => {
  const s = Math.sin(x * 12.9898 + y * 78.233 + seed * 37.719) * 43758.5453;
  return s - Math.floor(s);
};

// ---------- weapons (32x32) ----------
function agniTalwar(frame) {
  const img = canvas(32, 32);
  const gold = hex('#f5c542'); const goldD = hex('#b07d12'); const ruby = hex('#ff2a1a');
  const wrapA = hex('#5a2a12'); const wrapB = hex('#a0521d');
  const core = hex('#fff6c2'); const mid = hex('#ffb020'); const edge = hex('#ff5a12'); const ember = hex('#c81e0a');
  const bladeW = (a) => 2.5 * (1 - Math.pow((a - 10) / 28.5, 2.2)) + 0.35;
  paint(img, diag((a, p) => {
    const ap = Math.abs(p);
    if (Math.hypot(a - 1.6, p) < 1.9) return Math.hypot(a - 1.1, p + 0.6) < 0.8 ? hex('#fff3b0') : gold;
    if (a >= 1.6 && a < 8.2 && ap < 1.15) return Math.floor(a * 1.4) % 2 ? wrapA : wrapB;
    if (a >= 8.2 && a < 10.2 && ap < 4.6) {
      if (ap > 3.4) return ruby;
      if (ap < 1.0) return hex('#ff6b3d');
      return a < 9.2 ? gold : goldD;
    }
    if (a >= 10.2 && a < 38.6) {
      const w = bladeW(a);
      if (ap < w) {
        if (ap < w * 0.32) return core;
        if (ap < w * 0.68) return mid;
        return p < 0 ? mix(edge, core, 0.25) : edge;
      }
    }
    return null;
  }));
  outline(img, hex('#2a0a00'));
  // flames licking off the blade, different every frame
  paint(img, diag((a, p, x, y) => {
    if (get(img, x, y)[3] !== 0 || a < 12 || a > 41) return null;
    const side = p < 0 ? -1 : 1;
    const w = a < 38.6 ? bladeW(a) : 0.5;
    const n = Math.sin(a * 0.95 + frame * 1.7 + side * 1.3) + 0.7 * Math.sin(a * 0.41 - frame * 2.4 + side);
    const reach = w + 1.4 + 1.1 * n;
    const d = Math.abs(p) - w;
    if (d > 0 && d < reach - w) {
      const t = d / Math.max(0.5, reach - w);
      if (noise(x, y, frame) > 0.82) return null;
      return t < 0.45 ? hex('#ff9a1a') : t < 0.8 ? hex('#ff4d0d') : hex('#c81e0a', 200);
    }
    return null;
  }));
  // sparks
  for (let k = 0; k < 6; k++) {
    const x = Math.floor(noise(k, frame, 3) * 18) + 13;
    const y = Math.floor(noise(frame, k, 5) * 16) + 1;
    if (get(img, x, y)[3] === 0) put(img, x, y, k % 2 ? hex('#ffe27a') : hex('#ff7a1a'));
  }
  void ember;
  return img;
}

function trishul() {
  const img = canvas(32, 32);
  const steelL = hex('#eaf6ff'); const steel = hex('#b8cde3'); const steelD = hex('#7189a8');
  const gold = hex('#f2c14e'); const cyan = hex('#7ff3ff'); const red = hex('#e0241f'); const drum = hex('#9c4a2a');
  paint(img, diag((a, p) => {
    const ap = Math.abs(p);
    // shaft
    if (a >= 0.8 && a < 28 && ap < 0.95) {
      if (Math.floor(a) % 6 === 0) return gold;
      return p < -0.2 ? steelL : p > 0.35 ? steelD : steel;
    }
    // damru (hourglass drum) with a red ribbon
    if (a >= 20.5 && a < 25.5 && ap < 0.8 + Math.abs(a - 23) * 0.95) return Math.abs(a - 23) < 0.6 ? gold : drum;
    if (a >= 18 && a < 26 && p > 1.4 && p < 2.6 + Math.sin(a * 0.9) * 0.9) return red;
    // crescent base
    if (ap < 5.2 && a >= 27 + 0.11 * p * p && a < 29.4 + 0.11 * p * p) return a < 28.2 + 0.11 * p * p ? steel : steelL;
    // centre prong
    if (a >= 29 && a < 41.5) {
      const w = 1.35 * Math.pow(1 - (a - 29) / 12.5, 0.8) + 0.15;
      if (ap < w) return a > 38.5 ? cyan : p < 0 ? steelL : steel;
    }
    // side prongs, curving slightly outward
    for (const s of [-1, 1]) {
      const c = s * (4.2 + Math.max(0, a - 33) * 0.12);
      if (a >= 30.5 && a < 38.5) {
        const w = 0.95 * (1 - (a - 30.5) / 8) + 0.2;
        if (Math.abs(p - c) < w) return a > 36 ? cyan : s * p < 4.4 ? steelL : steel;
      }
    }
    return null;
  }));
  outline(img, hex('#0b1a33'));
  // cool glow around the prong tips
  paint(img, diag((a, p, x, y) => {
    if (get(img, x, y)[3] !== 0 || a < 34) return null;
    for (const [dx, dy] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) {
      const n = get(img, x + dx, y + dy);
      if (n[3] === 255 && n[0] === 11) return a > 36 ? hex('#7ff3ff', 120) : null;
    }
    return null;
  }));
  void cyan;
  return img;
}

function vajra(frame) {
  const img = canvas(32, 32);
  const gold = hex('#ffd447'); const goldD = hex('#c9921b'); const goldL = hex('#fff1a8'); const tip = hex('#fffbe0');
  paint(img, diag((a, p) => {
    const d = Math.abs(a - 20.5);
    const ap = Math.abs(p);
    if (d < 2.6 && ap < 1.5) return Math.floor(a * 2) % 2 ? gold : goldD;
    if (d >= 2.6 && d < 4.0 && ap < 2.3) return goldL;
    if (d >= 4.0 && d < 18.6) {
      const t = (d - 4) / 14.6;
      if (ap < 1.0 - t * 0.55) return p < 0 ? goldL : gold;
      for (const k of [1, 0.55]) {
        const o = k * 3.4 * Math.sin(Math.PI * Math.min(1, t * 1.02));
        for (const s of [-1, 1]) if (Math.abs(p - s * o) < 0.72 - t * 0.2) return k === 1 ? gold : goldD;
      }
    }
    if (d >= 17.4 && d < 20.4 && ap < 1.35 - (d - 17.4) * 0.42) return tip;
    return null;
  }));
  outline(img, hex('#3b2600'));
  // crackling arcs between the prongs, changing every frame
  const arc = [hex('#7ff6ff'), hex('#ffffff'), hex('#b56cff')];
  paint(img, diag((a, p, x, y) => {
    if (get(img, x, y)[3] !== 0) return null;
    const d = Math.abs(a - 20.5);
    if (d < 3 || d > 21) return null;
    for (const side of [-1, 1]) {
      const z = side * (4.6 + 1.1 * Math.sin(d * 1.7 + frame * 2.1)) + 0.9 * Math.sin(d * 3.3 - frame * 1.5 + side);
      if (Math.abs(p - z) < 0.75) return arc[(frame + Math.floor(d / 2)) % 3];
    }
    return null;
  }));
  if (frame % 2 === 0) glow(img, hex('#9ef7ff'), 1);
  return img;
}

function sudarshanChakra(frame) {
  const img = canvas(32, 32);
  const teeth = hex('#ffe27a'); const toothTip = hex('#ffffff'); const ring = hex('#f0a500'); const ringD = hex('#b86e00');
  const band = hex('#ff6a00'); const spoke = hex('#ffd700'); const hub = hex('#c2410c'); const centre = hex('#fffbe6');
  const spin = (frame / 4) * (Math.PI * 2 / 12);
  paint(img, (x, y) => {
    const dx = x - 16; const dy = y - 16;
    const r = Math.hypot(dx, dy);
    const th = Math.atan2(dy, dx) + spin;
    const t = ((th / (Math.PI * 2)) * 12 % 1 + 1) % 1;
    if (r >= 10.6 && r < 10.6 + 4.6 * (1 - t)) return r > 13.2 ? toothTip : teeth;
    if (r >= 8.6 && r < 10.6) return Math.floor((th * 24) / (Math.PI * 2)) % 2 ? ring : ringD;
    if (r >= 6.0 && r < 8.6) return Math.abs(Math.sin(4 * (th + spin))) < 0.28 ? spoke : band;
    if (r >= 2.2 && r < 6.0) return Math.abs(Math.sin(4 * th)) < 0.35 ? spoke : hub;
    if (r < 2.2) return centre;
    return null;
  });
  outline(img, hex('#3a1300'));
  glow(img, hex('#ff9d00'), 1);
  return img;
}

function hanumanGada() {
  const img = canvas(32, 32);
  const gold = hex('#e8b931'); const goldL = hex('#fff3b0'); const goldM = hex('#f2b417'); const goldD = hex('#a8650a');
  const band = hex('#b91c1c'); const gem = hex('#2563eb');
  paint(img, diag((a, p) => {
    const ap = Math.abs(p);
    if (Math.hypot(a - 1.4, p) < 1.8) return goldM;
    if (a >= 1.4 && a < 20 && ap < 1.05) return Math.floor(a) % 4 === 0 ? band : p < 0 ? goldL : gold;
    if (a >= 19 && a < 22.5 && ap < 2.0) return a < 20.7 ? goldD : gold;
    const r = Math.hypot(a - 30, p);
    if (r < 8.6) {
      if (Math.abs(a - 30) < 0.9 && Math.floor(p + 9) % 3 === 0) return gem;
      if (Math.abs(Math.sin(p * 1.25)) < 0.17) return goldD;
      const light = (-(a - 30) * 0.35 + (p) * 0.75) / 8.6; // light from top-left
      return light < -0.45 ? goldL : light < 0.1 ? goldM : light < 0.55 ? gold : goldD;
    }
    if (a >= 38 && a < 42 && ap < (42 - a) * 0.42) return goldL;
    return null;
  }));
  outline(img, hex('#3b2300'));
  return img;
}

function brahmastra(pulling) {
  const img = canvas(32, 32);
  const wood = hex('#4c1d95'); const woodL = hex('#8b5cf6'); const gold = hex('#fbbf24');
  const string = hex('#e0f2fe'); const shaft = hex('#f59e0b'); const flame = hex('#ff4d00'); const white = hex('#fffbeb');
  const s = pulling ? 6 : 1.2;
  paint(img, diag((a, p) => {
    const c = -5.6 * Math.sin((Math.PI * a) / 41);
    if (a > 0.6 && a < 40.6 && Math.abs(p - c) < 1.15) {
      if (Math.abs(a - 20.5) < 2.6) return gold;
      if (a < 3.2 || a > 38) return gold;
      return p - c < 0 ? woodL : wood;
    }
    const sp = s * (1 - Math.abs(a - 20.5) / 19.6);
    if (a > 1 && a < 40 && Math.abs(p - sp) < 0.48) return string;
    // divine arrow across the grip, pointing to the top-left
    if (Math.abs(a - 20.5) < 0.6 && p > -10.6 && p <= s) return p > s - 2.2 ? woodL : shaft;
    if (p <= -8 && p > -11.6 && Math.abs(a - 20.5) < (p + 11.6) * 0.55) return p < -10.2 ? white : flame;
    return null;
  }));
  outline(img, hex('#1e0b3a'));
  if (pulling) glow(img, hex('#ff8a00'), 1);
  return img;
}

function yamrajScythe() {
  const img = canvas(32, 32);
  const shaft = hex('#1f1235'); const shaftL = hex('#5b2a86'); const bone = hex('#d6d3c9');
  const steel = hex('#c7d2fe'); const steelD = hex('#8b95c9'); const edge = hex('#f5f3ff'); const soul = hex('#a855f7');
  paint(img, diag((a, p) => {
    const ap = Math.abs(p);
    if (a >= 0.6 && a < 35 && ap < 0.85) return Math.floor(a) % 7 === 0 ? bone : p < 0 ? shaftL : shaft;
    const ro = Math.hypot(a - 22, p - 2);
    const ri = Math.hypot(a - 17, p + 2);
    if (ro < 14 && ri > 12.5 && p < 1 && a > 20 && a - p <= 43) {
      if (14 - ro < 1.0) return edge;
      if (14 - ro < 2.1) return soul;
      return ri - 12.5 < 1.2 ? steelD : steel;
    }
    if (Math.hypot(a - 34.4, p - 0.3) < 2.1) return bone;
    return null;
  }));
  // skull eyes on the joint
  paint(img, diag((a, p) => (Math.hypot(a - 34.9, p - 1.0) < 0.6 || Math.hypot(a - 33.8, p - 0.2) < 0.55 ? hex('#1a0b2e') : null)));
  outline(img, hex('#0a0612'));
  glow(img, hex('#7c3aed'), 1);
  return img;
}

function kaalBhairav() {
  const img = canvas(32, 32);
  const bone = hex('#e7e5e4'); const grip = hex('#18181b'); const wrap = hex('#991b1b'); const iron = hex('#3f3f46');
  const blade = hex('#27272a'); const bladeL = hex('#71717a'); const rune = hex('#ff2d2d');
  paint(img, diag((a, p) => {
    const ap = Math.abs(p);
    if (Math.hypot(a - 4.2, p) < 2.6) return (Math.hypot(a - 4.6, p + 1) < 0.7 || Math.hypot(a - 4.6, p - 1) < 0.7) ? hex('#ef4444') : bone;
    if (a >= 6.5 && a < 13 && ap < 1.05) return Math.floor(a * 1.3) % 2 ? grip : wrap;
    if (a >= 13 && a < 14.8 && ap < 3.9) return ap > 3 ? rune : iron;
    if (a >= 14.8 && a < 35.5) {
      const t = (a - 14.8) / 20.7;
      const c = 1.0 * Math.sin((a - 14.8) * 0.78);
      const w = 2.0 * (1 - Math.pow(t, 1.6)) + 0.25;
      if (Math.abs(p - c) < w) {
        if (Math.abs(p - c) < 0.45 && Math.floor(a) % 3 === 0) return rune;
        return p - c < -w * 0.45 ? bladeL : blade;
      }
    }
    return null;
  }));
  outline(img, hex('#000000'));
  glow(img, hex('#dc2626'), 1);
  return img;
}

function asuraShard() {
  const img = canvas(16, 16);
  const c1 = hex('#ff4d6d'); const c2 = hex('#c9184a'); const c3 = hex('#ffd6e0'); const c4 = hex('#7a0b2e');
  paint(img, (x, y) => {
    const shard = (cx, cy, w, hgt) => Math.abs(x - cx) / w + Math.abs(y - cy) / hgt < 1;
    if (shard(8, 8, 3.2, 7)) return Math.abs(x - 8) < 0.8 ? c3 : x < 8 ? c1 : c2;
    if (shard(4.5, 10.5, 1.8, 4)) return x < 4.5 ? c1 : c4;
    if (shard(11.5, 10, 1.8, 4.2)) return x < 11.5 ? c2 : c4;
    return null;
  });
  outline(img, hex('#2b0010'));
  glow(img, hex('#ff4d6d'), 1);
  return img;
}

// ---------- mob heads (16x16 faces) ----------
function skin(base, seed, shade = 0.16) {
  const img = canvas(16, 16);
  const dark = mix(base, [0, 0, 0, 255], shade);
  const light = mix(base, [255, 255, 255, 255], shade * 0.6);
  paint(img, (x, y, ix, iy) => {
    const n = noise(ix, iy, seed);
    return n < 0.18 ? dark : n > 0.86 ? light : base;
  });
  return img;
}
function rect(img, x1, y1, x2, y2, c) { for (let y = y1; y <= y2; y++) for (let x = x1; x <= x2; x++) put(img, x, y, c); }

function headSet(name) {
  const D = {
    rakshas: { skin: hex('#b91c1c'), hair: hex('#1c0a0a') },
    pishach: { skin: hex('#8fa58a'), hair: hex('#2d3a2a') },
    bhoot: { skin: hex('#dbeafe'), hair: hex('#bfdbfe') },
    chudail: { skin: hex('#9aa39a'), hair: hex('#0b0b0f') },
    daanav: { skin: hex('#3b2a78'), hair: hex('#14102b') },
    naag: { skin: hex('#15803d'), hair: hex('#0f5132') },
  }[name];
  const seed = name.length * 7;
  const face = skin(D.skin, seed);
  const side = skin(D.skin, seed + 1);
  const back = skin(D.skin, seed + 2);
  const top = skin(D.hair, seed + 3, 0.25);
  const bottom = skin(mix(D.skin, [0, 0, 0, 255], 0.3), seed + 4);
  const hair = D.hair;
  const add = (img, pts, c) => pts.forEach(([x, y]) => put(img, x, y, c));
  if (name === 'rakshas') {
    rect(face, 0, 0, 15, 2, hair); add(face, [[7, 3], [8, 3]], hex('#f59e0b'));
    rect(face, 2, 5, 6, 5, hair); rect(face, 9, 5, 13, 5, hair);
    rect(face, 3, 6, 5, 7, hex('#fde047')); rect(face, 10, 6, 12, 7, hex('#fde047'));
    add(face, [[4, 6], [11, 6]], hex('#ffffff')); add(face, [[4, 7], [11, 7]], hex('#7f1d1d'));
    rect(face, 7, 8, 8, 10, mix(D.skin, [0, 0, 0, 255], 0.3));
    rect(face, 3, 11, 12, 13, hex('#2b0505'));
    add(face, [[3, 11], [5, 11], [10, 11], [12, 11], [4, 13], [11, 13]], hex('#fafafa'));
    add(face, [[3, 12], [12, 12]], hex('#fafafa'));
    rect(side, 0, 0, 15, 3, hair); rect(back, 0, 0, 15, 6, hair);
  } else if (name === 'pishach') {
    rect(face, 0, 0, 15, 1, hair);
    rect(face, 2, 4, 6, 8, hex('#0c0c0c')); rect(face, 9, 4, 13, 8, hex('#0c0c0c'));
    add(face, [[4, 6], [11, 6]], hex('#ff1f1f')); add(face, [[4, 5], [11, 5]], hex('#ff8a8a'));
    rect(face, 2, 10, 13, 13, hex('#1a0606'));
    for (let x = 2; x <= 13; x += 2) { put(face, x, 10, hex('#f1f5d0')); put(face, x + 1, 13, hex('#f1f5d0')); }
    add(face, [[1, 3], [1, 4], [14, 9], [14, 10], [0, 12]], hex('#5b6b53'));
    rect(back, 0, 0, 15, 2, hair);
  } else if (name === 'bhoot') {
    rect(face, 0, 0, 15, 15, hex('#e0f2fe'));
    rect(face, 2, 4, 6, 9, hex('#020617')); rect(face, 9, 4, 13, 9, hex('#020617'));
    add(face, [[4, 6], [11, 6]], hex('#22d3ee'));
    rect(face, 6, 11, 9, 14, hex('#020617')); add(face, [[6, 11], [9, 11], [6, 14], [9, 14]], hex('#e0f2fe'));
    add(face, [[1, 12], [1, 13], [14, 12], [14, 13], [3, 15], [12, 15]], hex('#93c5fd'));
    for (const img of [side, back, top, bottom]) rect(img, 0, 0, 15, 15, hex('#dbeafe'));
    add(back, [[3, 4], [12, 9], [7, 13]], hex('#93c5fd'));
  } else if (name === 'chudail') {
    rect(face, 0, 0, 15, 3, hair); rect(face, 0, 0, 2, 15, hair); rect(face, 13, 0, 15, 15, hair);
    add(face, [[3, 4], [12, 4], [3, 14], [12, 15], [3, 15]], hair);
    rect(face, 4, 6, 6, 7, hex('#f8fafc')); rect(face, 9, 6, 11, 7, hex('#f8fafc'));
    add(face, [[5, 8], [10, 8]], hex('#4b5563'));
    rect(face, 5, 11, 10, 11, hex('#991b1b')); add(face, [[4, 10], [11, 10]], hex('#991b1b'));
    rect(face, 6, 12, 9, 12, hex('#1f0a0a'));
    for (const img of [side, back, top]) rect(img, 0, 0, 15, 15, hair);
    add(back, [[4, 3], [9, 7], [12, 12], [6, 14]], hex('#27272a'));
    add(side, [[5, 5], [10, 11]], hex('#27272a'));
  } else if (name === 'daanav') {
    rect(face, 0, 0, 15, 2, hair);
    add(face, [[7, 3], [8, 3], [7, 4], [8, 4]], hex('#ff6a00')); add(face, [[7, 3]], hex('#ffd166'));
    rect(face, 2, 6, 5, 7, hex('#ff7a00')); rect(face, 10, 6, 13, 7, hex('#ff7a00'));
    add(face, [[3, 6], [12, 6]], hex('#fff1c1'));
    rect(face, 2, 5, 5, 5, hair); rect(face, 10, 5, 13, 5, hair);
    rect(face, 4, 11, 11, 13, hex('#0f0a1f'));
    add(face, [[4, 10], [4, 11], [11, 10], [11, 11], [3, 9], [12, 9]], hex('#f5f0dc'));
    add(face, [[6, 13], [9, 13]], hex('#f5f0dc'));
    rect(back, 0, 0, 15, 5, hair);
  } else if (name === 'naag') {
    for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) if ((x + y * 2) % 5 === 0) put(face, x, y, hex('#166534'));
    rect(face, 2, 5, 5, 7, hex('#facc15')); rect(face, 10, 5, 13, 7, hex('#facc15'));
    rect(face, 3, 5, 3, 7, hex('#111827')); rect(face, 12, 5, 12, 7, hex('#111827'));
    rect(face, 4, 11, 11, 11, hex('#052e16'));
    add(face, [[7, 12], [8, 12], [7, 13], [8, 13], [6, 14], [9, 14], [6, 15], [9, 15]], hex('#ef4444'));
    // hood pattern on the back
    rect(back, 0, 0, 15, 15, hex('#14532d'));
    rect(back, 4, 3, 11, 9, hex('#fde68a')); rect(back, 6, 5, 9, 7, hex('#14532d'));
    add(back, [[5, 10], [10, 10], [7, 12], [8, 12]], hex('#fde68a'));
    for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) if ((x * 3 + y) % 6 === 0) put(side, x, y, hex('#166534'));
  }
  return { face, side, back, top, bottom };
}

function horn(light, dark) {
  const img = canvas(16, 16);
  paint(img, (x, y, ix, iy) => (iy < 4 ? light : (ix + iy) % 3 === 0 ? dark : mix(light, dark, iy / 16)));
  return img;
}

module.exports = {
  encodePng, strip,
  helpers: { hex, canvas, get, put, mix, paint, diag, outline, glow, noise, rect, skin, horn },
  weapons: {
    agni_talwar: { frames: [0, 1, 2, 3].map(agniTalwar), frametime: 3 },
    trishul: { frames: [trishul()] },
    vajra: { frames: [0, 1, 2, 3].map(vajra), frametime: 2 },
    sudarshan_chakra: { frames: [0, 1, 2, 3].map(sudarshanChakra), frametime: 1 },
    hanuman_gada: { frames: [hanumanGada()] },
    brahmastra: { frames: [brahmastra(false)] },
    brahmastra_pulling: { frames: [brahmastra(true)] },
    yamraj_scythe: { frames: [yamrajScythe()] },
    kaal_bhairav: { frames: [kaalBhairav()] },
    asura_shard: { frames: [asuraShard()] },
  },
  heads: ['rakshas', 'pishach', 'bhoot', 'chudail', 'daanav', 'naag'].reduce((o, n) => { o[n] = headSet(n); return o; }, {}),
  horns: { ivory: horn(hex('#f5f0dc'), hex('#c9b98d')), gold: horn(hex('#fde68a'), hex('#b45309')) },
};
