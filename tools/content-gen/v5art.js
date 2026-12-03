// Procedural pixel art for the v5 wave. Melee weapons, tools, staffs, bows, gadgets, charms, foods and parts are
// 16x16; guns are 32x32 like the v3 guns. Every sprite is built from a shape (archetype) plus a palette, and a
// per-item seed adds small details so no two items share a texture.
'use strict';
const T = require('./textures.js');

const { hex, canvas, get, put, mix, outline, glow } = T.helpers;
const WHITE = hex('#ffffff');
const BLACK = hex('#000000');
const lighten = (c, t) => mix(c, WHITE, t);
const darken = (c, t) => mix(c, BLACK, t);
const rnd = (seed) => {
  let s = 0;
  for (const ch of String(seed)) s = (s * 31 + ch.charCodeAt(0)) >>> 0;
  return () => {
    s = (s * 1664525 + 1013904223) >>> 0;
    return s / 4294967296;
  };
};

// A palette is { L, M, D } for the main material, G (guard/fittings), H (handle), A (accent) and E (gem), plus an
// optional halo colour. Hex strings in, RGBA out.
function pal(p) {
  const o = {};
  for (const [k, v] of Object.entries(p)) o[k] = typeof v === 'string' && v.startsWith('#') ? hex(v) : v;
  if (!o.L) o.L = lighten(o.M, 0.4);
  if (!o.D) o.D = darken(o.M, 0.4);
  if (!o.G) o.G = hex('#c9a227');
  if (!o.H) o.H = hex('#5b3a1e');
  if (!o.A) o.A = o.G;
  if (!o.E) o.E = hex('#e11d48');
  o.h = darken(o.H, 0.35);
  o.g = darken(o.G, 0.35);
  return o;
}

// Diagonal lattice for 16x16 handhelds: s runs from the bottom-left corner (-13) to the top-right corner (13);
// d is the perpendicular diagonal (0 on the main diagonal, positive toward the bottom-right).
function drawDiag(fn, P, size = 16) {
  const img = canvas(size, size);
  const off = size - 1;
  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      const k = fn(x - y, x + y - off, x, y);
      if (!k) continue;
      const c = Array.isArray(k) ? k : P[k];
      if (c) put(img, x, y, c);
    }
  }
  return img;
}
function finish(img, P, line) {
  outline(img, line ? hex(line) : darken(P.D, 0.55));
  if (P.halo) glow(img, P.halo, 1);
  return img;
}
// blade shading across the width
const bladeShade = (d, w) => (d < -w * 0.34 ? 'L' : d > w * 0.34 ? 'D' : 'M');
const wrap = (s) => (((s % 4) + 4) % 4 < 2 ? 'H' : 'h');

// motifs add a small per-element detail on the main part
function motif(kind, s, d, base) {
  switch (kind) {
    case 'flame': return (s % 3 === 0 && d < 0) ? 'A' : base;
    case 'frost': return (s % 4 === 1 && d === 0) ? [235, 250, 255, 255] : base;
    case 'venom': return (s % 3 === 1 && d > 0) ? 'A' : base;
    case 'storm': return ((s + d) % 4 === 0) ? 'A' : base;
    case 'shadow': return (s % 5 === 2) ? 'D' : base;
    case 'radiant': return (d === 0 && s % 2 === 1) ? 'L' : base;
    case 'tide': return (Math.abs(d) === 1 && s % 4 === 0) ? 'A' : base;
    case 'gale': return (s % 6 === 0) ? 'L' : base;
    case 'quake': return (s % 3 === 2 && d >= 0) ? 'D' : base;
    case 'blood': return (d === 0 && s % 4 === 3) ? 'A' : base;
    case 'void': return (s % 4 === 0 && d !== 0) ? 'A' : base;
    case 'crystal': return ((s + 2 * d) % 5 === 0) ? 'L' : base;
    default: return base;
  }
}

// ---------------------------------------------------------------- melee archetypes
const MELEE = {
  sword: (P, m, r) => drawDiag((s, d) => {
    if (s <= -12 && Math.abs(d) <= 1) return 'A';
    if (s > -12 && s <= -6 && Math.abs(d) <= 1) return wrap(s);
    if (s > -6 && s <= -4 && Math.abs(d) <= 3) return d === 0 ? 'E' : Math.abs(d) === 3 ? 'g' : 'G';
    const tip = 12 + (r > 0.5 ? 1 : 0);
    if (s > -4 && s <= tip && Math.abs(d) <= (s > tip - 2 ? 0 : 1)) return motif(m, s, d, bladeShade(d, 2));
    return null;
  }, P),
  greatsword: (P, m, r) => drawDiag((s, d) => {
    if (s <= -12 && Math.abs(d) <= 1) return 'A';
    if (s > -12 && s <= -8 && Math.abs(d) <= 1) return wrap(s);
    if (s > -8 && s <= -6 && Math.abs(d) <= 4) return d === 0 ? 'E' : Math.abs(d) >= 3 ? (r > 0.5 ? 'A' : 'g') : 'G';
    if (s > -6 && s <= 13 && Math.abs(d) <= (s > 11 ? 1 : 2)) return motif(m, s, d, bladeShade(d, 4));
    return null;
  }, P),
  dagger: (P, m, r) => drawDiag((s, d) => {
    if (s <= -9 && s >= -11 && Math.abs(d) <= 1) return 'A';
    if (s > -9 && s <= -4 && Math.abs(d) <= 1) return wrap(s);
    if (s > -4 && s <= -2 && Math.abs(d) <= 2 + (r > 0.6 ? 1 : 0)) return d === 0 ? 'E' : 'G';
    if (s > -2 && s <= 7 && Math.abs(d) <= (s > 5 ? 0 : 1)) return motif(m, s, d, bladeShade(d, 2));
    return null;
  }, P),
  rapier: (P, m) => drawDiag((s, d) => {
    if (s <= -12 && Math.abs(d) <= 1) return 'A';
    if (s > -12 && s <= -7 && Math.abs(d) <= 1) return wrap(s);
    if (s > -7 && s <= -4 && Math.abs(d) <= 3 && Math.abs(d) + Math.abs(s + 5.5) <= 4) return Math.abs(d) >= 2 ? 'G' : 'g';
    if (s > -4 && s <= 13 && Math.abs(d) <= 0) return motif(m, s, d, s % 2 ? 'L' : 'M');
    return null;
  }, P),
  katar: (P, m, r) => drawDiag((s, d) => {
    // H-shaped punch grip with a broad triangular blade
    if (s >= -12 && s <= -5 && (d === -3 || d === 3)) return 'G';
    if (s >= -10 && s <= -8 && Math.abs(d) <= 2) return wrap(s);
    if (s > -5 && s <= -3 && Math.abs(d) <= 3) return d === 0 ? 'E' : 'g';
    const w = Math.max(0, Math.round(2.4 - (s + 3) * 0.2));
    if (s > -3 && s <= 9 + (r > 0.5 ? 1 : 0) && Math.abs(d) <= w) return motif(m, s, d, bladeShade(d, 2 * w));
    return null;
  }, P),
  axe: (P, m, r) => drawDiag((s, d) => {
    if (s >= -13 && s <= 9 && d >= 0 && d <= 1) return s <= -12 ? 'A' : wrap(s);
    // single bit on the top-left side, beard reaching down the handle
    const reach = r > 0.5 ? 6 : 5;
    if (s >= 3 && s <= 11 && d < 0 && d >= -reach + Math.abs(s - 7) * 0.5) return motif(m, s, d, d <= -reach + 2 + Math.abs(s - 7) * 0.5 ? 'L' : 'M');
    if (s >= 9 && s <= 11 && d >= 0 && d <= 2) return 'D';
    return null;
  }, P),
  hammer: (P, m, r) => drawDiag((s, d) => {
    if (s >= -13 && s <= 7 && d >= 0 && d <= 1) return s <= -12 ? 'A' : wrap(s);
    // a block head across the handle
    if (s >= 6 && s <= 12 && d >= -4 && d <= 5) {
      if (s === 9 && r > 0.4) return 'A';
      if (d === -4 || s === 6) return 'L';
      if (d === 5 || s === 12) return 'D';
      return motif(m, s, d, 'M');
    }
    return null;
  }, P),
  spear: (P, m, r) => drawDiag((s, d) => {
    if (s >= -13 && s <= 5 && d >= 0 && d <= 0) return s <= -12 ? 'A' : (s % 6 === 1 ? 'h' : 'H');
    if (s >= 4 && s <= 5 && Math.abs(d) <= 2) return 'G';
    const w = s < 9 ? 2 : s < 11 ? 1 : 0;
    if (s > 5 && s <= 13 && Math.abs(d) <= w) return motif(m, s, d, bladeShade(d, 2 * w + 1));
    if (r > 0.6 && s >= 1 && s <= 3 && d === 2) return 'A';
    return null;
  }, P),
  scythe: (P, m) => drawDiag((s, d) => {
    if (s >= -13 && s <= 11 && d >= 0 && d <= 0) return s <= -12 ? 'A' : wrap(s);
    // the blade sweeps from the top of the shaft down along the top-left side
    if (s >= 9 && s <= 12 && d >= -1 && d <= 1) return 'G';
    const curve = (s2) => -2 - Math.round(Math.sqrt(Math.max(0, 30 - (s2 - 6) * (s2 - 6))) * 0.55);
    if (s >= 0 && s <= 12) {
      const c = curve(s);
      if (d <= -1 && d >= c - 1 && d <= c + 1) return motif(m, s, d, d === c - 1 ? 'L' : d === c + 1 ? 'D' : 'M');
    }
    return null;
  }, P),
  glaive: (P, m, r) => drawDiag((s, d) => {
    if (s >= -13 && s <= 4 && d === 0) return s <= -12 ? 'A' : (s % 5 === 0 ? 'G' : 'H');
    if (s >= 3 && s <= 5 && Math.abs(d) <= 1) return 'G';
    // a long curved blade with a back hook
    if (s > 5 && s <= 13 && d <= 1 && d >= -2 - (s > 9 ? 0 : 1)) return motif(m, s, d, bladeShade(d + 0.5, 3));
    if (r > 0.3 && s >= 6 && s <= 7 && d >= 2 && d <= 3) return 'D';
    return null;
  }, P),
  trident: (P, m) => drawDiag((s, d) => {
    if (s >= -13 && s <= 4 && d === 0) return s <= -12 ? 'A' : 'H';
    if (s >= 4 && s <= 6 && Math.abs(d) <= 4) return 'G';
    if (s > 6 && s <= 13 && (d === 0 || d === -4 || d === 4) && !(d !== 0 && s > 11)) return motif(m, s, d, d === 0 ? 'L' : 'M');
    return null;
  }, P),
  claws: (P, m) => drawDiag((s, d) => {
    if (s >= -12 && s <= -4 && Math.abs(d) <= 2) return Math.abs(d) === 2 ? 'G' : wrap(s);
    for (const k of [-4, 0, 4]) if (s > -4 && s <= 8 - Math.abs(k) / 2 && d === k + Math.round((s + 4) / 6)) return motif(m, s, d, s > 4 ? 'L' : 'M');
    return null;
  }, P),
  chakram: (P, m, r) => drawDiag((s, d, x, y) => {
    // a bladed ring seen face-on, with a wrapped grip across the middle
    const dist = Math.hypot(x + 0.5 - 8, y + 0.5 - 8);
    const ang = Math.atan2(y + 0.5 - 8, x + 0.5 - 8);
    const spikes = r > 0.5 ? 8 : 6;
    const tip = 7.4 - Math.abs(Math.sin((ang * spikes) / 2)) * 1.6;
    if (dist >= 4.6 && dist <= tip) return motif(m, x - y, x + y - 15, dist > 6.2 ? 'L' : (y < 8 ? 'M' : 'D'));
    if (Math.abs(x + 0.5 - 8) < 1 && dist < 4.6) return dist < 1.2 ? 'E' : wrap(y);
    return null;
  }, P),
  club: (P, m, r) => drawDiag((s, d) => {
    // a flat paddle club edged with blades
    if (s >= -13 && s <= -3 && Math.abs(d) <= 0) return s <= -12 ? 'A' : wrap(s);
    if (s > -3 && s <= 12 && Math.abs(d) <= 2) return Math.abs(d) === 2 ? (s % 2 === 0 ? 'L' : 'D') : motif(m, s, d, 'H');
    if (s > -3 && s <= 12 && Math.abs(d) === 3 && s % 2 === 1) return r > 0.5 ? 'E' : 'L';
    return null;
  }, P),
};

// ---------------------------------------------------------------- staffs, wands and bows
function staff(P, m, r, head = 'orb') {
  return drawDiag((s, d) => {
    if (s >= -13 && s <= 5 && d >= 0 && d <= 0) return s <= -12 ? 'G' : (s % 5 === 0 ? 'G' : 'H');
    if (head === 'orb') {
      const dist = Math.hypot((s - 9) / 1.0, d * 1.0);
      if (dist <= 3.2) return dist <= 1.2 ? 'L' : dist <= 2.3 ? 'E' : 'G';
    } else if (head === 'crescent') {
      const dist = Math.hypot(s - 8, d);
      if (dist <= 4.3 && dist >= 2.5 && s >= 7) return 'G';
      if (Math.hypot(s - 9, d) <= 1.3) return 'E';
    } else if (head === 'fork') {
      if (s >= 5 && s <= 7 && Math.abs(d) <= 3) return 'G';
      if (s > 7 && s <= 12 && (d === -3 || d === 3)) return 'L';
      if (s === 9 && d === 0) return 'E';
    } else if (head === 'disc') {
      const dist = Math.hypot(s - 9, d);
      if (dist <= 4) return dist <= 1.5 ? 'E' : (Math.round(Math.atan2(d, s - 9) * 3) % 2 ? 'G' : 'L');
    } else if (head === 'feather') {
      if (s >= 5 && s <= 13 && d <= 0 && d >= -Math.round(3 - Math.abs(s - 9) * 0.6)) return motif(m, s, d, (s + d) % 2 ? 'L' : 'M');
      if (s === 6 && d === 1) return 'E';
    } else if (head === 'eye') {
      const dist = Math.hypot((s - 9) / 1.6, d);
      if (dist <= 2.6) return dist <= 1 ? hex('#111111') : dist <= 1.8 ? 'E' : 'L';
    } else if (head === 'bolt') {
      // a jagged lightning head
      const z = [[5, 0], [6, -1], [7, -2], [8, -1], [9, 0], [10, 1], [11, 0], [12, -1], [13, -2]];
      for (const [zs, zd] of z) if (s === zs && Math.abs(d - zd) <= 1) return d === zd ? 'L' : 'E';
    }
    return null;
  }, P);
}
function wand(P, m, r) {
  return drawDiag((s, d) => {
    if (s >= -10 && s <= 5 && d === 0) return s <= -8 ? 'G' : 'H';
    const star = Math.abs(s - 8) + Math.abs(d);
    if (star <= 2 || (s === 8 && Math.abs(d) <= 3) || (d === 0 && Math.abs(s - 8) <= 3)) return star <= 0 ? 'L' : 'E';
    if (r > 0.5 && s === 3 && Math.abs(d) === 1) return 'A';
    return null;
  }, P);
}
// bows: frames 0 (standby) .. 3 (fully drawn). The string moves toward the grip and an arrow appears.
function bow(P, m, r, frame = 0) {
  const pull = [0, 1, 2, 3][frame];
  // drawn with the string from the top-left to the bottom-right and the limb bulging toward the top-right
  return drawDiag((s0, d0) => {
    const s = d0;
    const d = -s0;
    // limb: an arc on the top-left side, from s=-11 to s=11
    const arc = (s2) => -Math.round(5.5 - (s2 * s2) / 26) ;
    if (s >= -11 && s <= 11) {
      const c = arc(s);
      if (d === c) return Math.abs(s) <= 1 ? 'H' : motif(m, s, d, Math.abs(s) > 8 ? 'A' : 'M');
      if (d === c - 1 && Math.abs(s) < 8) return 'L';
    }
    // string from tip to tip, pulled toward the bottom-right
    const sd = pull === 0 ? 1 : pull + 1 - Math.round((Math.abs(s) / 11) * pull);
    if (s >= -11 && s <= 11 && d === sd && (s + d) % 1 === 0) return [230, 230, 230, 255];
    if (pull > 0 && s === 0 && d <= sd && d >= arc(0) - 3) return d < arc(0) - 1 ? 'E' : [180, 140, 90, 255];
    if (pull > 0 && s === 0 && d === arc(0) - 3) return 'L';
    if (r > 0.5 && s === 0 && d === arc(0) + 1) return 'E';
    return null;
  }, P);
}

// ---------------------------------------------------------------- tools
const TOOLS = {
  pickaxe: (P, m) => drawDiag((s, d) => {
    if (s >= -13 && s <= 7 && d >= 0 && d <= 0) return wrap(s);
    const head = s >= 4 && s <= 9 && Math.abs(d + 0) <= 6 && Math.abs(Math.abs(d) - (9 - s) * 1.4) <= 1.2;
    if (head || (s >= 6 && s <= 8 && Math.abs(d) <= 1)) return motif(m, s, d, d < 0 ? 'L' : 'M');
    return null;
  }, P),
  shovel: (P, m) => drawDiag((s, d) => {
    if (s >= -13 && s <= 3 && d === 0) return s <= -11 ? 'G' : wrap(s);
    if (s > 3 && s <= 12 && Math.abs(d) <= (s > 10 ? 1 : 2)) return motif(m, s, d, bladeShade(d, 4));
    return null;
  }, P),
  hoe: (P, m) => drawDiag((s, d) => {
    if (s >= -13 && s <= 9 && d === 0) return wrap(s);
    if (s >= 7 && s <= 10 && d < 0 && d >= -5) return motif(m, s, d, s === 7 ? 'L' : 'M');
    return null;
  }, P),
  paxel: (P, m) => drawDiag((s, d) => {
    if (s >= -13 && s <= 7 && d === 0) return wrap(s);
    if (s >= 4 && s <= 9 && d < 0 && d >= -5 + Math.abs(s - 6.5)) return motif(m, s, d, 'L');
    if (s >= 4 && s <= 10 && d > 0 && Math.abs(d - (10 - s)) <= 1) return motif(m, s, d, 'M');
    if (s >= 8 && s <= 12 && Math.abs(d) <= 1) return 'D';
    return null;
  }, P),
};

// ---------------------------------------------------------------- guns (32x32, muzzle toward the top-right)
function diag32(fn) {
  return (x, y) => fn((x + 0.5 - (y + 0.5) + 29) / Math.SQRT2, (x + 0.5 + (y + 0.5) - 32) / Math.SQRT2);
}
function gun(spec, frame = 0) {
  const img = canvas(32, 32);
  const metal = hex(spec.metal);
  const metalL = lighten(metal, 0.35);
  const metalD = darken(metal, 0.4);
  const wood = hex(spec.wood || '#6b3f1d');
  const woodD = darken(wood, 0.35);
  const accent = hex(spec.accent || '#f2c14e');
  const glowC = spec.energy ? hex(spec.energy) : null;
  const f = diag32((a, p) => {
    if (spec.flash && frame === 1 && a > spec.barrelEnd && a < spec.barrelEnd + 4 && Math.abs(p) < 2.5 - (a - spec.barrelEnd) * 0.5) return hex(spec.flashColor || '#ffe27a');
    for (const off of spec.barrels || [0]) {
      if (a >= spec.bodyEnd - 1 && a < spec.barrelEnd && Math.abs(p - off) < spec.barrelW) {
        if (a > spec.barrelEnd - 1.2) return glowC || metalD;
        if (spec.coils && Math.floor(a) % 3 === 0) return glowC || accent;
        return p - off < 0 ? metalL : metal;
      }
    }
    if (spec.shroud && a >= spec.bodyEnd - 1 && a < spec.shroud && Math.abs(p) < spec.barrelW + 1.1) return Math.floor(a) % 2 ? metalD : metal;
    if (spec.scope && a >= spec.scope[0] && a < spec.scope[1] && p > -spec.bodyW - 3.2 && p < -spec.bodyW + 0.2) {
      if (a < spec.scope[0] + 1 || a > spec.scope[1] - 1) return hex(spec.lens || '#7df9ff');
      return p < -spec.bodyW - 2 ? metalL : metalD;
    }
    if (spec.sight && Math.abs(a - spec.sight) < 1 && p > -spec.bodyW - 1.6 && p < -spec.bodyW + 0.2) return accent;
    if (spec.tank && Math.hypot(a - spec.tank[0], p - spec.tank[1]) < spec.tank[2]) {
      return Math.hypot(a - spec.tank[0] + 1, p - spec.tank[1] + 1) < spec.tank[2] * 0.45 ? lighten(accent, 0.4) : accent;
    }
    if (spec.drum && Math.hypot(a - spec.drum[0], p - spec.drum[1]) < spec.drum[2]) return Math.floor(a + p) % 2 ? metalD : hex(spec.magColor || spec.metal);
    if (a >= spec.bodyStart && a < spec.bodyEnd && Math.abs(p) < spec.bodyW) {
      if (spec.stripe && Math.abs(a - spec.stripe) < 0.8) return accent;
      if (glowC && spec.cell && Math.abs(a - spec.cell) < 1.6 && Math.abs(p) < spec.bodyW - 0.8) return glowC;
      return p < -spec.bodyW + 1 ? metalL : p > spec.bodyW - 1 ? metalD : metal;
    }
    if (spec.mag && a >= spec.mag[0] && a < spec.mag[1] && p >= spec.bodyW - 0.5 && p < spec.bodyW + spec.mag[2]) {
      return (Math.floor(p) % 2 === 0) ? metalD : hex(spec.magColor || spec.metal);
    }
    if (spec.grip && a >= spec.grip[0] && a < spec.grip[1] && p >= spec.bodyW - 0.5 && p < spec.bodyW + spec.grip[2]) {
      return (a - spec.grip[0]) < 1 ? woodD : wood;
    }
    if (spec.fore && a >= spec.fore[0] && a < spec.fore[1] && p >= spec.bodyW - 0.5 && p < spec.bodyW + spec.fore[2]) return woodD;
    if (spec.stock && a >= spec.stock[0] && a < spec.bodyStart && Math.abs(p - 1) < spec.stock[1]) {
      if (spec.skeleton && Math.abs(p - 1) < spec.stock[1] - 1.2 && a > spec.stock[0] + 1.2) return null;
      return p > 1.5 ? woodD : wood;
    }
    if (spec.prongs && a >= spec.barrelEnd && a < spec.barrelEnd + 2 && (Math.abs(p - 1.2) < 0.5 || Math.abs(p + 1.2) < 0.5)) return accent;
    return null;
  });
  for (let y = 0; y < 32; y++) for (let x = 0; x < 32; x++) { const c = f(x, y); if (c) put(img, x, y, c); }
  outline(img, hex('#0a0a0c'));
  if (spec.halo) glow(img, hex(spec.halo), 1);
  return img;
}

// ---------------------------------------------------------------- small upright icons (16x16)
function drawUp(fn, P) {
  const img = canvas(16, 16);
  for (let y = 0; y < 16; y++) {
    for (let x = 0; x < 16; x++) {
      const k = fn(x, y);
      if (!k) continue;
      const c = Array.isArray(k) ? k : P[k];
      if (c) put(img, x, y, c);
    }
  }
  return img;
}
const ICONS = {
  grenade: (P, r) => drawUp((x, y) => {
    const dd = Math.hypot(x - 7.5, y - 9.5);
    if (dd < 5.2) return dd < 2 && x < 7 && y < 9 ? 'L' : (x + y) % 4 === 0 && r > 0.3 ? 'D' : y < 9 ? 'M' : 'D';
    if (x >= 6 && x <= 9 && y >= 2 && y <= 4) return 'G';
    if (x >= 10 && x <= 12 && y >= 1 && y <= 3 && !(x === 11 && y === 2)) return 'A';
    return null;
  }, P),
  canister: (P) => drawUp((x, y) => {
    if (x >= 4 && x <= 11 && y >= 4 && y <= 14) return x === 4 ? 'L' : x === 11 ? 'D' : (y === 8 || y === 9) ? 'A' : 'M';
    if (x >= 6 && x <= 9 && y >= 2 && y <= 3) return 'G';
    return null;
  }, P),
  amulet: (P, r) => drawUp((x, y) => {
    // chain loop on top, pendant gem below
    const loop = Math.hypot((x - 7.5) / 1.3, (y - 5) / 1.25);
    if (loop > 4.2 && loop < 5.2 && y < 9) return 'G';
    const g = Math.abs(x - 7.5) + Math.abs(y - 10.5) * (r > 0.5 ? 1 : 0.8);
    if (g <= 4.2) return g <= 1.6 ? 'L' : g <= 3.2 ? 'E' : 'G';
    return null;
  }, P),
  ring: (P) => drawUp((x, y) => {
    const dd = Math.hypot(x - 7.5, y - 9);
    if (dd > 3.4 && dd < 5.4) return y < 8 ? 'L' : 'G';
    if (Math.hypot(x - 7.5, y - 3.5) < 2.4) return y < 3 ? 'L' : 'E';
    return null;
  }, P),
  talisman: (P, r) => drawUp((x, y) => {
    // a hanging tablet with an engraved glyph
    if (x >= 4 && x <= 11 && y >= 4 && y <= 14) {
      const gx = x - 4; const gy = y - 4;
      const glyph = r > 0.66 ? (gx === 3 || gx === 4 || gy === 5) : r > 0.33 ? (gx === gy - 2 || gx === 9 - gy) : (Math.abs(gx - 3.5) + Math.abs(gy - 5) === 3);
      if (glyph && gx > 0 && gx < 7 && gy > 1 && gy < 9) return 'E';
      return x === 4 || y === 4 ? 'L' : x === 11 || y === 14 ? 'D' : 'M';
    }
    if ((x === 6 || x === 9) && y >= 1 && y <= 3) return 'G';
    if (x >= 6 && x <= 9 && y === 1) return 'G';
    return null;
  }, P),
  feather: (P) => drawDiag((s, d) => {
    if (s >= -12 && s <= 10 && d === 0) return s < -6 ? 'G' : 'L';
    const w = Math.round(3 - Math.abs(s - 2) * 0.28);
    if (s >= -6 && s <= 11 && d !== 0 && Math.abs(d) <= w) return (s + d) % 3 === 0 ? 'D' : d < 0 ? 'M' : 'A';
    return null;
  }, P),
  idol: (P, r) => drawUp((x, y) => {
    if (x >= 4 && x <= 11 && y >= 12 && y <= 14) return 'G';
    if (Math.hypot(x - 7.5, y - 4.5) < 3) return (y === 4 && (x === 6 || x === 9)) ? 'E' : 'M';
    if (x >= 5 && x <= 10 && y >= 7 && y <= 11) return x === 5 ? 'L' : x === 10 ? 'D' : r > 0.5 && y === 9 ? 'A' : 'M';
    return null;
  }, P),
  core: (P, r) => drawUp((x, y) => {
    const dd = Math.abs(x - 7.5) + Math.abs(y - 7.5);
    if (r > 0.5 ? dd <= 6.5 : Math.max(Math.abs(x - 7.5), Math.abs(y - 7.5)) <= 5.5) {
      if (dd <= 2) return 'L';
      if (dd <= 3.5) return 'E';
      return (x + y) % 3 === 0 ? 'G' : x < 8 && y < 8 ? 'M' : 'D';
    }
    return null;
  }, P),
  orb: (P) => drawUp((x, y) => {
    const dd = Math.hypot(x - 7.5, y - 7.5);
    if (dd < 6) return dd < 2 && x < 7 ? 'L' : dd < 4 ? 'E' : 'M';
    return null;
  }, P),
  cell: (P) => drawUp((x, y) => {
    for (const cx of [5, 10]) {
      if (Math.abs(x - cx) <= 2 && y >= 3 && y <= 13) return y <= 4 || y >= 12 ? 'G' : Math.abs(x - cx) <= 1 && y % 2 ? 'E' : 'M';
    }
    return null;
  }, P),
  round: (P) => drawUp((x, y) => {
    for (const [cx, top] of [[5, 2], [10, 4]]) {
      if (Math.abs(x - cx) <= 1.5 && y >= top && y <= 14) return y < top + 4 ? (y === top && Math.abs(x - cx) > 0.6 ? null : 'A') : y >= 13 ? 'D' : x < cx ? 'L' : 'M';
    }
    return null;
  }, P),
  shellbig: (P) => drawUp((x, y) => {
    if (Math.abs(x - 7.5) <= 3.5 && y >= 3 && y <= 14) return y < 7 ? (Math.abs(x - 7.5) <= 3.5 - (7 - y) * 0.7 ? 'A' : null) : y >= 12 ? 'G' : x < 6 ? 'L' : 'M';
    return null;
  }, P),
  plate: (P) => drawUp((x, y) => {
    if (x >= 2 && x <= 13 && y >= 4 && y <= 12) {
      if ((x === 3 || x === 12) && (y === 5 || y === 11)) return 'G';
      return y === 4 || x === 2 ? 'L' : y === 12 || x === 13 ? 'D' : (x + y) % 5 === 0 ? 'E' : 'M';
    }
    return null;
  }, P),
  gear: (P) => drawUp((x, y) => {
    const dd = Math.hypot(x - 7.5, y - 7.5);
    const ang = Math.atan2(y - 7.5, x - 7.5);
    const tooth = Math.cos(ang * 8) > 0.3;
    if (dd < 2) return null;
    if (dd < 5 || (dd < 6.8 && tooth)) return dd < 3 ? 'E' : x < 8 && y < 8 ? 'L' : 'M';
    return null;
  }, P),
  boots: (P) => drawUp((x, y) => {
    if (x >= 3 && x <= 7 && y >= 3 && y <= 12) return x === 3 ? 'L' : 'M';
    if (x >= 3 && x <= 12 && y >= 11 && y <= 13) return y === 13 ? 'D' : 'M';
    if (x >= 8 && x <= 12 && y === 10) return 'A';
    return null;
  }, P),
  lantern: (P) => drawUp((x, y) => {
    if (x >= 5 && x <= 10 && y >= 5 && y <= 13) return (x === 5 || x === 10 || y === 5 || y === 13) ? 'G' : 'E';
    if (x >= 6 && x <= 9 && y >= 2 && y <= 4) return y === 2 ? 'G' : null;
    return null;
  }, P),
};

// ---------------------------------------------------------------- foods and drinks (16x16)
const FOODS = {
  bowl: (P, r) => drawUp((x, y) => {
    // food heaped in a clay bowl
    if (y >= 9 && y <= 13 && Math.abs(x - 7.5) <= 6.5 - (y - 9) * 0.8) return y === 9 ? 'G' : y >= 12 ? 'g' : 'G';
    if (y >= 5 && y < 9 && Math.abs(x - 7.5) <= 5.5 - (8 - y) * 1.1) return (x * 7 + y * 3 + Math.floor(r * 10)) % 5 === 0 ? 'A' : y === 5 || x < 5 ? 'L' : 'M';
    return null;
  }, P),
  round: (P, r) => drawUp((x, y) => {
    const dd = Math.hypot(x - 7.5, y - 8.5);
    if (dd < 5.5) return (x * 5 + y * 3 + Math.floor(r * 7)) % 6 === 0 ? 'A' : dd < 2.5 && x < 8 && y < 8 ? 'L' : y > 10 ? 'D' : 'M';
    return null;
  }, P),
  pair: (P) => drawUp((x, y) => {
    for (const [cx, cy] of [[5, 10], [10.5, 7]]) {
      const dd = Math.hypot(x - cx, y - cy);
      if (dd < 3.6) return dd < 1.4 ? 'L' : y > cy + 1 ? 'D' : 'M';
    }
    return null;
  }, P),
  flat: (P, r) => drawUp((x, y) => {
    const dd = Math.hypot((x - 7.5) / 1.1, (y - 8.5) / 0.75);
    if (dd < 6.3) return (x + y * 2) % 5 === 0 && r > 0.2 ? 'D' : (x * y) % 7 === 3 ? 'A' : dd < 3 ? 'L' : 'M';
    return null;
  }, P),
  roll: (P) => drawDiag((s, d) => {
    if (s >= -9 && s <= 9 && Math.abs(d) <= 2) return Math.abs(d) === 2 ? 'D' : s % 4 === 0 ? 'A' : d < 0 ? 'L' : 'M';
    return null;
  }, P),
  triangle: (P) => drawUp((x, y) => {
    if (y >= 3 && y <= 13 && Math.abs(x - 7.5) <= (y - 2) * 0.62) return y === 13 ? 'D' : (x + y) % 4 === 0 ? 'A' : x < 7 ? 'L' : 'M';
    return null;
  }, P),
  glass: (P, r) => drawUp((x, y) => {
    if (x >= 4 && x <= 11 && y >= 3 && y <= 14 && Math.abs(x - 7.5) <= 3.5 - (14 - y) * 0.05) {
      if (y <= 4) return r > 0.5 ? 'A' : [230, 240, 255, 160];
      return x === 4 ? 'L' : x === 11 ? 'D' : 'M';
    }
    if (r > 0.5 && x === 10 && y >= 0 && y <= 3) return 'G';
    return null;
  }, P),
  bottle: (P, r) => drawUp((x, y) => {
    if (x >= 6 && x <= 9 && y >= 1 && y <= 2) return 'G';
    if (x >= 7 && x <= 8 && y >= 3 && y <= 5) return [220, 235, 255, 170];
    const body = r > 0.5 ? Math.hypot(x - 7.5, y - 10) < 4.8 : (x >= 4 && x <= 11 && y >= 6 && y <= 14);
    if (body) return y < 8 ? [220, 235, 255, 170] : (x < 7 && y < 11 ? 'L' : (x + y) % 6 === 0 ? 'A' : 'M');
    return null;
  }, P),
  cup: (P) => drawUp((x, y) => {
    if (x >= 3 && x <= 10 && y >= 6 && y <= 13) return y === 6 ? 'A' : x === 3 ? 'L' : 'G';
    if (x >= 11 && x <= 12 && y >= 8 && y <= 11 && !(x === 11 && (y === 9 || y === 10))) return 'G';
    if ((x === 5 || x === 8) && y >= 2 && y <= 4 && (y + x) % 2) return [235, 235, 235, 160];
    return null;
  }, P),
  skewer: (P) => drawDiag((s, d) => {
    if (s >= -13 && s <= 12 && d === 0 && (s < -8 || s > 9)) return 'G';
    for (const c of [-6, -1, 4, 8]) if (Math.abs(s - c) <= 1 && Math.abs(d) <= 2) return (c + 6) % 10 === 0 ? 'A' : d < 0 ? 'L' : 'M';
    return null;
  }, P),
  stack: (P) => drawUp((x, y) => {
    for (const [cy, k] of [[11, 'D'], [8, 'M'], [5, 'L']]) if (Math.abs(y - cy) <= 1 && Math.abs(x - 7.5) <= 5.5) return y === cy - 1 && k !== 'D' ? 'A' : k;
    return null;
  }, P),
  pack: (P) => drawUp((x, y) => {
    if (x >= 3 && x <= 12 && y >= 4 && y <= 13) return (x === 7 || x === 8) && y >= 6 && y <= 11 ? 'E' : (y === 8 || y === 9) && x >= 5 && x <= 10 ? 'E' : x === 3 || y === 4 ? 'L' : 'M';
    if (x >= 6 && x <= 9 && y === 3) return 'G';
    return null;
  }, P),
  syringe: (P) => drawDiag((s, d) => {
    if (s >= 7 && s <= 12 && d === 0) return [200, 200, 210, 255];
    if (s >= -6 && s < 7 && Math.abs(d) <= 1) return Math.abs(d) === 1 ? [220, 230, 240, 200] : 'M';
    if (s >= -9 && s < -6 && d === 0) return 'G';
    if (s === -10 && Math.abs(d) <= 2) return 'G';
    return null;
  }, P),
  leaf: (P) => drawDiag((s, d) => {
    const w = Math.round(3.5 - Math.abs(s) * 0.33);
    if (s >= -10 && s <= 10 && Math.abs(d) <= w) return d === 0 ? 'L' : (s + Math.abs(d)) % 4 === 0 ? 'A' : d < 0 ? 'M' : 'D';
    if (s >= -13 && s < -10 && d === 0) return 'G';
    return null;
  }, P),
};

// ---------------------------------------------------------------- composition helpers
// add a few seed-based sparkle pixels in the accent colour on the main material, so variants differ
function sprinkle(img, P, seed, n = 2) {
  const r = rnd(seed + ':sp');
  let tries = 0;
  while (n > 0 && tries < 200) {
    tries++;
    const x = Math.floor(r() * 16);
    const y = Math.floor(r() * 16);
    const c = get(img, x, y);
    if (c[3] === 255 && (sameRgb(c, P.M) || sameRgb(c, P.L))) { put(img, x, y, P.A); n--; }
  }
  return img;
}
const sameRgb = (a, b) => a[0] === b[0] && a[1] === b[1] && a[2] === b[2];

function render(kind, shape, palette, opts = {}) {
  const P = pal(palette);
  const seed = opts.seed || shape;
  const r = rnd(seed)();
  let img;
  if (kind === 'melee') img = MELEE[shape](P, opts.motif, r);
  else if (kind === 'tool') img = (TOOLS[shape] || ((p, m) => MELEE[shape](p, m, r)))(P, opts.motif);
  else if (kind === 'staff') img = staff(P, opts.motif, r, shape);
  else if (kind === 'wand') img = wand(P, opts.motif, r);
  else if (kind === 'bow') img = bow(P, opts.motif, r, opts.frame || 0);
  else if (kind === 'icon') img = ICONS[shape](P, r);
  else if (kind === 'food') img = FOODS[shape](P, r);
  else throw new Error('unknown sprite kind ' + kind);
  if (opts.sprinkle) sprinkle(img, P, seed, opts.sprinkle);
  return finish(img, P, opts.line);
}

module.exports = { render, gun, MELEE, TOOLS, ICONS, FOODS, encodePng: T.encodePng, canvas, put, get, hex };
