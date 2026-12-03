// Procedural pixel art for the Oasis SMP tools and materials (32x32), built on the Arsenal texture helpers.
'use strict';
const T = require('./textures.js');

const { hex, canvas, get, put, mix, paint, diag, outline, glow, noise } = T.helpers;

function handle(a, p, len, light, dark, band) {
  if (a >= 0.6 && a < len && Math.abs(p) < 1.05) {
    if (Math.floor(a) % 5 === 0) return band;
    return p < 0 ? light : dark;
  }
  return null;
}

function vishwakarmaHammer(frame) {
  const img = canvas(32, 32);
  const steelL = hex('#9aa6b8'); const steel = hex('#5b6577'); const steelD = hex('#2d3340');
  const gold = hex('#f2c14e'); const goldD = hex('#a8761a');
  const runeA = hex('#ff8a1f'); const runeB = hex('#ffd36b');
  paint(img, diag((a, p) => {
    const h = handle(a, p, 22, hex('#7a4a26'), hex('#4a2a14'), gold);
    if (h) return h;
    // the hammer head is a block across the shaft
    if (a >= 21 && a < 31 && Math.abs(p) < 7.2) {
      const ea = Math.min(a - 21, 31 - a);
      const ep = 7.2 - Math.abs(p);
      if (ea < 1 || ep < 1) return goldD;
      if (ea < 1.9 || ep < 1.9) return gold;
      // glowing runes on the face, pulsing with the frame
      const rune = (Math.abs(p) < 0.8 && a > 23 && a < 29) || (Math.abs(a - 26) < 0.7 && Math.abs(p) < 3.2);
      if (rune) return frame % 2 ? runeB : runeA;
      return p < -2 ? steelL : p < 2.5 ? steel : steelD;
    }
    return null;
  }));
  outline(img, hex('#12151c'));
  return img;
}

function kuberPickaxe() {
  const img = canvas(32, 32);
  const gold = hex('#ffd54a'); const goldL = hex('#fff3b0'); const goldD = hex('#b8860b');
  const emerald = hex('#1fd67a'); const emeraldL = hex('#b6ffd9');
  paint(img, diag((a, p) => {
    const h = handle(a, p, 25, hex('#5d3a1a'), hex('#3b230e'), gold);
    if (h) return h;
    // curved pick head across the top of the shaft
    const centre = 25.5 - 0.075 * p * p;
    const d = Math.abs(a - centre);
    if (Math.abs(p) < 11.5 && d < 1.9 - Math.abs(p) * 0.06) {
      if (Math.hypot(a - 25.5, p) < 2.2) return Math.hypot(a - 26, p + 0.6) < 0.9 ? emeraldL : emerald;
      if (a > centre + 0.4) return goldL;
      return a < centre - 0.7 ? goldD : gold;
    }
    return null;
  }));
  outline(img, hex('#2a1a00'));
  glow(img, hex('#ffe27a'), 1);
  return img;
}

function krishiHoe() {
  const img = canvas(32, 32);
  const leaf = hex('#5fd35f'); const leafL = hex('#c6ff9e'); const leafD = hex('#2f8f3a');
  const gold = hex('#f2c14e');
  paint(img, diag((a, p) => {
    const h = handle(a, p, 26, hex('#8a5a2b'), hex('#5a3a1a'), leafD);
    if (h) return h;
    // a leaf-shaped blade hanging to one side of the shaft tip
    if (a >= 19 && a < 32 && p <= 1.5 && p > -12) {
      const t = (a - 19) / 13;
      const width = 4.2 * Math.sin(Math.PI * Math.min(1, (-p + 1.5) / 13.5));
      const mid = 26 - 0.25 * p;
      if (Math.abs(a - mid) < width + 0.6) {
        if (Math.abs(a - mid) < 0.5) return gold;
        return a > mid ? leafL : (t > 0.5 ? leaf : leafD);
      }
    }
    if (Math.hypot(a - 27, p - 1.2) < 1.4) return gold;
    return null;
  }));
  outline(img, hex('#0f2a12'));
  return img;
}

function varunaRod(cast) {
  const img = canvas(32, 32);
  const teal = hex('#14b8a6'); const tealD = hex('#0f766e'); const silver = hex('#e2e8f0'); const pearl = hex('#f0fdff');
  paint(img, diag((a, p) => {
    if (a >= 0.6 && a < 31.5 && Math.abs(p) < (a < 8 ? 1.1 : 0.75)) {
      if (Math.floor(a) % 6 === 0) return silver;
      return a < 8 ? tealD : teal;
    }
    if (Math.hypot(a - 4, p) < 1.8) return pearl;
    return null;
  }));
  if (!cast) {
    // the line drops straight down from the rod tip to a shell lure
    let tx = 0; let ty = 0;
    for (let y = 0; y < 12; y++) for (let x = 0; x < 32; x++) if (get(img, x, y)[3] > 0 && x >= tx) { tx = x; ty = y; }
    for (let y = ty + 1; y < 20; y++) if (get(img, tx, y)[3] === 0) put(img, tx, y, hex('#d9f7ff', 220));
    for (const [dx, dy, c] of [[-1, 20, '#f9a8d4'], [0, 20, '#fbcfe8'], [1, 20, '#f9a8d4'], [0, 21, '#ec4899']]) put(img, tx + dx, dy, hex(c));
  }
  outline(img, hex('#062a2a'));
  return img;
}

function divyaRatna(frame) {
  const img = canvas(32, 32);
  const set = hex('#f2c14e'); const setD = hex('#a8761a');
  paint(img, (x, y) => {
    const dx = x - 16; const dy = y - 16;
    const oct = Math.max(Math.abs(dx), Math.abs(dy), (Math.abs(dx) + Math.abs(dy)) / 1.35);
    if (oct > 12.5) return null;
    if (oct > 10.8) return oct > 11.8 ? setD : set;
    // facets: light from the top-left, a sweeping shine moves with the frame
    const facet = (Math.floor((Math.atan2(dy, dx) + Math.PI) / (Math.PI / 4)) + 8) % 8;
    const base = [hex('#7df9ff'), hex('#38bdf8'), hex('#0ea5e9'), hex('#0369a1'), hex('#075985'), hex('#0284c7'), hex('#22d3ee'), hex('#a5f3fc')][facet];
    const shine = Math.abs((dx + dy) - (frame * 6 - 18)) < 2.2 ? 0.75 : 0;
    const core = Math.max(0, 1 - oct / 6) * 0.6;
    return mix(base, hex('#ffffff'), Math.max(shine, core));
  });
  outline(img, hex('#1a1200'));
  glow(img, hex('#7df9ff'), 1);
  return img;
}

module.exports = {
  vishwakarma_hammer: { frames: [0, 1].map(vishwakarmaHammer), frametime: 8 },
  kuber_pickaxe: { frames: [kuberPickaxe()] },
  krishi_hoe: { frames: [krishiHoe()] },
  varuna_rod: { frames: [varunaRod(false)] },
  varuna_rod_cast: { frames: [varunaRod(true)] },
  divya_ratna: { frames: [0, 1, 2, 3, 4, 5].map(divyaRatna), frametime: 3 },
  noiseUnused: noise,
};
