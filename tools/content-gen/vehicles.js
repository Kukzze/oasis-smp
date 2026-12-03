// Gamer's Oasis vehicles: about a hundred craftable, animated vehicles built from vehicledata.js.
// Writes only vehicle-owned paths: dp recipe/vehicles, advancement/vehicles, function/give/vehicles and
// function/give/<vehicle id>; rp assets/voidsmp/{items,models/item,textures/item}/vehicles. Also writes the plugin
// type table (_dev/vehicles/src/main/resources/types.json), custom/vehicles-meta.json and 64px icons in
// custom/vehicle-icons for the website.
// Every vehicle is a cuboid model rendered by an item_display. The plugin flips custom_model_data flag 0 while the
// vehicle moves, which swaps in a child model whose wheel, rotor, propeller, thruster and light textures are
// animated through .mcmeta, so all animation runs on the client. Usage: node vehicles.js
'use strict';
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');
const A = require('./v5art.js');
const D = require('./vehicledata.js');

const ROOT = path.resolve(__dirname, '..');
const DP = path.join(ROOT, 'dp');
const RP = path.join(ROOT, 'rp');
const NS = 'voidsmp';
const DD = path.join(DP, 'data', NS);
const RA = path.join(RP, 'assets', NS);
const PLUGIN_RES = path.resolve(ROOT, '..', '..', '_dev', 'vehicles', 'src', 'main', 'resources');
const ICONS = path.join(ROOT, 'vehicle-icons');
const CLIENT = path.resolve(ROOT, '..', 'rp-work', 'client.jar');
const { I } = D;

function write(file, content) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, content);
}
const json = (file, obj) => write(file, JSON.stringify(obj, null, 2) + '\n');
const fn = (name, lines) => write(path.join(DD, 'function', name + '.mcfunction'), lines.join('\n') + '\n');
const text = (t, color, extra = {}) => ({ text: t, color, italic: false, ...extra });
const itemString = (base, comps) => `minecraft:${base}[${Object.entries(comps).map(([k, v]) => (k.startsWith('!') ? k : `${k}=${JSON.stringify(v)}`)).join(',')}]`;
const r3 = (n) => Math.round(n * 1000) / 1000;

// ------------------------------------------------------------------ clean owned outputs
const MANIFEST = path.join(ROOT, 'vehicles-manifest.json');
if (fs.existsSync(MANIFEST)) {
  for (const id of JSON.parse(fs.readFileSync(MANIFEST, 'utf8')).ids) fs.rmSync(path.join(DD, 'function', 'give', id + '.mcfunction'), { force: true });
}
for (const p of ['recipe/vehicles', 'advancement/vehicles', 'function/give/vehicles']) fs.rmSync(path.join(DD, p), { recursive: true, force: true });
for (const p of ['items/vehicles', 'models/item/vehicles', 'textures/item/vehicles']) fs.rmSync(path.join(RA, p), { recursive: true, force: true });
fs.rmSync(ICONS, { recursive: true, force: true });

// ------------------------------------------------------------------ client jar (item ids for validation)
const jarHas = (() => {
  const buf = fs.readFileSync(CLIENT);
  let eocd = buf.length - 22;
  while (buf.readUInt32LE(eocd) !== 0x06054b50) eocd--;
  const count = buf.readUInt16LE(eocd + 10);
  let off = buf.readUInt32LE(eocd + 16);
  const names = new Set();
  for (let i = 0; i < count; i++) {
    const nlen = buf.readUInt16LE(off + 28);
    names.add(buf.toString('utf8', off + 46, off + 46 + nlen));
    off += 46 + nlen + buf.readUInt16LE(off + 30) + buf.readUInt16LE(off + 32);
  }
  return (name) => names.has(name);
})();
const itemExists = (id) => jarHas(`assets/minecraft/items/${id.replace('minecraft:', '')}.json`);
void zlib;

// ------------------------------------------------------------------ colours and textures
const { canvas, put, get, hex } = A;
const mix = (a, b, t) => [0, 1, 2, 3].map((i) => Math.round(a[i] + (b[i] - a[i]) * t));
const WHITE = hex('#ffffff');
const BLACK = hex('#000000');
const HUES = { cyan: '#22d3ee', purple: '#a855f7', green: '#22c55e', gold: '#facc15', orange: '#f97316', red: '#ef4444', magenta: '#e879f9', white: '#e0f2fe' };
const fill = (img, x0, y0, w, h, c) => { for (let y = y0; y < y0 + h; y++) for (let x = x0; x < x0 + w; x++) put(img, x, y, c); };
const rng = (seed) => { let s = seed >>> 0 || 1; return () => { s = (s * 1664525 + 1013904223) >>> 0; return s / 4294967296; }; };
const hashStr = (s) => { let h = 2166136261; for (const ch of s) h = Math.imul(h ^ ch.charCodeAt(0), 16777619); return h >>> 0; };

// palette cells: 32 cells of 4x4 px in the top half of a 32x32 texture, a 32x16 decal in the bottom half
const CELLS = 'BbdAaGgTRMmSHLWOCcKXPYNQEFUZVIJD';
const PATTERNED = new Set('PYNQVZ'.split(''));
function paletteOf(V) {
  const body = hex(V.body); const acc = hex(V.accent);
  const hue = hex(HUES[(V.v && (V.v.glow || V.v.hue)) || 'cyan']);
  return {
    B: body, b: mix(body, WHITE, 0.3), d: mix(body, BLACK, 0.35), A: acc, a: mix(acc, BLACK, 0.3),
    G: [150, 205, 228, 150], g: [40, 55, 70, 225], T: hex('#1c1c1e'), R: hex('#c0c6cc'), M: hex('#8b9299'), m: hex('#3d4248'),
    S: mix(acc, BLACK, 0.55), H: hex('#fff6d5'), L: hex('#e11d48'), W: hex('#8b5a2b'), O: hex('#d4a017'), C: mix(acc, WHITE, 0.1),
    c: mix(body, WHITE, 0.5), K: hex('#151515'), X: hex('#f2f2f2'), E: hue, F: hex('#ff8a1f'), U: hex('#26282b'), I: hex('#f59e0b'),
    J: mix(acc, WHITE, 0.25), D: mix(acc, BLACK, 0.5), Z: hex('#e9eef2'),
  };
}
function paintCell(img, key, col, row, P) {
  const x0 = col * 4; const y0 = row * 4;
  if (!PATTERNED.has(key)) { fill(img, x0, y0, 4, 4, P[key]); return; }
  if (key === 'P') { fill(img, x0, y0, 4, 4, P.B); fill(img, x0, y0 + 1, 4, 2, P.A); } // stripe
  if (key === 'Y') { fill(img, x0, y0, 4, 4, P.K); for (let y = 0; y < 4; y += 2) fill(img, x0, y0 + y, 4, 1, P.M); } // grille
  if (key === 'N') { fill(img, x0, y0, 4, 4, P.B); fill(img, x0, y0, 4, 1, P.d); } // panel
  if (key === 'Q') { fill(img, x0, y0, 4, 4, P.X); put(img, x0 + 1, y0 + 1, P.K); put(img, x0 + 2, y0 + 2, P.K); } // plate
  if (key === 'V') { fill(img, x0, y0, 4, 4, P.m); for (let x = 0; x < 4; x += 2) fill(img, x0 + x, y0, 1, 4, P.K); } // vent
  if (key === 'Z') { fill(img, x0, y0, 4, 4, P.Z); fill(img, x0, y0, 2, 1, WHITE); } // chrome
}
// decals: livery, truck art, carpet weave, carvings, feathers
function decal(img, V, P) {
  const R = rng(hashStr(V.id));
  const o = V.v || {};
  const kind = V.decal;
  const at = (x, y, c) => put(img, x, 16 + y, c);
  const box = (x, y, w, h, c) => { for (let j = y; j < y + h; j++) for (let i = x; i < x + w; i++) at(i, j, c); };
  if (kind === 'carpet') {
    box(0, 0, 32, 16, P.B);
    box(0, 0, 32, 2, P.A); box(0, 14, 32, 2, P.A); box(0, 0, 2, 16, P.A); box(30, 0, 2, 16, P.A);
    for (let x = 3; x < 29; x += 3) { at(x, 3, P.O); at(x, 12, P.O); }
    for (let y = 4; y < 12; y++) for (let x = 4; x < 28; x++) {
      const dx = Math.abs(x - 15.5) / 10; const dy = Math.abs(y - 7.5) / 4;
      if (dx + dy < 0.55) at(x, y, (dx + dy) < 0.3 ? P.O : P.A);
      else if (dx + dy < 0.62) at(x, y, P.X);
    }
    for (const [cx, cy] of [[5, 5], [26, 5], [5, 10], [26, 10]]) { at(cx, cy, P.O); at(cx + 1, cy, P.A); at(cx, cy + 1, P.A); }
    return;
  }
  if (kind === 'truckart') {
    const colors = ['#ef4444', '#facc15', '#22c55e', '#3b82f6', '#ec4899', '#f97316', '#a855f7'].map((h) => hex(h));
    box(0, 0, 32, 16, P.B);
    box(0, 0, 32, 2, colors[1]); box(0, 14, 32, 2, colors[2]);
    for (let x = 0; x < 32; x += 4) { at(x + 1, 0, colors[0]); at(x + 2, 15, colors[3]); }
    for (let i = 0; i < 4; i++) {
      const cx = 4 + i * 8; const c = colors[(i * 2 + 1) % colors.length];
      for (let y = 3; y < 13; y++) for (let x = cx - 3; x <= cx + 3; x++) {
        const d = Math.hypot(x - cx, y - 7.5);
        if (d < 3.6) at(x, y, d < 1.4 ? colors[1] : c);
        else if (Math.abs(x - cx) + Math.abs(y - 7.5) < 6 && (x + y) % 2 === 0) at(x, y, colors[(i + 4) % colors.length]);
      }
    }
    return;
  }
  if (kind === 'carving' || kind === 'feather' || kind === 'peacock') {
    const base = kind === 'carving' ? P.O : P.B;
    box(0, 0, 32, 16, base);
    for (let x = 0; x < 32; x++) for (let y = 0; y < 16; y++) {
      if (kind === 'carving') {
        const ax = x % 8; const arch = Math.hypot(ax - 3.5, y - 9) ;
        if (arch > 3 && arch < 4.2 && y <= 9) at(x, y, P.A);
        if (y === 1 || y === 14) at(x, y, x % 2 ? P.A : P.d);
        if (ax === 3 && y === 6) at(x, y, P.J);
      } else if (kind === 'feather') {
        if ((x + y * 2) % 6 === 0) at(x, y, P.A);
        if (y > 12) at(x, y, P.d);
      } else {
        const cx = (Math.floor(x / 8) * 8) + 4; const cy = (Math.floor(y / 8) * 8) + 4;
        const d = Math.hypot(x - cx, (y - cy) * 1.3);
        if (d < 1.3) at(x, y, hex('#1e3a8a')); else if (d < 2.4) at(x, y, hex('#06b6d4')); else if (d < 3.4) at(x, y, P.O);
        else if ((x + y) % 3 === 0) at(x, y, P.A);
      }
    }
    return;
  }
  // livery for cars and most machines
  box(0, 0, 32, 16, P.B);
  box(0, 0, 32, 1, P.b);
  if (o.camo) for (let i = 0; i < 26; i++) { const x = Math.floor(R() * 30); const y = Math.floor(R() * 14); box(x, y, 2 + Math.floor(R() * 3), 2, R() < 0.5 ? P.d : P.A); }
  if (o.spots) for (let i = 0; i < 18; i++) { const x = Math.floor(R() * 31); const y = Math.floor(R() * 15); box(x, y, 2, 1 + (i % 2), P.K); }
  if (o.flames) for (let x = 0; x < 20; x++) { const h = Math.round(4 + 3 * Math.sin(x * 1.3) + (x < 12 ? 2 : 0)); for (let y = 15 - h; y < 16; y++) at(x, y, y > 13 - h / 2 ? hex('#facc15') : P.A); }
  if (o.stripe || V.arch === 'car' || V.arch === 'hover' || V.arch === 'skycar') box(0, 7, 32, 2, P.A);
  if (o.taxi) for (let x = 0; x < 32; x += 2) { at(x, 7, P.K); at(x + 1, 8, P.K); }
  if (['car', 'sport', 'jeep', 'skycar'].includes(V.arch)) { box(15, 1, 1, 14, P.d); box(12, 5, 2, 1, P.M); box(27, 5, 2, 1, P.M); }
  box(0, 15, 32, 1, P.d);
}
function staticTexture(V) {
  const P = paletteOf(V);
  const img = canvas(32, 32);
  [...CELLS].forEach((k, i) => paintCell(img, k, i % 8, Math.floor(i / 8), P));
  decal(img, V, P);
  return img;
}
const cellUv = (key) => {
  const i = CELLS.indexOf(key);
  if (i < 0) throw new Error('unknown palette cell ' + key);
  const c = (i % 8) * 2; const r = Math.floor(i / 8) * 2;
  return PATTERNED.has(key) ? [c, r, c + 2, r + 2] : [c + 0.5, r + 0.5, c + 1.5, r + 1.5];
};

// ------------------------------------------------------------------ shared animated textures
const FX = {}; // name -> { frames: [img], frametime, interpolate }
function circle(img, cx, cy, r, c) { for (let y = 0; y < img.h; y++) for (let x = 0; x < img.w; x++) if (Math.hypot(x + 0.5 - cx, y + 0.5 - cy) <= r) put(img, x, y, c); }
function blade(img, cx, cy, ang, len, w, c) {
  const ca = Math.cos(ang); const sa = Math.sin(ang);
  for (let y = 0; y < img.h; y++) for (let x = 0; x < img.w; x++) {
    const dx = x + 0.5 - cx; const dy = y + 0.5 - cy;
    const along = dx * ca + dy * sa; const across = -dx * sa + dy * ca;
    if (along >= 0 && along <= len && Math.abs(across) <= w / 2) put(img, x, y, c);
  }
}
function wheelFrame(f) {
  const img = canvas(16, 16);
  circle(img, 8, 8, 8, hex('#1b1b1d'));
  circle(img, 8, 8, 5.6, hex('#b8bec4'));
  circle(img, 8, 8, 4.6, hex('#8d949b'));
  for (let k = 0; k < 4; k++) blade(img, 8, 8, (f * Math.PI) / 16 + (k * Math.PI) / 2, 5, 1.5, hex('#d4d9de'));
  circle(img, 8, 8, 1.6, hex('#2a2d31'));
  const a = (f * Math.PI) / 16; put(img, Math.round(8 + Math.cos(a) * 6.8 - 0.5), Math.round(8 + Math.sin(a) * 6.8 - 0.5), hex('#5b5f66'));
  return img;
}
FX.wheel = { frames: [0, 1, 2, 3, 4, 5, 6, 7].map(wheelFrame), frametime: 1 };
FX.wheel_still = { frames: [wheelFrame(0)] };
function treadFrame(f, track) {
  const img = canvas(16, 16);
  for (let y = 0; y < 16; y++) {
    const band = (y + f) % 4;
    for (let x = 0; x < 16; x++) {
      if (track) put(img, x, y, band === 0 ? hex('#2a2a2a') : band === 3 ? hex('#3b3b3b') : hex('#555555'));
      else put(img, x, y, band === 0 ? hex('#0f0f10') : hex('#232325'));
    }
    if (track && band === 1) { put(img, 3, y, hex('#9ca3af')); put(img, 12, y, hex('#9ca3af')); }
  }
  return img;
}
FX.tread = { frames: [0, 1, 2, 3].map((f) => treadFrame(f, false)), frametime: 1 };
FX.tread_still = { frames: [treadFrame(0, false)] };
FX.track = { frames: [0, 1, 2, 3].map((f) => treadFrame(f, true)), frametime: 1 };
FX.track_still = { frames: [treadFrame(0, true)] };
function rotorFrame(f, blades, blur) {
  const img = canvas(32, 32);
  if (blur) circle(img, 16, 16, 15.5, [70, 74, 80, 46]);
  const step = (Math.PI * 2) / blades;
  const turn = blur ? (f * step) / 8 : 0;
  for (let k = 0; k < blades; k++) {
    if (blur) blade(img, 16, 16, turn + k * step - 0.28, 15.5, 2.6, [40, 42, 46, 110]);
    blade(img, 16, 16, turn + k * step, 15.5, 2.4, hex('#1f2124'));
  }
  circle(img, 16, 16, 2.2, hex('#55595f'));
  return img;
}
FX.rotor = { frames: [0, 1, 2, 3, 4, 5, 6, 7].map((f) => rotorFrame(f, 2, true)), frametime: 1 };
FX.rotor_still = { frames: [rotorFrame(0, 2, false)] };
FX.prop = { frames: [0, 1, 2, 3, 4, 5, 6, 7].map((f) => rotorFrame(f, 3, true)), frametime: 1 };
FX.prop_still = { frames: [rotorFrame(0, 3, false)] };
for (const [name, h] of Object.entries(HUES)) {
  const c = hex(h);
  FX[`thruster_${name}`] = {
    frames: [0, 1, 2, 3].map((f) => {
      const img = canvas(16, 16);
      const R = 7 + (f % 2) * 0.8 - (f === 3 ? 0.6 : 0);
      for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
        const d = Math.hypot(x + 0.5 - 8, y + 0.5 - 8);
        if (d <= R) put(img, x, y, d < 2.6 ? WHITE : mix(c, WHITE, Math.max(0, 0.7 - d / R)));
        else put(img, x, y, hex('#2a2a2e'));
      }
      return img;
    }),
    frametime: 2, interpolate: true,
  };
  FX[`thruster_${name}_still`] = { frames: [(() => { const img = canvas(16, 16); fill(img, 0, 0, 16, 16, hex('#2a2a2e')); circle(img, 8, 8, 5, mix(c, BLACK, 0.6)); return img; })()] };
  FX[`glow_${name}`] = {
    frames: [0, 1, 2, 3, 4, 5, 6, 7].map((f) => {
      const img = canvas(16, 16);
      for (let x = 0; x < 16; x++) {
        const t = (Math.cos(((x / 16) * 2 - f / 8) * Math.PI * 2) + 1) / 2;
        for (let y = 0; y < 16; y++) put(img, x, y, mix(mix(c, BLACK, 0.25), WHITE, t * 0.6));
      }
      return img;
    }),
    frametime: 2, interpolate: true,
  };
  FX[`glow_${name}_still`] = { frames: [(() => { const img = canvas(16, 16); fill(img, 0, 0, 16, 16, mix(c, BLACK, 0.45)); return img; })()] };
}
FX.beacon = { frames: [0, 1, 2, 3].map((f) => { const img = canvas(16, 16); fill(img, 0, 0, 16, 16, f === 0 ? hex('#ff3b3b') : f === 2 ? hex('#3b82f6') : hex('#3a1414')); return img; }), frametime: 4 };
FX.beacon_still = { frames: [(() => { const img = canvas(16, 16); fill(img, 0, 0, 16, 16, hex('#3a1414')); return img; })()] };
FX.disco = { frames: ['#e879f9', '#22d3ee', '#facc15', '#22c55e', '#f97316', '#3b82f6'].map((h) => { const img = canvas(16, 16); fill(img, 0, 0, 16, 16, hex(h)); for (let i = 0; i < 16; i += 4) fill(img, i, 0, 2, 16, mix(hex(h), WHITE, 0.4)); return img; }), frametime: 3 };
FX.disco_still = { frames: [(() => { const img = canvas(16, 16); fill(img, 0, 0, 16, 16, hex('#4c1d95')); return img; })()] };
FX.flame = {
  frames: [0, 1, 2, 3].map((f) => {
    const img = canvas(16, 16); const R = rng(f * 977 + 3);
    for (let x = 0; x < 16; x++) {
      const h = 9 + Math.floor(R() * 6) - Math.abs(x - 7.5) * 0.7;
      for (let y = 15; y > 15 - h; y--) { const t = (15 - y) / h; put(img, x, y, t < 0.35 ? hex('#fff3b0') : t < 0.7 ? hex('#ffb020') : [239, 68, 22, 220]); }
    }
    return img;
  }),
  frametime: 2,
};
FX.flame_still = { frames: [(() => { const img = canvas(16, 16); for (let x = 3; x < 13; x++) for (let y = 12; y < 16; y++) put(img, x, y, [120, 40, 20, 200]); return img; })()] };
FX.magic = {
  frames: [0, 1, 2, 3, 4, 5, 6, 7].map((f) => {
    const img = canvas(16, 16); const R = rng(91);
    for (let i = 0; i < 14; i++) {
      const x = Math.floor(R() * 16); const y = Math.floor(R() * 16); const ph = R() * 8;
      const t = (Math.cos(((f - ph) / 8) * Math.PI * 2) + 1) / 2;
      if (t > 0.3) { put(img, x, y, [255, 240, 190, Math.round(255 * t)]); if (t > 0.8) { put(img, x + 1, y, [255, 220, 120, 160]); put(img, x, y + 1, [255, 220, 120, 160]); } }
    }
    return img;
  }),
  frametime: 2,
};
FX.magic_still = { frames: [canvas(16, 16)] };

// ------------------------------------------------------------------ model builder (design units: 16 = 1 block)
// vehicle space: x to the right of the driver, y up from the ground, z towards the back (the front is -z)
const ALL = ['north', 'south', 'east', 'west', 'up', 'down'];
const FX_VARS = { '#w': 'w', '#t': 't', '#k': 'k', '#r': 'r', '#p': 'p', '#x': 'x', '#g': 'g', '#f': 'f', '#m': 'm', '#l': 'l' };
const EMISSIVE = new Set(['H', 'L', 'E', 'I', '#x', '#g', '#f', '#l', '#m']);
class Builder {
  constructor() { this.els = []; this.seats = []; this.uses = new Set(); }
  face(spec) {
    if (spec === null || spec === undefined) return null;
    let key = spec; let uv = null;
    if (typeof spec === 'object') { key = spec.k; uv = spec.uv; }
    if (key.startsWith('#')) { this.uses.add(key); return { texture: '#' + FX_VARS[key], uv: uv || [0, 0, 16, 16], key }; }
    if (key.startsWith('@')) return { texture: '#s', uv: uv || [0, 8, 16, 16], key };
    return { texture: '#s', uv: uv || cellUv(key), key };
  }
  box(x0, y0, z0, x1, y1, z1, tex, o = {}) {
    const faces = {};
    let emit = 0;
    for (const dir of o.only || ALL) {
      const spec = typeof tex === 'string' || (tex && tex.k) ? tex : (tex[dir] !== undefined ? tex[dir] : tex.all);
      const f = this.face(spec);
      if (!f) continue;
      faces[dir] = f;
      if (EMISSIVE.has(f.key)) emit = 15;
    }
    if (!Object.keys(faces).length) return this;
    this.els.push({ from: [Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1)], to: [Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1)], faces, emit: o.emit !== undefined ? o.emit : emit });
    return this;
  }
  // mirrored pair across x = 0 (x0..x1 given on the +x side)
  m(x0, y0, z0, x1, y1, z1, tex, o = {}) { this.box(x0, y0, z0, x1, y1, z1, tex, o); return this.box(-x1, y0, z0, -x0, y1, z1, tex, o); }
  // a wheel turning around the x axis: two crossed boxes give an octagonal outline
  wheel(cx, cy, cz, r, w) {
    const k = 0.62;
    const tall = { k: '#w', uv: [8 - 8 * k, 0, 8 + 8 * k, 16] }; const long = { k: '#w', uv: [0, 8 - 8 * k, 16, 8 + 8 * k] };
    this.box(cx - w / 2, cy - r, cz - r * k, cx + w / 2, cy + r, cz + r * k, { east: tall, west: tall, all: '#t' });
    return this.box(cx - w / 2 + 0.02, cy - r * k, cz - r, cx + w / 2 - 0.02, cy + r * k, cz + r, { east: long, west: long, all: '#t' });
  }
  // a wheel turning around the z axis (spare tyres, chariot wheels seen from behind)
  wheelZ(cx, cy, cz, r, w) {
    const k = 0.62;
    const tall = { k: '#w', uv: [8 - 8 * k, 0, 8 + 8 * k, 16] }; const long = { k: '#w', uv: [0, 8 - 8 * k, 16, 8 + 8 * k] };
    this.box(cx - r * k, cy - r, cz - w / 2, cx + r * k, cy + r, cz + w / 2, { north: tall, south: tall, all: '#t' });
    return this.box(cx - r, cy - r * k, cz - w / 2 + 0.02, cx + r, cy + r * k, cz + w / 2 - 0.02, { north: long, south: long, all: '#t' });
  }
  rotor(cx, y, cz, R, tex = '#r') { return this.box(cx - R, y, cz - R, cx + R, y, cz + R, tex, { only: ['up', 'down'] }); }
  propZ(cx, cy, z, R, tex = '#p') { return this.box(cx - R, cy - R, z, cx + R, cy + R, z, tex, { only: ['north', 'south'] }); }
  propX(x, cy, cz, R, tex = '#r') { return this.box(x, cy - R, cz - R, x, cy + R, cz + R, tex, { only: ['east', 'west'] }); }
  seat(x, y, z) { this.seats.push([x, y, z]); return this; }
}

// ------------------------------------------------------------------ archetype builders
const B4 = (side) => ({ all: 'B', east: side, west: side, down: 'U' });
const BUILD = {};
BUILD.car = (b, V) => {
  const o = V.v || {};
  const L = o.short ? 48 : o.long ? 64 : 58; const W = 28; const cl = 4; const r = 5.5;
  const top = cl + 9;
  b.box(-W / 2, cl, -L / 2, W / 2, top, L / 2, B4('@D'));
  b.box(-W / 2, cl, -L / 2 - 1.2, W / 2, cl + 3, -L / 2, 'm').box(-W / 2, cl, L / 2, W / 2, cl + 3, L / 2 + 1.2, 'm');
  b.m(W / 2 - 7, cl + 5, -L / 2 - 0.4, W / 2 - 2, cl + 8, -L / 2, 'H');
  b.box(-5, cl + 4, -L / 2 - 0.3, 5, cl + 8, -L / 2, 'Y');
  b.m(W / 2 - 6, cl + 5, L / 2, W / 2 - 2, cl + 8, L / 2 + 0.4, 'L');
  b.box(-3, cl + 0.6, -L / 2 - 1.5, 3, cl + 2.4, -L / 2 - 1.2, 'Q');
  const style = o.style || 'sedan';
  const [z0, z1, ch] = { sedan: [-L / 2 + 18, L / 2 - 12, 14], hatch: [-L / 2 + 16, L / 2 - 3, 14], estate: [-L / 2 + 16, L / 2 - 2, 14], coupe: [-L / 2 + 19, L / 2 - 13, 13], van: [-L / 2 + 8, L / 2 - 1, 16] }[style];
  const cx = W / 2 - 2;
  b.box(-cx, top, z0, cx, top + ch, z1, { all: 'G', up: 'B', down: 'B' });
  b.box(-cx + 0.5, top + ch, z0 + 1, cx - 0.5, top + ch + 1, z1 - 1, 'B');
  for (const z of [z0, (z0 + z1) / 2 - 0.6, z1 - 1.2]) b.m(cx - 1, top, z, cx + 0.05, top + ch, z + 1.2, 'B');
  b.m(cx, top + 2, z0 + 1, cx + 2, top + 4, z0 + 2.5, 'B');
  if (o.stripe) { b.box(-2.5, top, -L / 2, 2.5, top + 0.15, z0, 'A'); b.box(-2.5, top + ch + 1, z0 + 1, 2.5, top + ch + 1.15, z1 - 1, 'A'); }
  if (o.chrome) b.m(W / 2, cl + 3, -L / 2 + 3, W / 2 + 0.2, cl + 4, L / 2 - 3, 'Z');
  if (o.rack) {
    b.m(cx - 2, top + ch + 1, z0 + 2, cx - 1, top + ch + 2.5, z1 - 2, 'm');
    b.box(-cx + 2, top + ch + 1, z0 + 6, cx - 3, top + ch + 6, z0 + 16, 'W').box(-cx + 4, top + ch + 1, z0 + 17, cx - 5, top + ch + 4, z1 - 3, 'C');
  }
  b.box(W / 2 - 6, cl + 0.5, L / 2 + 1.2, W / 2 - 4, cl + 2, L / 2 + 2.6, 'm');
  for (const z of [-L / 2 + 10, L / 2 - 10]) for (const sx of [-1, 1]) b.wheel(sx * (W / 2 - 1.5), r, z, r, 4);
  b.seat(6, 5, z0 + 9).seat(-6, 5, z0 + 9);
  if (z1 - z0 > 30) b.seat(6, 5, z0 + 21).seat(-6, 5, z0 + 21);
};
BUILD.sport = (b, V) => {
  const o = V.v || {};
  const L = 60; const W = 30; const cl = 2.5; const r = 5.5; const top = cl + 7;
  b.box(-W / 2, cl, -L / 2, W / 2, top, L / 2, B4('@D'));
  b.box(-W / 2 + 2, cl, -L / 2 - 2.5, W / 2 - 2, cl + 4.5, -L / 2, 'B');
  b.box(-W / 2 + 1, cl - 0.5, -L / 2 - 3, W / 2 - 1, cl, -L / 2 + 3, 'K');
  b.box(-4, top, -L / 2 + 5, 4, top + 0.2, -L / 2 + 14, 'V');
  b.m(W / 2 - 9, cl + 4, -L / 2 - 0.3, W / 2 - 3, cl + 6, -L / 2, 'H');
  b.box(-W / 2 + 2, cl + 4, L / 2, W / 2 - 2, cl + 5.5, L / 2 + 0.3, 'L');
  const z0 = -L / 2 + 25;
  b.box(-W / 2 + 2, top, z0, W / 2 - 2, top + 6, z0 + 1, { all: 'K', north: 'G', south: 'G' });
  b.m(3, top, z0 + 11, 11, top + 7, z0 + 13, 'S');
  b.box(-W / 2 + 1, top, z0 + 1, -W / 2 + 2, top + 1.5, z0 + 16, 'K').box(W / 2 - 2, top, z0 + 1, W / 2 - 1, top + 1.5, z0 + 16, 'K');
  if (!o.open) { b.m(4, top, z0 + 15, 5, top + 9, z0 + 16, 'K'); b.box(-5, top + 8, z0 + 15, 5, top + 9, z0 + 16, 'K'); }
  if (o.stripe) b.box(-3, top, -L / 2, 3, top + 0.15, z0, 'A').box(-3, top, z0 + 16, 3, top + 0.15, L / 2, 'A');
  if (o.wing) { b.m(W / 2 - 7, top, L / 2 - 5, W / 2 - 6, top + 5, L / 2 - 3.5, 'K'); b.box(-W / 2 + 1, top + 5, L / 2 - 7, W / 2 - 1, top + 6, L / 2 - 1, 'A'); }
  if (o.glow || o.electric) b.m(W / 2 - 0.6, cl - 0.8, -L / 2 + 6, W / 2, cl, L / 2 - 6, '#g');
  if (!o.electric) b.m(4, cl + 1, L / 2, 7, cl + 3, L / 2 + 1.5, 'm');
  for (const z of [-L / 2 + 11, L / 2 - 11]) for (const sx of [-1, 1]) b.wheel(sx * (W / 2 - 2), r, z, r, 5);
  b.seat(7, 3, z0 + 9).seat(-7, 3, z0 + 9);
};
BUILD.jeep = (b, V) => {
  const o = V.v || {};
  const L = 54; const W = 30; const cl = 8; const r = 8; const top = cl + 10;
  b.box(-W / 2, cl, -L / 2, W / 2, top, L / 2, B4('@D'));
  b.box(-W / 2 - 1, cl - 1, -L / 2 + 3, W / 2 + 1, cl + 1, L / 2 - 3, 'm');
  b.box(-W / 2 + 1, cl, -L / 2 - 2, W / 2 - 1, cl + 3, -L / 2, 'K');
  b.box(-8, cl + 3, -L / 2 - 0.3, 8, cl + 9, -L / 2, 'Y');
  b.m(9, cl + 4, -L / 2 - 0.5, 13, cl + 8, -L / 2, 'H');
  b.m(W / 2 - 5, cl + 4, L / 2, W / 2 - 1, cl + 7, L / 2 + 0.4, 'L');
  const z0 = -L / 2 + 18;
  b.box(-W / 2 + 1, top, z0, W / 2 - 1, top + 9, z0 + 1, { all: 'K', north: 'G', south: 'G' });
  const roofY = top + 15;
  if (o.open) {
    b.m(3, top, z0 + 9, 11, top + 6, z0 + 11, 'S').m(3, top, z0 + 21, 11, top + 6, z0 + 23, 'S');
  } else {
    b.box(-W / 2 + 1, top, z0 + 1, W / 2 - 1, roofY, L / 2 - 1, { all: 'G', up: 'B', down: 'B' });
    b.box(-W / 2 + 0.5, roofY, z0, W / 2 - 0.5, roofY + 1, L / 2 - 0.5, 'B');
  }
  if (o.cage || o.open) {
    for (const z of [z0, L / 2 - 2]) b.m(W / 2 - 2, top, z, W / 2 - 1, roofY, z + 1, 'K');
    b.m(W / 2 - 2, roofY - 1, z0, W / 2 - 1, roofY, L / 2 - 1, 'K');
    b.box(-W / 2 + 1, roofY - 1, z0, W / 2 - 1, roofY, z0 + 1, 'K').box(-W / 2 + 1, roofY - 1, L / 2 - 2, W / 2 - 1, roofY, L / 2 - 1, 'K');
  }
  if (o.lightbar) b.box(-W / 2 + 3, roofY + (o.open ? 0 : 1), z0 + 1, W / 2 - 3, roofY + 2.5, z0 + 3, { all: 'K', north: 'H' });
  if (o.snorkel) b.box(W / 2, cl + 6, z0 - 3, W / 2 + 2, roofY + 2, z0 - 1, 'K');
  if (o.spare) b.wheelZ(0, cl + 9, L / 2 + 2, 7, 4);
  for (const z of [-L / 2 + 10, L / 2 - 10]) for (const sx of [-1, 1]) b.wheel(sx * (W / 2 - 1), r, z, r, 6);
  b.seat(7, 10, z0 + 10).seat(-7, 10, z0 + 10).seat(7, 10, z0 + 22).seat(-7, 10, z0 + 22);
};
BUILD.truck = (b, V) => {
  const o = V.v || {};
  const L = 88; const W = 36; const cl = 6; const r = 7.5;
  const cabEnd = -L / 2 + 22; const cabTop = cl + 34;
  b.box(-W / 2, cl, -L / 2, W / 2, cabTop, cabEnd, { all: 'B', east: 'B', west: 'B', down: 'U' });
  b.box(-W / 2 + 2, cl + 18, -L / 2 - 0.2, W / 2 - 2, cl + 31, -L / 2, 'G');
  b.m(W / 2, cl + 18, -L / 2 + 3, W / 2 + 0.2, cl + 30, -L / 2 + 14, 'G');
  b.box(-W / 2, cl, -L / 2 - 2, W / 2, cl + 4, -L / 2, 'm');
  b.box(-9, cl + 5, -L / 2 - 0.3, 9, cl + 14, -L / 2, 'Y');
  b.m(11, cl + 6, -L / 2 - 0.5, 16, cl + 10, -L / 2, 'H');
  for (const x of [-12, -6, 0, 6, 12]) b.box(x - 1, cabTop, -L / 2 + 1, x + 1, cabTop + 1, -L / 2 + 3, 'I');
  b.box(-W / 2 + 4, cl, cabEnd, W / 2 - 4, cl + 4, L / 2, 'm');
  b.m(W / 2 - 4, cl + 5, L / 2, W / 2 - 1, cl + 8, L / 2 + 0.4, 'L');
  b.box(W / 2 - 3, cl + 4, cabEnd - 4, W / 2 - 1, cabTop + 4, cabEnd - 2, 'Z');
  const z0 = cabEnd + 1;
  const cargo = o.cargo || 'box';
  if (cargo === 'crates' || cargo === 'flat') {
    b.box(-W / 2, cl + 4, z0, W / 2, cl + 6, L / 2, 'W');
    if (cargo === 'crates') { b.box(-15, cl + 6, z0 + 2, -1, cl + 18, z0 + 16, 'W').box(1, cl + 6, z0 + 4, 15, cl + 16, z0 + 18, 'C').box(-12, cl + 6, z0 + 22, 12, cl + 20, z0 + 40, 'W').box(-8, cl + 18, z0 + 4, 4, cl + 26, z0 + 14, 'C'); } else { b.box(-W / 2 + 2, cl + 6, z0 + 2, W / 2 - 2, cl + 26, L / 2 - 2, 'C'); for (const z of [z0 + 10, z0 + 30, z0 + 50]) b.box(-W / 2 + 1.5, cl + 6, z, W / 2 - 1.5, cl + 26.5, z + 1, 'K'); }
  } else if (cargo === 'tipper') {
    b.box(-W / 2, cl + 4, z0, W / 2, cl + 6, L / 2, 'A');
    b.m(W / 2 - 2, cl + 6, z0, W / 2, cl + 20, L / 2, 'A').box(-W / 2, cl + 6, z0, W / 2, cl + 22, z0 + 2, 'A').box(-W / 2, cl + 6, L / 2 - 2, W / 2, cl + 18, L / 2, 'A');
    b.box(-W / 2 + 2, cl + 6, z0 + 2, W / 2 - 2, cl + 17, L / 2 - 2, 'W');
  } else if (cargo === 'tank') {
    b.box(-W / 2 + 4, cl + 5, z0 + 1, W / 2 - 4, cl + 31, L / 2 - 1, 'B').box(-W / 2 + 1, cl + 8, z0 + 2, W / 2 - 1, cl + 28, L / 2 - 2, { all: 'B', east: 'P', west: 'P' });
    b.box(-4, cl + 31, z0 + 10, 4, cl + 32, z0 + 18, 'M');
  } else {
    b.box(-W / 2, cl + 4, z0, W / 2, cl + 36, L / 2, { all: 'B', east: cargo === 'art' ? '@D' : 'N', west: cargo === 'art' ? '@D' : 'N', up: 'C', south: 'N', down: 'U' });
    if (cargo !== 'art') for (let z = z0 + 6; z < L / 2 - 2; z += 8) b.m(W / 2, cl + 5, z, W / 2 + 0.4, cl + 35, z + 1, 'b');
    else for (let x = -W / 2 + 2; x < W / 2; x += 4) b.box(x, cl + 1, z0 - 0.5, x + 1, cl + 4, z0, 'O');
  }
  for (const z of [-L / 2 + 11, L / 2 - 22, L / 2 - 8]) for (const sx of [-1, 1]) b.wheel(sx * (W / 2 - 2), r, z, r, 6);
  b.seat(9, 18, -L / 2 + 13).seat(-9, 18, -L / 2 + 13);
};
BUILD.bike = (b, V) => {
  const o = V.v || {};
  const st = o.style || 'standard';
  const k = o.small ? 0.88 : 1;
  const r = (st === 'dirt' ? 8 : 7) * k; const fz = (st === 'chopper' ? -24 : -14) * k; const rz = 14 * k;
  b.wheel(0, r, fz, r, st === 'cruiser' ? 4 : 3).wheel(0, r, rz, r, st === 'cruiser' || st === 'chopper' ? 5 : 3.5);
  b.box(-3, 8, -5, 3, 15, 6, 'M').box(-2.5, 6, -3, 2.5, 8, 5, 'm');
  b.box(-3.5, 15, -7, 3.5, 21, 5, { all: 'B', east: 'P', west: 'P' });
  const seatY = st === 'cruiser' || st === 'chopper' ? 17 : st === 'dirt' ? 21 : 19;
  b.box(-3, seatY, 3, 3, seatY + 2.5, 13, 'S');
  b.box(-2, 13, 10, 2, 16, rz + r - 1, 'B');
  if (st === 'chopper') {
    for (let i = 0; i < 5; i++) b.m(1.5, r + i * 4, fz + i * 2.4, 2.5, r + i * 4 + 4, fz + i * 2.4 + 1.2, 'Z');
    b.box(-9, 32, -14, 9, 33, -13, 'Z').m(8, 26, -14, 9, 33, -13, 'Z');
  } else {
    b.m(1.5, r, fz + 1, 2.5, 25, fz + 3, 'Z');
    b.box(-9, 24, fz + 2, 9, 25, fz + 3, 'K').m(8, 24, fz + 1.5, 10, 25.5, fz + 3.5, 'K');
  }
  b.box(-2.5, 19, fz - 1, 2.5, 23, fz + 1, { all: 'K', north: 'H' });
  b.box(-1.5, 15, rz + r - 1, 1.5, 17, rz + r, { all: 'K', south: 'L' });
  b.box(-2.5 * k, r + 1, fz - r * 0.6, 2.5 * k, r + 2.5, fz + r * 0.6, 'B');
  if (st === 'sport') { b.box(-4, 12, fz + 2, 4, 24, -5, { all: 'B', east: '@D', west: '@D' }).box(-3, 24, fz + 3, 3, 28, fz + 5, 'G'); b.box(-3, 18, 13, 3, 22, 20, 'B'); }
  if (st === 'dirt') { b.box(-2, r + 2, fz - 4, 2, r + 3, fz + 3, 'A').box(-3, 18, fz - 1.5, 3, 24, fz - 0.8, 'X'); }
  if (st === 'touring') { b.m(3.5, 9, 9, 8, 17, 19, 'A').box(-4, 21, 15, 4, 27, 22, 'A').box(-4, 25, fz + 2, 4, 31, fz + 3, 'G'); }
  if (!o.electric) b.box(3, 5, 0, 5, 7, 18, 'Z'); else b.box(-3.2, 9, -4, 3.2, 13, 4, { all: 'X', east: '#g', west: '#g' });
  b.seat(0, seatY - 2, 8);
  if ((V.seats || 1) > 1) b.seat(0, seatY - 1, 15);
};
BUILD.scooter = (b, V) => {
  const o = V.v || {};
  const r = 4.5;
  b.wheel(0, r, -11, r, 3).wheel(0, r, 12, r, 3.5);
  b.box(-4.5, 4, -7, 4.5, 6, 7, 'B');
  b.box(-5, 4, -13, 5, 21, -8, { all: 'B', south: 'b' });
  b.box(-5.5, 6, 5, 5.5, 15, 16, { all: 'B', east: '@D', west: '@D' });
  b.box(-4, 15, 3, 4, 17.5, 15, 'S');
  b.box(-1, 18, -12, 1, 27, -10, 'B').box(-8, 26, -12, 8, 28, -10, 'B').box(-2, 22, -13, 2, 25, -12, { all: 'B', north: 'H' });
  b.box(-2.5, r + 1, -14, 2.5, r + 2.2, -8, 'B');
  b.box(-2, 12, 16, 2, 14, 16.3, 'L');
  if (o.basket) b.box(-4, 17, -17, 4, 22, -13, 'W');
  if (o.box) b.box(-6, 17, 9, 6, 28, 19, { all: 'A', east: 'X', west: 'X' });
  if (o.moped) b.m(4, 7, 0, 6, 8, 2, 'K');
  b.seat(0, 14, 8);
  if ((V.seats || 2) > 1) b.seat(0, 14, 14);
};
BUILD.auto = (b, V) => {
  const o = V.v || {};
  const L = 44; const W = 26; const cl = 3; const r = 5;
  b.wheel(0, r, -L / 2 + 6, r, 3.5);
  for (const sx of [-1, 1]) b.wheel(sx * (W / 2 - 1), r, L / 2 - 8, r, 4);
  b.box(-W / 2 + 1, cl + 2, -L / 2 + 10, W / 2 - 1, cl + 12, L / 2, B4('@D'));
  b.box(-7, cl + 2, -L / 2 + 2, 7, cl + 18, -L / 2 + 10, { all: 'B', north: 'b' });
  b.box(-2, cl + 13, -L / 2 + 1.6, 2, cl + 16, -L / 2 + 2, 'H');
  b.box(-W / 2 + 2, cl + 18, -L / 2 + 9, W / 2 - 2, cl + 28, -L / 2 + 10, 'G');
  b.box(-W / 2, cl + 30, -L / 2 + 7, W / 2, cl + 32, L / 2 + 1, 'C');
  b.box(-W / 2, cl + 12, L / 2, W / 2, cl + 30, L / 2 + 1, { all: 'C', south: 'A' });
  for (const z of [-L / 2 + 8, L / 2 - 1]) b.m(W / 2 - 1, cl + 12, z, W / 2, cl + 30, z + 1, 'K');
  b.m(W / 2 - 1, cl + 12, -L / 2 + 8, W / 2, cl + 18, -L / 2 + 9, 'K');
  b.box(-4, cl + 8, -L / 2 + 12, 4, cl + 11, -L / 2 + 18, 'S');
  b.m(W / 2 - 1.5, cl + 9, L / 2 - 1, W / 2 - 1, cl + 10, L / 2, 'L');
  if (o.cargo) b.box(-W / 2 + 2, cl + 12, L / 2 - 16, W / 2 - 2, cl + 13, L / 2 - 1, 'W');
  else b.box(-W / 2 + 2, cl + 8, L / 2 - 10, W / 2 - 2, cl + 12, L / 2 - 1, 'S').box(-W / 2 + 2, cl + 12, L / 2 - 2, W / 2 - 2, cl + 20, L / 2 - 1, 'S');
  if (o.disco) b.box(-W / 2 - 0.2, cl + 29, -L / 2 + 7, W / 2 + 0.2, cl + 30, L / 2 + 1, { all: '#l', up: 'C', down: 'C' });
  if (o.glow) b.m(W / 2 - 1.2, cl, -L / 2 + 10, W / 2 - 0.8, cl + 2, L / 2 - 2, '#g');
  if (o.electric) b.box(-5, cl + 2, -2, 5, cl + 5, 8, { all: 'X', east: '#g', west: '#g' });
  b.seat(0, 10, -L / 2 + 15);
  if (o.cargo) b.seat(0, 12, L / 2 - 8);
  else b.seat(6, 10, L / 2 - 6).seat(-6, 10, L / 2 - 6);
};
BUILD.tank = (b, V) => {
  const o = V.v || {};
  const L = o.heavy ? 84 : o.light ? 60 : o.short ? 64 : 72; const W = o.heavy ? 52 : o.light ? 40 : 46;
  const tw = 8; const hullTop = o.light ? 16 : 18;
  b.box(-W / 2 + tw, 5, -L / 2, W / 2 - tw, hullTop, L / 2, { all: 'B', east: '@D', west: '@D', down: 'U' });
  b.box(-W / 2 + tw, 7, -L / 2 - 3, W / 2 - tw, hullTop - 2, -L / 2, 'b');
  for (const sx of [-1, 1]) {
    const x0 = sx > 0 ? W / 2 - tw : -W / 2; const x1 = sx > 0 ? W / 2 : -W / 2 + tw;
    b.box(x0, 0, -L / 2 + 2, x1, 12, L / 2 - 2, { all: '#k', north: 'K', south: 'K' });
    b.box(x0 - 0.5, 12, -L / 2, x1 + 0.5, 13, L / 2, 'b');
    const xo = sx > 0 ? x1 + 0.3 : x0 - 0.3;
    for (let z = -L / 2 + 8; z <= L / 2 - 8; z += (L - 16) / 4) b.box(xo - 0.25, 1.5, z - 4, xo + 0.25, 9.5, z + 4, { k: '#w', uv: [0, 0, 16, 16] }, { only: ['east', 'west'] });
  }
  if (o.heavy) b.m(W / 2 - tw - 1, 6, -L / 2 + 6, W / 2 - tw + 1, hullTop - 1, L / 2 - 6, 'A');
  const tz = -4; const tW = o.light ? 9 : 12;
  b.box(-tW, hullTop, tz - 10, tW, hullTop + 10, tz + 14, { all: 'B', up: 'N' });
  b.box(-5, hullTop + 10, tz + 2, 5, hullTop + 12, tz + 10, 'm');
  const bl = o.light ? 20 : 26;
  const barrels = o.triple ? [-5, 0, 5] : [0];
  for (const x of barrels) {
    const len = o.triple ? bl - 6 : bl;
    b.box(x - 1.5, hullTop + 4, tz - 10 - len, x + 1.5, hullTop + 7, tz - 10, 'M');
    b.box(x - 2.2, hullTop + 3.3, tz - 13 - len, x + 2.2, hullTop + 7.7, tz - 10 - len, 'K');
  }
  b.m(W / 2 - tw - 4, 7, L / 2, W / 2 - tw - 1, 10, L / 2 + 0.4, 'L');
  b.seat(0, hullTop + 12, tz + 6);
  b.seat(12, hullTop, L / 2 - 10).seat(-12, hullTop, L / 2 - 10);
};
BUILD.kart = (b, V) => {
  const o = V.v || {};
  const k = o.small ? 0.85 : 1;
  const L = 34 * k; const W = 24 * k; const r = 4.5 * k;
  b.box(-9 * k, 3, -15 * k, 9 * k, 4.5, 15 * k, 'K');
  b.m(5 * k, 3, -8 * k, 10 * k, 8, 8 * k, { all: 'B', east: '@D', west: '@D' });
  b.box(-6 * k, 3, -19 * k, 6 * k, 8, -13 * k, 'B').box(-11 * k, 2.5, -20 * k, 11 * k, 4, -18.5 * k, 'm');
  b.box(-2, 3.8, -20.2 * k, 2, 5.6, -20 * k, 'Q');
  b.box(-4.5, 4.5, 2 * k, 4.5, 8, 9 * k, 'S').box(-4.5, 8, 8 * k, 4.5, 15, 10 * k, 'S');
  b.box(-0.5, 5, -12 * k, 0.5, 12, -10 * k, 'K').box(-4, 11, -11.5 * k, 4, 14, -11 * k, 'K');
  b.box(-5, 4.5, 10 * k, 5, 11, 16 * k, 'M').box(3, 8, 16 * k, 5, 10, 19 * k, 'm');
  if (o.wing) b.m(6, 8, 14 * k, 7, 13, 16 * k, 'K').box(-11 * k, 13, 14 * k, 11 * k, 14, 19 * k, 'A');
  if (o.rocket) b.box(-3, 7, 16 * k, 3, 13, 22 * k, { all: 'M', south: '#x' });
  for (const z of [-11 * k, 11 * k]) for (const sx of [-1, 1]) b.wheel(sx * (W / 2 - 2.5), r, z, r, 5);
  void L;
  b.seat(0, 4, 5 * k);
};
function hull(b, L, W, bow, depth, top, sides, deck) {
  b.box(-W / 2, -depth + 2, -L / 2 + bow, W / 2, top, L / 2, { all: 'B', east: sides, west: sides, up: deck, down: 'U' });
  b.box(-W / 2 + 3, -depth, -L / 2 + bow - 2, W / 2 - 3, -depth + 2, L / 2 - 1, 'U');
  for (let i = 0; i < 4; i++) {
    const w = W * (1 - (i + 1) / 5); const z = -L / 2 + bow * (1 - (i + 1) / 4);
    b.box(-w / 2, -depth + 2 + i * 0.8, z, w / 2, top + (i === 3 ? 1 : 0), z + bow / 4 + 0.01, { all: 'B', up: deck, down: 'U' });
  }
}
BUILD.boat = (b, V) => {
  const o = V.v || {};
  const st = o.style;
  if (st === 'dinghy') {
    hull(b, 40, 20, 10, 5, 4, 'B', 'X');
    b.box(-8, 4, 4, 8, 6, 8, 'W').box(-8, 4, -8, 8, 6, -4, 'W');
    b.box(-2.5, 1, 20, 2.5, 13, 24, { all: 'K', up: 'A' });
    b.seat(0, 4, 14).seat(0, 4, -4);
  } else if (st === 'shikara') {
    hull(b, 64, 18, 12, 4, 3, '@D', 'W');
    b.box(-4, 3, 28, 4, 9, 34, 'B').box(-3, 3, -36, 3, 8, -30, 'B');
    for (const z of [-10, 18]) b.m(7, 3, z, 8, 24, z + 1, 'W');
    b.box(-10, 24, -12, 10, 26, 20, { all: 'C', up: '@D' });
    b.box(-6, 3, -6, 6, 5, 14, 'C');
    b.seat(0, 4, 24).seat(0, 4, -4).seat(0, 4, 8);
  } else if (st === 'speed') {
    hull(b, 50, 22, 16, 5, 6, 'P', 'X');
    b.box(-9, 6, -6, 9, 12, -5, 'G').box(-9, 12, -6, 9, 13, -4, 'K');
    b.box(-4, 6, -4, 4, 9, 2, 'K').m(3, 6, 6, 9, 9, 12, 'S');
    b.box(-3, 2, 25, 3, 12, 29, { all: 'K', up: 'A' });
    b.seat(5, 5, 2).seat(-5, 5, 8);
  } else if (st === 'jetski') {
    hull(b, 30, 14, 8, 3, 6, 'B', 'B');
    b.box(-3.5, 6, -2, 3.5, 10, 12, 'S').box(-1, 6, -8, 1, 14, -6, 'K').box(-6, 13, -8, 6, 14, -6, 'K');
    b.box(-2, 2, 15, 2, 4, 16, '#x', { only: ['south'] });
    b.seat(0, 8, 2).seat(0, 8, 9);
  } else if (st === 'house') {
    hull(b, 80, 30, 14, 5, 3, 'W', 'W');
    b.box(-12, 3, -14, 12, 19, 26, { all: 'W', east: 'G', west: 'G' });
    for (let i = 0; i < 4; i++) b.box(-14 + i * 3, 19 + i * 3, -18, 14 - i * 3, 22 + i * 3, 30, 'C');
    b.box(-3, 3, 30, 3, 10, 36, 'W');
    b.seat(6, 4, -24).seat(-6, 4, -24).seat(6, 4, 32).seat(-6, 4, 32);
  } else {
    hull(b, 70, 24, 16, 5, 5, 'W', 'W');
    b.box(-10, 5, 22, 10, 12, 35, 'W');
    b.box(-1.5, 5, -4, 1.5, 70, -1, 'W').box(-1, 50, -22, 1, 52, 24, 'W');
    for (let i = 0; i < 6; i++) { const h = 8; const w = 40 - i * 6; b.box(-0.1, 10 + i * h, -2.5 - w * 0.55, 0.1, 10 + (i + 1) * h, -2.5 + w * 0.45, 'X', { only: ['east', 'west'] }); }
    b.seat(5, 13, 28).seat(-5, 13, 28).seat(6, 5, 8).seat(-6, 5, 8);
  }
};
BUILD.hover = (b, V) => {
  const o = V.v || {};
  const L = o.big ? 56 : 48; const W = o.big ? 34 : 30;
  b.box(-W / 2, 0, -L / 2, W / 2, 5, L / 2, 'K').box(-W / 2 - 1.5, 0.5, -L / 2 + 3, W / 2 + 1.5, 4.5, L / 2 - 3, 'K').box(-W / 2 + 3, 0.5, -L / 2 - 1.5, W / 2 - 3, 4.5, L / 2 + 1.5, 'K');
  b.box(-W / 2 + 1, 5, -L / 2 + 1, W / 2 - 1, 10, L / 2 - 1, B4('@D'));
  const ch = o.sleek ? 8 : 12;
  b.box(-W / 2 + 3, 10, -L / 2 + 6, W / 2 - 3, 10 + ch, -L / 2 + 7, 'G');
  b.m(4, 10, -L / 2 + 14, 11, 16, -L / 2 + 16, 'S');
  b.m(W / 2 - 7, 7, -L / 2 + 0.6, W / 2 - 3, 9, -L / 2 + 1, 'H');
  const fz = L / 2 - 5; const fy = 20; const R = 9;
  b.box(-R - 1.5, fy + R, fz - 2, R + 1.5, fy + R + 1.5, fz + 2, 'A').box(-R - 1.5, fy - R - 1.5, fz - 2, R + 1.5, fy - R, fz + 2, 'A');
  b.m(R, fy - R - 1.5, fz - 2, R + 1.5, fy + R + 1.5, fz + 2, 'A');
  b.propZ(0, fy, fz, R - 0.5);
  b.box(-1, 10, fz - 1, 1, fy - R, fz + 1, 'K');
  b.m(3, fy - 6, fz + 2, 3.5, fy + 6, fz + 6, 'B');
  b.seat(7, 8, -L / 2 + 13).seat(-7, 8, -L / 2 + 13);
  if ((V.seats || 2) > 2) b.seat(7, 8, 0).seat(-7, 8, 0);
};
BUILD.plane = (b, V) => {
  const o = V.v || {};
  const st = o.style || 'trainer';
  const fw = st === 'cargo' ? 8 : 5; const fy0 = st === 'seaplane' ? 12 : 6; const fy1 = fy0 + (st === 'cargo' ? 18 : 10);
  b.box(-fw, fy0, -26, fw, fy1, 26, { all: 'B', east: 'P', west: 'P', down: 'U' });
  b.box(-fw + 1, fy0 + 1, -32, fw - 1, fy1 - 1, -26, 'm');
  const cy = (fy0 + fy1) / 2;
  b.box(-3, fy0 + 3, -33.5, 3, fy1 - 3, -32, 'X');
  if (st !== 'cargo') b.propZ(0, cy, -34, 10);
  b.box(-fw + 2, fy0 + 2, 26, fw - 2, fy1 - 1, 38, 'B');
  b.box(-0.75, fy1 - 1, 30, 0.75, fy1 + 12, 39, 'A');
  b.box(-14, fy1 - 3, 32, 14, fy1 - 2, 38, { all: 'B', up: 'A' });
  const open = st === 'biplane' || st === 'duster';
  if (!open) b.box(-fw + 0.5, fy1, -14, fw - 0.5, fy1 + 13, 0, { all: 'G', down: 'B' });
  else b.box(-fw + 1, fy1, -12, fw - 1, fy1 + 3, -11, 'G');
  const span = st === 'cargo' ? 52 : st === 'fighter' ? 38 : 46;
  const wy = st === 'cargo' ? fy1 - 2 : fy0 + 3;
  b.box(-span, wy, -16, span, wy + 1.5, -2, { all: 'B', up: 'B' }).m(span - 6, wy - 0.01, -16.01, span + 0.01, wy + 1.51, -1.99, 'A');
  if (st === 'biplane') {
    b.box(-span, fy1 + 8, -16, span, fy1 + 9.5, -2, 'B');
    for (const x of [-30, -12, 12, 30]) b.box(x - 0.6, wy + 1.5, -10, x + 0.6, fy1 + 8, -8.8, 'W');
  }
  if (st === 'cargo') for (const sx of [-1, 1]) { b.box(sx * 20 - 3.5, wy - 6, -16, sx * 20 + 3.5, wy, -4, 'm'); b.propZ(sx * 20, wy - 3, -16.5, 9); }
  if (st === 'duster') b.box(-30, wy - 2, -3, 30, wy - 1, -2, 'K');
  if (st === 'seaplane') for (const sx of [-1, 1]) { b.box(sx * 11 - 3, 0, -22, sx * 11 + 3, 5, 18, { all: 'X', down: 'U' }); b.box(sx * 11 - 0.6, 5, -6, sx * 11 + 0.6, fy0, -4, 'K'); }
  else {
    for (const sx of [-1, 1]) { b.box(sx * 9 - 0.6, 3, -13, sx * 9 + 0.6, fy0 + 1, -11.5, 'K'); b.wheel(sx * 9, 3, -12, 3, 2.5); }
    b.wheel(0, 2, 34, 2, 1.5);
  }
  b.seat(0, fy0 + 4, -7);
  const n = V.seats || 1;
  for (let i = 1; i < n; i++) b.seat(i % 2 ? 0 : 0, fy0 + 4, -7 + i * 10);
};
BUILD.jet = (b, V) => {
  const o = V.v || {};
  const st = o.style || 'fighter';
  if (st === 'stealth') {
    b.box(-12, 9, -26, 12, 16, 20, { all: 'B', down: 'U' });
    for (let i = 0; i < 5; i++) b.box(-(14 + i * 7), 11, -18 + i * 7, 14 + i * 7, 13.5, 22 - i, 'B');
    b.box(-6, 10, -34, 6, 15, -26, 'B').box(-3, 11, -40, 3, 14, -34, 'b');
    b.box(-4.5, 16, -22, 4.5, 31, -6, { all: 'G', down: 'B' });
    for (const x of [-6, 6]) b.box(x - 3.5, 10, 20, x + 3.5, 15, 22, { all: 'm', south: '#x' });
    b.seat(0, 11, -14);
    return;
  }
  b.box(-5, 8, -30, 5, 18, 34, { all: 'B', east: 'P', west: 'P', down: 'U' });
  b.box(-4, 9, -38, 4, 17, -30, 'B').box(-2.5, 10, -44, 2.5, 15.5, -38, 'b').box(-1, 11.5, -48, 1, 13.5, -44, 'K');
  const canopyEnd = o.big ? 4 : -8;
  b.box(-4, 18, -26, 4, 33, canopyEnd, { all: 'G', down: 'B' });
  b.m(5, 9, -16, 8, 16, 0, { all: 'K', north: 'm' });
  if (st === 'delta') {
    for (let i = 0; i < 5; i++) b.box(-(10 + i * 8), 11, -14 + i * 8, 10 + i * 8, 12.5, 32, 'B');
    b.m(5, 13, -24, 13, 14, -19, 'A');
  } else {
    for (let i = 0; i < 4; i++) b.box(-(10 + i * 8), 11, -8 + i * 6, 10 + i * 8, 12.5, 14 + i * 3, 'B');
    b.m(42, 11.6, 4, 43, 12.4, 20, 'A');
    b.m(5, 12, 26, 20, 13, 34, 'B');
  }
  if (o.twin) b.m(3.5, 18, 22, 4.5, 33, 34, 'A'); else b.box(-0.75, 18, 20, 0.75, 34, 34, 'A');
  if (o.twin) for (const x of [-3, 3]) b.box(x - 2.8, 9, 34, x + 2.8, 17, 38, { all: 'm', south: '#x' });
  else b.box(-4.5, 8.5, 34, 4.5, 17.5, 38, { all: 'm', south: '#x' });
  for (const z of [-24, 14]) b.box(-0.6, 3, z, 0.6, 8, z + 1, 'K');
  b.wheel(0, 2.5, -23.5, 2.5, 2).m(5.5, 3, 13, 6.5, 11, 14, 'K').wheel(6, 2.5, 13.5, 2.5, 2).wheel(-6, 2.5, 13.5, 2.5, 2);
  b.seat(0, 10, -18);
  if ((V.seats || 1) > 1) b.seat(0, 10, -6);
};
BUILD.heli = (b, V) => {
  const o = V.v || {};
  if (o.gyro) {
    b.box(-5, 4, -10, 5, 10, 10, { all: 'B', east: '@D', west: '@D' }).box(-4, 10, -10, 4, 18, -8, 'G');
    b.box(-1, 10, 6, 1, 36, 8, 'K').rotor(0, 36, 7, 28);
    b.box(-1, 6, 10, 1, 9, 26, 'B').box(-0.5, 9, 22, 0.5, 18, 27, 'A');
    b.propZ(0, 12, 12, 7);
    for (const sx of [-1, 1]) b.wheel(sx * 7, 3, 0, 3, 2);
    b.wheel(0, 2, -9, 2, 1.5);
    b.seat(0, 8, 0);
    return;
  }
  const big = o.big; const W = big ? 22 : 18; const L0 = big ? -22 : -16; const L1 = big ? 20 : 12;
  const top = 34;
  b.box(-W / 2, 6, L0, W / 2, top, L1, { all: 'B', east: '@D', west: '@D', down: 'U' });
  b.box(-W / 2 + 1, 8, L0 - 7, W / 2 - 1, top - 4, L0, { all: 'G', down: 'B' }).box(-W / 2 + 2, 6, L0 - 7, W / 2 - 2, 8, L0, 'B');
  b.m(W / 2, 16, L0 + 2, W / 2 + 0.2, top - 4, L0 + 14, 'G');
  const tail = o.twin ? 30 : 52;
  if (!o.twin) {
    b.box(-2.5, 20, L1, 2.5, 25, tail, 'B').box(-0.75, 22, tail - 6, 0.75, 37, tail + 2, 'A');
    b.propX(1.6, 31, tail - 2, 6);
    b.box(-8, 22, tail - 8, 8, 23, tail - 4, 'B');
  } else b.box(-W / 2 + 1, 6, L1, W / 2 - 1, top - 6, tail, { all: 'B', east: '@D', west: '@D' });
  b.m(W / 2 - 3, 0, L0 - 2, W / 2 - 1, 1.5, L1 + 2, 'K').m(W / 2 - 2.5, 1.5, L0 + 4, W / 2 - 1.5, 6, L0 + 5, 'K').m(W / 2 - 2.5, 1.5, L1 - 4, W / 2 - 1.5, 6, L1 - 3, 'K');
  if (o.twin) {
    b.box(-1.5, top, L0 + 2, 1.5, top + 5, L0 + 5, 'K').rotor(0, top + 5, L0 + 3.5, 30);
    b.box(-1.5, top - 6, tail - 6, 1.5, top + 8, tail - 3, 'K').rotor(0, top + 8, tail - 4.5, 30);
  } else {
    const mz = (L0 + L1) / 2;
    b.box(-1.5, top, mz - 1.5, 1.5, top + 5, mz + 1.5, 'K').box(-3, top + 4, mz - 3, 3, top + 5, mz + 3, 'm').rotor(0, top + 5.1, mz, big ? 42 : 38);
  }
  if (o.beacon) b.box(-1.5, top, L1 - 4, 1.5, top + 2, L1 - 1, '#l');
  if (o.gunship) {
    b.m(W / 2, 12, -6, W / 2 + 10, 14, 4, 'B').m(W / 2 + 6, 8, -10, W / 2 + 10, 12, 6, { all: 'K', north: 'V' });
    b.box(-1.5, 3, L0 - 4, 1.5, 6, L0 + 2, 'M');
  }
  b.seat(5, 8, L0 + 5).seat(-5, 8, L0 + 5);
  if ((V.seats || 2) > 2) b.seat(5, 8, L0 + 18).seat(-5, 8, L0 + 18);
};
BUILD.skycar = (b, V) => {
  const o = V.v || {};
  const L = o.sleek ? 60 : 56; const W = 28;
  b.box(-W / 2, 6, -L / 2, W / 2, 14, L / 2, B4('@D'));
  b.box(-W / 2 + 2, 7, -L / 2 - 3, W / 2 - 2, 12, -L / 2, 'B');
  b.m(W / 2 - 8, 8, -L / 2 - 3.3, W / 2 - 3, 10, -L / 2 - 3, 'H');
  b.box(-W / 2 + 2, 8, L / 2, W / 2 - 2, 10, L / 2 + 0.4, 'L');
  const ch = o.sleek ? 14 : 16;
  b.box(-W / 2 + 2, 14, -L / 2 + 14, W / 2 - 2, 14 + ch, L / 2 - 10, { all: 'G', up: 'B', down: 'B' });
  b.box(-W / 2 + 3, 14 + ch, -L / 2 + 16, W / 2 - 3, 15 + ch, L / 2 - 12, 'B');
  if (o.taxi) b.box(-4, 15 + ch, -2, 4, 18 + ch, 2, { all: 'I', up: 'X' });
  b.m(W / 2 - 1, 14, L / 2 - 10, W / 2, 22, L / 2 - 2, 'A');
  for (const sz of [-1, 1]) b.m(W / 2 - 9, 2, sz * (L / 2 - 11) - 5, W / 2 - 1, 6, sz * (L / 2 - 11) + 5, { all: 'm', down: '#x' });
  b.m(W / 2 - 0.4, 5.2, -L / 2 + 4, W / 2, 6, L / 2 - 4, '#g');
  b.box(-W / 2 + 3, 5.99, -L / 2 + 3, W / 2 - 3, 6, L / 2 - 3, '#g', { only: ['down'] });
  b.seat(6, 7, -4).seat(-6, 7, -4);
  if ((V.seats || 2) > 2) b.seat(6, 7, 8).seat(-6, 7, 8);
};
BUILD.drone = (b, V) => {
  const o = V.v || {};
  const k = o.big ? 1.2 : 1; const F = 20 * k; const R = 11 * k;
  b.box(-8, 10, -8, 8, 16, 8, { all: o.stripe ? 'P' : 'B', up: 'B', down: 'U' });
  for (const sx of [-1, 1]) b.box(sx * F - 1.5, 13, -F - 2, sx * F + 1.5, 15, F + 2, 'K');
  b.box(-F, 13, -1.5, F, 15, 1.5, 'K').box(-1.5, 13, -F, 1.5, 15, F, 'K');
  for (const sx of [-1, 1]) for (const sz of [-1, 1]) { b.box(sx * F - 2, 15, sz * F - 2, sx * F + 2, 17, sz * F + 2, 'm'); b.rotor(sx * F, 17.2, sz * F, R); }
  for (const sx of [-1, 1]) for (const sz of [-1, 1]) b.box(sx * 6 - 0.6, 0, sz * 6 - 0.6, sx * 6 + 0.6, 10, sz * 6 + 0.6, 'K');
  b.box(-5, 16, -4, 5, 18, 6, 'S').box(-5, 18, 4, 5, 24, 6, 'S');
  b.box(-2, 12, -8.3, 2, 14, -8, 'H');
  if (o.big) b.box(-6, 2, -6, 6, 10, 6, 'W');
  b.seat(0, 17, 1);
  if ((V.seats || 1) > 1) b.seat(0, 17, 9);
};
BUILD.carpet = (b, V) => {
  const o = V.v || {};
  const W = o.big ? 36 : 30; const L = o.big ? 56 : 48;
  const ys = [3, 4, 3, 2];
  for (let i = 0; i < 4; i++) {
    const z0 = -L / 2 + (L * i) / 4; const z1 = z0 + L / 4;
    const uv = [0, 8 + 2 * i, 16, 10 + 2 * i];
    b.box(-W / 2, ys[i], z0, W / 2, ys[i] + 1, z1, { all: 'B', up: { k: '@D', uv }, down: { k: '@D', uv } });
    b.box(-W / 2 + 1, ys[i] - 0.4, z0, W / 2 - 1, ys[i] - 0.4, z1, '#m', { only: ['down', 'up'] });
  }
  for (let x = -W / 2 + 1; x < W / 2; x += 4) { b.box(x, 2.5, -L / 2 - 2, x + 1, 3.5, -L / 2, 'O'); b.box(x, 1.5, L / 2, x + 1, 2.5, L / 2 + 2, 'O'); }
  b.box(-6, 4, 8, 6, 8, 14, 'C').box(-W / 2 + 2, 4, L / 2 - 10, -W / 2 + 8, 7, L / 2 - 4, 'A');
  b.seat(0, 5, 2).seat(7, 5, 14);
  if ((V.seats || 2) > 2) b.seat(-7, 5, 14);
};
BUILD.vimana = (b, V) => {
  const o = V.v || {};
  const st = o.style;
  if (st === 'temple') {
    b.box(-24, 6, -28, 24, 12, 28, { all: 'O', east: '@D', west: '@D', north: '@D', south: '@D', down: 'U' });
    b.box(-23, 5.99, -27, 23, 6, 27, '#g', { only: ['down'] });
    b.box(-18, 12, -20, 18, 15, 20, 'A');
    for (const sx of [-1, 1]) for (const sz of [-1, 1]) b.box(sx * 16 - 1.5, 15, sz * 18 - 1.5, sx * 16 + 1.5, 32, sz * 18 + 1.5, 'O');
    b.box(-19, 32, -21, 19, 35, 21, { all: 'O', east: '@D', west: '@D' });
    const ws = [30, 24, 18, 12, 6];
    ws.forEach((w, i) => b.box(-w / 2, 35 + i * 4, -w / 2 - 2, w / 2, 39 + i * 4, w / 2 + 2, i % 2 ? 'A' : 'O'));
    b.box(-1.5, 55, -1.5, 1.5, 60, 1.5, 'O').box(-0.4, 60, -0.4, 0.4, 68, 0.4, 'W').box(0.4, 63, -0.2, 6, 67, 0.2, 'A');
    b.box(-8, 15, -18, 8, 17, -10, 'C').box(-10, 15, 4, 10, 17, 14, 'C');
    for (const sx of [-1, 1]) b.box(sx * 24 - 0.5, 9, -24, sx * 24 + 0.5, 10, 24, 'J');
    b.seat(0, 14, -12).seat(6, 14, 6).seat(-6, 14, 6).seat(0, 14, 12);
    return;
  }
  if (st === 'sun' || st === 'cloud' || st === 'bird') {
    // the chariot
    b.box(-12, 8, -10, 12, 22, 14, { all: st === 'cloud' ? 'b' : 'O', east: '@D', west: '@D', down: 'U' });
    b.box(-12, 22, 10, 12, 30, 14, 'O').m(11, 22, -10, 12, 26, 14, 'O');
    b.box(-6, 8, -8, 6, 10, 10, 'C');
  }
  if (st === 'sun') {
    for (const sx of [-1, 1]) b.wheel(sx * 14, 12, 4, 12, 3);
    b.box(-0.2, 22, 14, 0.2, 54, 18, 'O', { only: ['north', 'south'] });
    b.box(-16, 26, 15, 16, 50, 15.2, { all: 'O', south: '#g', north: '#g' });
    for (const sx of [-1, 1]) b.box(sx * 13, 14, -6, sx * 13 + sx * 0.01, 34, 12, '#f', { only: ['east', 'west'] });
    b.box(-1, 12, -40, 1, 14, -10, 'O');
    for (const hx of [-7, 7]) {
      b.box(hx - 3, 16, -40, hx + 3, 24, -24, 'F').box(hx - 2, 22, -46, hx + 2, 32, -40, 'F').box(hx - 2, 28, -52, hx + 2, 34, -44, 'F');
      b.box(hx - 0.5, 30, -46, hx + 0.5, 36, -40, '#f', { only: ['east', 'west'] });
      for (const lz of [-38, -26]) b.m(Math.abs(hx) - 2.5 + (hx > 0 ? 0 : 0), 2, lz, Math.abs(hx) - 0.5, 16, lz + 2, 'F');
    }
    b.seat(0, 10, 2).seat(0, 10, 9);
    return;
  }
  if (st === 'cloud') {
    const R = rng(7);
    for (let i = 0; i < 9; i++) { const x = (R() - 0.5) * 40; const z = (R() - 0.5) * 44; const s = 8 + R() * 8; b.box(x - s, -2 + R() * 3, z - s * 0.8, x + s, 6 + R() * 4, z + s * 0.8, R() < 0.5 ? 'X' : 'c'); }
    for (let i = 0; i < 4; i++) b.box(-6 + i * 3, -6 - i * 3, -10 + i * 4, -3 + i * 3, -3 - i * 3, -7 + i * 4, 'H');
    b.box(-1, 12, -34, 1, 14, -10, 'A');
    b.seat(0, 10, 2).seat(0, 10, 9);
    return;
  }
  if (st === 'bird') {
    for (const sx of [-1, 1]) for (let i = 0; i < 5; i++) b.box(sx * 12, 18 + i, -4 + i * 1.5, sx * (12 + 9 * (i + 1)), 19.5 + i, 12 - i, { all: 'B', up: '@D', down: '@D' });
    b.box(-3, 14, -24, 3, 24, -10, 'B').box(-4, 22, -32, 4, 30, -22, 'B').box(-1.5, 24, -38, 1.5, 27, -32, 'O');
    b.m(3.9, 26, -30, 4.1, 28, -28, 'K');
    for (let i = 0; i < 3; i++) b.box(-8 + i * 5, 14, 14, -5 + i * 5, 16, 30, 'A');
    b.seat(0, 10, 2).seat(0, 10, 9);
    return;
  }
  // peacock
  b.box(-16, 6, -20, 16, 14, 20, { all: 'B', east: '@D', west: '@D', down: 'U' });
  b.box(-15, 5.99, -19, 15, 6, 19, '#g', { only: ['down'] });
  b.box(-4, 14, -26, 4, 26, -16, 'B').box(-3, 24, -32, 3, 32, -24, 'B').box(-1, 26, -36, 1, 28, -32, 'O').box(-0.5, 32, -28, 0.5, 38, -27, 'O');
  for (let i = 0; i < 5; i++) { const w = 16 + i * 8; b.box(-w / 2, 14 + i * 9, 20 + i * 2, w / 2, 23 + i * 9, 21 + i * 2, { all: 'A', north: '@D', south: '@D' }); }
  b.box(-6, 14, -10, 6, 16, 6, 'C');
  b.seat(0, 12, -4).seat(0, 12, 6);
};
BUILD.ufo = (b, V) => {
  const o = V.v || {};
  const k = o.big ? 1.2 : 1;
  const rim = (y0, y1, R, tex) => { b.box(-R, y0, -R * 0.4, R, y1, R * 0.4, tex).box(-R * 0.4, y0, -R, R * 0.4, y1, R, tex).box(-R * 0.8, y0 + 0.01, -R * 0.8, R * 0.8, y1 - 0.01, R * 0.8, tex); };
  rim(8, 12, 30 * k, { all: 'M', north: '#g', south: '#g', east: '#g', west: '#g' });
  rim(12, 16, 21 * k, 'b');
  rim(4, 8, 19 * k, 'm');
  b.box(-12 * k, 3.99, -12 * k, 12 * k, 4, 12 * k, '#g', { only: ['down'] });
  if (o.cup) {
    b.box(-10, 16, -10, 10, 36, 10, { all: 'X', up: 'W' }).box(-8, 16.01, -12, 8, 35.99, 12, { all: 'X', up: 'W' });
    b.box(10, 22, -2, 15, 32, 2, 'X');
  } else {
    b.box(-10 * k, 16, -10 * k, 10 * k, 38, 10 * k, { all: 'G', up: o.disco ? '#l' : 'G' }).box(-12 * k, 16, -6 * k, 12 * k, 34, 6 * k, 'G');
  }
  if (o.disco) b.box(-3, 38, -3, 3, 42, 3, '#l');
  for (const [x, z] of [[1, 1], [-1, 1], [1, -1], [-1, -1]]) b.box(x * 14 - 1, 0, z * 14 - 1, x * 14 + 1, 4, z * 14 + 1, 'K');
  b.seat(5, 18, 0).seat(-5, 18, 0);
  if ((V.seats || 2) > 2) b.seat(0, 18, 6);
};
BUILD.balloon = (b, V) => {
  const R = 26; const cy = 62;
  const bands = V.id === 'balloon_mela' ? ['B', 'A', 'I', 'E', 'L', 'J', 'b', 'A', 'B'] : ['B', 'A', 'B', 'A', 'B', 'A', 'B', 'A', 'B'];
  for (let i = -4; i <= 4; i++) {
    const y = cy + i * 5.6; const h = R * Math.sqrt(Math.max(0.08, 1 - ((i * 5.6 + 2.8) / (R + 4)) ** 2));
    const t = bands[i + 4];
    b.box(-h, y, -h * 0.55, h, y + 5.6, h * 0.55, t).box(-h * 0.55, y + 0.01, -h, h * 0.55, y + 5.59, h, t).box(-h * 0.85, y + 0.02, -h * 0.85, h * 0.85, y + 5.58, h * 0.85, t);
  }
  b.box(-6, cy - 28, -6, 6, cy - 25, 6, 'B');
  b.box(-9, 0, -9, 9, 10, 9, { all: 'W', up: 'W' }).box(-9.5, 9, -9.5, 9.5, 10.5, 9.5, 'm');
  for (const [x, z] of [[1, 1], [-1, 1], [1, -1], [-1, -1]]) b.box(x * 8 - 0.4, 10.5, z * 8 - 0.4, x * 8 + 0.4, cy - 26, z * 8 + 0.4, 'K');
  b.box(-3, 18, -3, 3, 22, 3, 'K');
  b.box(-3, 22, 0, 3, 32, 0, '#f', { only: ['north', 'south'] }).box(0, 22, -3, 0, 32, 3, '#f', { only: ['east', 'west'] });
  b.seat(0, 3, -4).seat(5, 3, 4).seat(-5, 3, 4);
};
BUILD.engine = (b) => {
  b.box(-6, 0, -6, 6, 9, 7, 'M').box(-5, 9, -5, 5, 13, 6, 'm');
  for (const z of [-3, 0, 3]) b.m(3, 9, z - 1, 7, 15, z + 1, 'R');
  b.box(-2, 13, -2, 2, 16, 2, 'A').box(-7, 2, -7, 7, 4, -6, 'K').box(-1.5, 3, 7, 1.5, 6, 9, 'Z');
  b.seat(0, 1, 0);
};

// ------------------------------------------------------------------ normalisation into item models
function normalise(bld) {
  let mn = [Infinity, Infinity, Infinity]; let mx = [-Infinity, -Infinity, -Infinity];
  for (const e of bld.els) for (let i = 0; i < 3; i++) { mn[i] = Math.min(mn[i], e.from[i]); mx[i] = Math.max(mx[i], e.to[i]); }
  const size = mx.map((v, i) => v - mn[i]);
  const s = Math.max(1, Math.max(...size) / 46);
  const cx = (mn[0] + mx[0]) / 2; const cz = (mn[2] + mx[2]) / 2;
  const toModel = (p) => [r3((p[0] - cx) / s + 8), r3((p[1] - mn[1]) / s - 16 + Math.max(0, (46 - size[1] / s) / 2)), r3((p[2] - cz) / s + 8)];
  const elements = bld.els.map((e) => {
    const from = toModel(e.from); const to = toModel(e.to);
    for (const v of [...from, ...to]) if (v < -16 || v > 32) throw new Error('element out of bounds ' + v);
    const faces = {};
    for (const [dir, f] of Object.entries(e.faces)) faces[dir] = { uv: f.uv.map(r3), texture: f.texture };
    const out = { from, to, faces };
    if (e.emit) out.light_emission = e.emit;
    return out;
  });
  return { elements, s, toModel, mn, mx, size, cx, cz };
}
// display transforms that frame the model in the inventory, item frames, on the ground and in the hand
function displayFor(elements) {
  let mn = [Infinity, Infinity, Infinity]; let mx = [-Infinity, -Infinity, -Infinity];
  for (const e of elements) for (let i = 0; i < 3; i++) { mn[i] = Math.min(mn[i], e.from[i]); mx[i] = Math.max(mx[i], e.to[i]); }
  const c = mn.map((v, i) => (v + mx[i]) / 2 - 8);
  const rot = (rx, ry, p) => {
    const a = (ry * Math.PI) / 180; const b = (rx * Math.PI) / 180;
    const x1 = p[0] * Math.cos(a) + p[2] * Math.sin(a); const z1 = -p[0] * Math.sin(a) + p[2] * Math.cos(a);
    return [x1, p[1] * Math.cos(b) - z1 * Math.sin(b), p[1] * Math.sin(b) + z1 * Math.cos(b)];
  };
  const fit = (rx, ry, target) => {
    let ext = 0;
    for (const x of [mn[0], mx[0]]) for (const y of [mn[1], mx[1]]) for (const z of [mn[2], mx[2]]) {
      const p = rot(rx, ry, [x - 8 - c[0], y - 8 - c[1], z - 8 - c[2]]);
      ext = Math.max(ext, Math.abs(p[0]), Math.abs(p[1]));
    }
    const scale = Math.min(4, target / ext);
    const t = rot(rx, ry, c).map((v) => r3(-v * scale));
    return { rotation: [rx, ry, 0], translation: t.map((v) => Math.max(-80, Math.min(80, v))), scale: [r3(scale), r3(scale), r3(scale)] };
  };
  return {
    gui: fit(25, 215, 7.6),
    fixed: fit(0, 180, 7.6),
    ground: fit(0, 0, 3.2),
    head: fit(0, 180, 7),
    thirdperson_righthand: fit(10, 135, 3.4),
    thirdperson_lefthand: fit(10, 135, 3.4),
    firstperson_righthand: fit(0, 135, 3.6),
    firstperson_lefthand: fit(0, 135, 3.6),
  };
}

// ------------------------------------------------------------------ icon renderer (orthographic, z-buffered)
const SHADE = { up: 1, down: 0.5, north: 0.82, south: 0.82, east: 0.64, west: 0.64 };
const stillFx = { w: 'wheel_still', t: 'tread_still', k: 'track_still', r: 'rotor_still', p: 'prop_still', f: 'flame_still', m: 'magic_still', l: 'beacon_still' };
function renderIcon(elements, texS, hue, size = 64) {
  const ss = 2; const N = size * ss;
  const color = new Float32Array(N * N * 4); const depth = new Float32Array(N * N).fill(-Infinity);
  const tex = (name) => (name === 's' ? texS : FX[name === 'x' ? `thruster_${hue}_still` : name === 'g' ? `glow_${hue}_still` : stillFx[name]].frames[0]);
  const disp = displayFor(elements).gui;
  const [rx, ry] = disp.rotation; const sc = disp.scale[0]; const tr = disp.translation;
  const a = (ry * Math.PI) / 180; const b = (rx * Math.PI) / 180;
  const xf = (p) => {
    const q = [p[0] - 8, p[1] - 8, p[2] - 8];
    const x1 = q[0] * Math.cos(a) + q[2] * Math.sin(a); const z1 = -q[0] * Math.sin(a) + q[2] * Math.cos(a);
    const y2 = q[1] * Math.cos(b) - z1 * Math.sin(b); const z2 = q[1] * Math.sin(b) + z1 * Math.cos(b);
    return [(x1 * sc + tr[0]) / 16 * N + N / 2, N / 2 - (y2 * sc + tr[1]) / 16 * N, z2];
  };
  const corners = (e, dir) => {
    const [x0, y0, z0] = e.from; const [x1, y1, z1] = e.to;
    // four corners in (u0v0, u1v0, u1v1, u0v1) order
    switch (dir) {
      case 'up': return [[x0, y1, z0], [x1, y1, z0], [x1, y1, z1], [x0, y1, z1]];
      case 'down': return [[x0, y0, z1], [x1, y0, z1], [x1, y0, z0], [x0, y0, z0]];
      case 'north': return [[x1, y1, z0], [x0, y1, z0], [x0, y0, z0], [x1, y0, z0]];
      case 'south': return [[x0, y1, z1], [x1, y1, z1], [x1, y0, z1], [x0, y0, z1]];
      case 'east': return [[x1, y1, z1], [x1, y1, z0], [x1, y0, z0], [x1, y0, z1]];
      default: return [[x0, y1, z0], [x0, y1, z1], [x0, y0, z1], [x0, y0, z0]];
    }
  };
  for (const e of elements) {
    for (const [dir, f] of Object.entries(e.faces)) {
      const img = tex(f.texture.slice(1));
      const P = corners(e, dir).map(xf);
      const [u0, v0, u1, v1] = f.uv;
      const UV = [[u0, v0], [u1, v0], [u1, v1], [u0, v1]];
      const lit = e.light_emission ? 1 : SHADE[dir];
      for (const tri of [[0, 1, 2], [0, 2, 3]]) {
        const [A0, B0, C0] = tri.map((i) => P[i]);
        const det = (B0[1] - C0[1]) * (A0[0] - C0[0]) + (C0[0] - B0[0]) * (A0[1] - C0[1]);
        if (Math.abs(det) < 1e-6) continue;
        const xs = [A0[0], B0[0], C0[0]]; const ys = [A0[1], B0[1], C0[1]];
        for (let y = Math.max(0, Math.floor(Math.min(...ys))); y <= Math.min(N - 1, Math.ceil(Math.max(...ys))); y++) {
          for (let x = Math.max(0, Math.floor(Math.min(...xs))); x <= Math.min(N - 1, Math.ceil(Math.max(...xs))); x++) {
            const px = x + 0.5; const py = y + 0.5;
            const w0 = ((B0[1] - C0[1]) * (px - C0[0]) + (C0[0] - B0[0]) * (py - C0[1])) / det;
            const w1 = ((C0[1] - A0[1]) * (px - C0[0]) + (A0[0] - C0[0]) * (py - C0[1])) / det;
            const w2 = 1 - w0 - w1;
            if (w0 < -0.001 || w1 < -0.001 || w2 < -0.001) continue;
            const z = w0 * A0[2] + w1 * B0[2] + w2 * C0[2];
            const idx = y * N + x;
            if (z <= depth[idx]) continue;
            const uvx = w0 * UV[tri[0]][0] + w1 * UV[tri[1]][0] + w2 * UV[tri[2]][0];
            const uvy = w0 * UV[tri[0]][1] + w1 * UV[tri[1]][1] + w2 * UV[tri[2]][1];
            const tx = Math.min(img.w - 1, Math.max(0, Math.floor((uvx / 16) * img.w)));
            const ty = Math.min(img.w - 1, Math.max(0, Math.floor((uvy / 16) * img.w)));
            const c = get(img, tx, ty);
            if (c[3] < 20) continue;
            const al = c[3] / 255;
            if (al > 0.9) depth[idx] = z;
            for (let k = 0; k < 3; k++) color[idx * 4 + k] = color[idx * 4 + k] * (1 - al) + c[k] * lit * al;
            color[idx * 4 + 3] = Math.max(color[idx * 4 + 3], al);
          }
        }
      }
    }
  }
  const out = canvas(size, size);
  for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) {
    const acc = [0, 0, 0, 0];
    for (let j = 0; j < ss; j++) for (let i = 0; i < ss; i++) { const idx = ((y * ss + j) * N + (x * ss + i)) * 4; const al = color[idx + 3]; for (let k = 0; k < 3; k++) acc[k] += color[idx + k] * al; acc[3] += al; }
    if (acc[3] > 0.01) put(out, x, y, [Math.round(acc[0] / acc[3]), Math.round(acc[1] / acc[3]), Math.round(acc[2] / acc[3]), Math.round((acc[3] / (ss * ss)) * 255)]);
  }
  return out;
}

// ------------------------------------------------------------------ build every vehicle
const ITEMS = [];
const TYPES = [];
const META = {};
const ARCH_COLOR = { ground: 'gold', water: 'aqua', air: 'aqua', mythic: 'light_purple' };
const kmh = (bpt) => Math.round(bpt * 72);
const FX_PATH = (name) => `${NS}:item/vehicles/fx/${name}`;
const fxStill = (v, hue, V) => ({ w: FX_PATH('wheel_still'), t: FX_PATH('tread_still'), k: FX_PATH('track_still'), r: FX_PATH('rotor_still'), p: FX_PATH('prop_still'), x: FX_PATH(`thruster_${hue}_still`), g: FX_PATH(`glow_${hue}_still`), f: FX_PATH('flame_still'), m: FX_PATH('magic_still'), l: FX_PATH(V.v && V.v.disco ? 'disco_still' : 'beacon_still') }[v]);
const fxAnim = (v, hue, V) => ({ w: FX_PATH('wheel'), t: FX_PATH('tread'), k: FX_PATH('track'), r: FX_PATH('rotor'), p: FX_PATH('prop'), x: FX_PATH(`thruster_${hue}`), g: FX_PATH(`glow_${hue}`), f: FX_PATH('flame'), m: FX_PATH('magic'), l: FX_PATH(V.v && V.v.disco ? 'disco' : 'beacon') }[v]);
const DECAL = { carpet: 'carpet', truck_rangeela: 'truckart', boat_shikara: 'truckart', vimana_pushpak: 'carving', vimana_surya_rath: 'carving', vimana_megh_rath: 'carving', vimana_garuda_rath: 'feather', vimana_mayura: 'peacock' };
const STEP_DEFAULT = 1.1;

function buildVehicle(V, isPart) {
  const arch = isPart ? null : D.ARCH[V.arch];
  V.decal = DECAL[V.id] || DECAL[V.arch] || 'livery';
  const b = new Builder();
  BUILD[isPart ? 'engine' : V.arch](b, V);
  const n = normalise(b);
  const hue = (V.v && (V.v.glow || V.v.hue)) || (V.arch === 'jet' || V.arch === 'kart' ? 'orange' : V.arch === 'vimana' ? 'gold' : 'cyan');
  const texture = staticTexture(V);
  const base = `vehicles/${V.id}`;
  write(path.join(RA, 'textures/item', base + '.png'), A.encodePng(texture));
  const used = [...b.uses].map((k) => FX_VARS[k]);
  const textures = { s: `${NS}:item/${base}`, particle: `${NS}:item/${base}` };
  for (const v of used) textures[v] = fxStill(v, hue, V);
  const display = displayFor(n.elements);
  json(path.join(RA, 'models/item', base + '.json'), { textures, elements: n.elements, display });
  const moving = {};
  for (const v of used) moving[v] = fxAnim(v, hue, V);
  json(path.join(RA, 'models/item', base + '_moving.json'), { parent: `${NS}:item/${base}`, textures: moving });
  json(path.join(RA, 'items', base + '.json'), {
    model: { type: 'minecraft:condition', property: 'minecraft:custom_model_data', index: 0, on_true: { type: 'minecraft:model', model: `${NS}:item/${base}_moving` }, on_false: { type: 'minecraft:model', model: `${NS}:item/${base}` } },
  });
  fs.mkdirSync(ICONS, { recursive: true });
  fs.writeFileSync(path.join(ICONS, V.id + '.png'), A.encodePng(renderIcon(n.elements, texture, hue)));
  return { b, n, hue, arch };
}

// the engine part
{
  const P = D.ENGINE_PART;
  const V = { id: P.id, body: '#6b7280', accent: '#ef4444', arch: 'engine' };
  buildVehicle(V, true);
  const comps = {
    'minecraft:item_model': `${NS}:vehicles/${P.id}`,
    'minecraft:custom_name': text(P.name, 'gold', { bold: true }),
    'minecraft:lore': [text('A crafting part for vehicles', 'gray')],
    'minecraft:custom_data': { [NS]: P.id },
    'minecraft:rarity': 'rare',
  };
  ITEMS.push({ id: P.id, base: P.base, comps, recipe: P.recipe, group: 'Vehicle parts', count: 1 });
  META[P.id] = { group: 'Vehicle parts' };
}

for (const V of D.VEHICLES) {
  const { b, n, hue, arch } = buildVehicle(V, false);
  const s = n.s;
  const mult = V.s || {};
  const seats = b.seats.slice(0, Math.max(1, V.seats || (V.arch === 'bike' || V.arch === 'kart' || V.arch === 'jet' || V.arch === 'drone' ? 1 : 2)));
  const [sx, sy, sz] = seats[0];
  const seatModel = n.toModel([sx, sy, sz]);
  const blocks = (px) => r3(px / 16);
  // model centre (8,8,8) relative to the driver's seat, in blocks, vehicle frame (x right, y up, z back)
  const center = [(8 - seatModel[0]) * s / 16, (8 - seatModel[1]) * s / 16, (8 - seatModel[2]) * s / 16].map(r3);
  // collision: body footprint around the bounding box centre, relative to the ground point under the seat
  const narrow = { plane: 6, jet: 6, heli: 10, balloon: 10, vimana: 0, ufo: 0, boat: 0, drone: 0 }[V.arch];
  const halfW = narrow ? Math.min(narrow, n.size[0] / 2) : n.size[0] / 2;
  const col = {
    cx: blocks(n.cx - sx), cz: blocks(n.cz - sz),
    hw: r3(Math.max(0.3, Math.min(1.4, (halfW / 16) * 0.9))),
    hl: r3(Math.max(0.3, (n.size[2] / 32) * 0.92)),
    h: r3(Math.max(0.5, Math.min(2.4, (n.mx[1] - Math.max(0, n.mn[1])) / 16 * 0.85))),
  };
  const hullH = r3(Math.max(0.5, Math.min(2.5, (n.mx[1] - sy) / 16)));
  const mode = arch.mode;
  const T = {
    id: V.id, name: V.name, mode, group: arch.group,
    speed: r3(arch.speed * (mult.speed || 1)), accel: r3(arch.accel * (mult.accel || 1)), turn: r3(arch.turn * (mult.turn || 1)),
    hp: Math.round(arch.hp * (mult.hp || 1)), step: V.step || arch.step || STEP_DEFAULT, climb: arch.climb || 0,
    takeoff: arch.takeoff || 0, stall: arch.stall || 0, boost: arch.boost || 1, lean: !!arch.lean, spin: !!arch.spin,
    floats: !!(V.floats || mode === 'boat' || mode === 'hover'),
    sound: V.sound || arch.sound, fx: V.fx || arch.fx,
    scale: r3(s), center, attach: blocks(sy),
    seats: seats.map(([x, y, z]) => [blocks(x - sx), blocks(y), blocks(z - sz)]),
    col, hull: { w: r3(Math.max(0.6, Math.min(3, Math.min(n.size[0], n.size[2]) / 16))), h: hullH },
    view: r3(Math.max(1, Math.min(4, Math.max(...n.size) / 40))),
    shadow: r3(Math.min(3, n.size[0] / 32)),
    model: `${NS}:vehicles/${V.id}`,
  };
  TYPES.push(T);
  const kind = mode === 'boat' || mode === 'hover' ? 'water' : ['plane', 'fly'].includes(mode) ? (V.arch === 'vimana' || V.arch === 'carpet' || V.arch === 'ufo' || V.arch === 'balloon' ? 'mythic' : 'air') : 'ground';
  const how = { ground: 'Ground vehicle', boat: 'Boat', hover: 'Hovercraft (land and water)', plane: 'Aircraft', fly: 'Flying vehicle' }[mode];
  const controls = {
    ground: 'W/S to drive, steer with the mouse, Shift to get out',
    boat: 'W/S to drive on water, steer with the mouse, Shift to get out',
    hover: 'W/S to drive, steer with the mouse, Shift to get out',
    plane: 'W to speed up, look up to climb once fast enough, Shift on the ground to get out',
    fly: 'W/S to fly, A/D to strafe, Space to climb, Shift to descend and get out',
  }[mode];
  const comps = {
    'minecraft:item_model': `${NS}:vehicles/${V.id}`,
    'minecraft:custom_name': text(V.name, ARCH_COLOR[kind], { bold: true }),
    'minecraft:lore': [
      text(V.flavor || '', 'gray'),
      text(`${how}, ${T.seats.length} seat${T.seats.length > 1 ? 's' : ''}`, 'aqua'),
      text(`Top speed ${kmh(T.speed)} km/h, health ${T.hp}`, 'aqua'),
      text('Right-click a block to place it', 'yellow'),
      text(controls, 'yellow'),
      text('Sneak + right-click it to pick it up', 'yellow'),
    ],
    'minecraft:custom_data': { [NS]: V.id, PublicBukkitValues: { [`${NS}:vehicle`]: V.id } },
    'minecraft:rarity': kind === 'mythic' || V.arch === 'jet' || V.arch === 'ufo' ? 'epic' : 'rare',
    'minecraft:max_stack_size': 1,
    '!minecraft:max_damage': {},
    '!minecraft:damage': {},
  };
  const key = { ...arch.key };
  if (arch.recipe.some((row) => row.includes('C'))) { if (!V.c) throw new Error(V.id + ': needs a colour ingredient'); key.C = V.c; }
  if (arch.recipe.some((row) => row.includes('X'))) { if (!V.x) throw new Error(V.id + ': needs an extra ingredient'); key.X = V.x; }
  if (arch.recipe.some((row) => row.includes('R'))) key.R = V.r;
  const recipe = { pattern: arch.recipe, key };
  ITEMS.push({ id: V.id, base: 'carrot_on_a_stick', comps, recipe, group: arch.group, count: 1 });
  T.item = itemString('carrot_on_a_stick', comps);
  META[V.id] = { group: arch.group, flavor: V.flavor || '', stats: { speed: kmh(T.speed), hp: T.hp, seats: T.seats.length, mode } };
}
// shared animated textures
for (const [name, f] of Object.entries(FX)) {
  const img = canvas(f.frames[0].w, f.frames[0].h * f.frames.length);
  f.frames.forEach((fr, i) => { for (let y = 0; y < fr.h; y++) for (let x = 0; x < fr.w; x++) put(img, x, y + i * fr.h, get(fr, x, y)); });
  write(path.join(RA, 'textures/item/vehicles/fx', name + '.png'), A.encodePng(img));
  if (f.frames.length > 1) json(path.join(RA, 'textures/item/vehicles/fx', name + '.png.mcmeta'), { animation: { frametime: f.frametime || 2, interpolate: !!f.interpolate } });
}

// ------------------------------------------------------------------ validation: ids, ingredients, recipe conflicts
const IDS = ITEMS.map((it) => it.id);
const v5ids = new Set(fs.existsSync(path.join(ROOT, 'v5-manifest.json')) ? JSON.parse(fs.readFileSync(path.join(ROOT, 'v5-manifest.json'), 'utf8')).ids : []);
for (const id of IDS) {
  if (v5ids.has(id)) throw new Error('id clashes with the v5 arsenal: ' + id);
  if (fs.existsSync(path.join(DD, 'function', 'give', id + '.mcfunction'))) throw new Error('give function already exists: ' + id);
}
for (const it of ITEMS) {
  for (const ing of Object.values(it.recipe.key)) if (!itemExists(ing)) throw new Error(`${it.id}: unknown ingredient ${ing}`);
  if (!itemExists(it.base)) throw new Error(`${it.id}: unknown base ${it.base}`);
}
function trimPattern(p) {
  let rows = p.slice();
  while (rows.length && !rows[0].trim()) rows.shift();
  while (rows.length && !rows[rows.length - 1].trim()) rows.pop();
  const w = Math.max(...rows.map((r) => r.length));
  rows = rows.map((r) => r.padEnd(w));
  let l = 0; while (rows.every((r) => r[l] === ' ')) l++;
  let rr = w - 1; while (rows.every((r) => r[rr] === ' ')) rr--;
  return rows.map((r) => r.slice(l, rr + 1));
}
const canonShaped = (pattern, key) => 'S:' + pattern.map((row) => row.split('').map((ch) => (ch === ' ' ? '_' : key[ch])).join('|')).join('/');
const mirror = (p) => p.map((row) => row.split('').reverse().join(''));
const SEEN = new Map();
function scanRecipes(dir, label) {
  if (!fs.existsSync(dir)) return 0;
  let n = 0;
  (function walk(d) {
    for (const e of fs.readdirSync(d, { withFileTypes: true })) {
      const p = path.join(d, e.name);
      if (e.isDirectory()) { walk(p); continue; }
      const r = JSON.parse(fs.readFileSync(p, 'utf8'));
      const norm = (x) => (Array.isArray(x) ? x.slice().sort().join('+') : typeof x === 'object' ? JSON.stringify(x) : x);
      if (r.type === 'minecraft:crafting_shaped') SEEN.set(canonShaped(trimPattern(r.pattern), Object.fromEntries(Object.entries(r.key).map(([k, x]) => [k, norm(x)]))), `${label}:${path.relative(dir, p)}`);
      else if (r.type === 'minecraft:crafting_shapeless') SEEN.set('L:' + r.ingredients.map(norm).sort().join(','), `${label}:${path.relative(dir, p)}`);
      else continue;
      n++;
    }
  })(dir);
  return n;
}
const VANILLA = process.env.V5_VANILLA || path.resolve(ROOT, '..', '..', 'cache', 'vanilla-recipes');
const vanillaCount = scanRecipes(VANILLA, 'vanilla');
scanRecipes(path.join(DD, 'recipe'), 'voidsmp');
for (const it of ITEMS) {
  const t = trimPattern(it.recipe.pattern);
  for (const v of [canonShaped(t, it.recipe.key), canonShaped(mirror(t), it.recipe.key)]) if (SEEN.has(v) && SEEN.get(v) !== it.id) throw new Error(`recipe conflict: ${it.id} and ${SEEN.get(v)}`);
  SEEN.set(canonShaped(t, it.recipe.key), it.id);
}

// ------------------------------------------------------------------ data pack
const slug = (g) => g.toLowerCase().replace(/[^a-z0-9]+/g, '_').replace(/^_|_$/g, '');
for (const it of ITEMS) {
  fn(`give/${it.id}`, [`give @s ${itemString(it.base, it.comps)} 1`]);
  json(path.join(DD, 'recipe', 'vehicles', it.id + '.json'), {
    type: 'minecraft:crafting_shaped', category: 'misc', group: `${NS}_${slug(it.group)}`,
    result: { id: `minecraft:${it.base}`, count: it.count, components: it.comps }, pattern: it.recipe.pattern, key: it.recipe.key,
  });
}
const GROUPS = [...new Set(ITEMS.map((it) => it.group))];
for (const g of GROUPS) fn(`give/vehicles/${slug(g.replace('Vehicles: ', ''))}`, ITEMS.filter((it) => it.group === g).map((it) => `function ${NS}:give/${it.id}`));
fn('give/vehicles/all', GROUPS.map((g) => `function ${NS}:give/vehicles/${slug(g.replace('Vehicles: ', ''))}`));
json(path.join(DD, 'advancement', 'vehicles', 'unlock_recipes.json'), {
  criteria: { online: { trigger: 'minecraft:tick' } },
  rewards: { recipes: IDS.map((id) => `${NS}:vehicles/${id}`) },
});

// ------------------------------------------------------------------ plugin table, manifest, site metadata
json(path.join(PLUGIN_RES, 'types.json'), { version: 1, types: TYPES });
json(MANIFEST, { ids: IDS });
json(path.join(ROOT, 'vehicles-meta.json'), META);
let n = 0;
for (const root of [path.join(DD, 'recipe/vehicles'), path.join(RA, 'models/item/vehicles'), path.join(RA, 'items/vehicles')]) {
  for (const f of fs.readdirSync(root, { recursive: true })) if (/\.json$/.test(f)) { JSON.parse(fs.readFileSync(path.join(root, f), 'utf8')); n++; }
}
const byGroup = {};
for (const T of TYPES) byGroup[T.group] = (byGroup[T.group] || 0) + 1;
console.log(`vehicles: ${TYPES.length} vehicles + ${ITEMS.length - TYPES.length} part, ${Object.keys(FX).length} fx textures, vanilla recipes checked: ${vanillaCount}, json validated: ${n}`);
console.log(byGroup);
