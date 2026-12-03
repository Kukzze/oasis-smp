// Generates the Oasis SMP mob texture pack: every mob texture from the 26.3 client gets a new look.
// Each mob family has a hand-picked gradient palette that is mapped onto the original shading, so form and
// detail survive while colours change completely. Humanoid skin tones are kept so faces stay readable, and
// bright eye/glow pixels are boosted into a neon accent colour.
// Usage: node retexture.js <src entity dir> <out pack dir>
'use strict';
const fs = require('fs');
const path = require('path');
const { decode, encode } = require('./png');

const [SRC, OUT] = process.argv.slice(2);

const hex = (h) => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];
const P = (...stops) => ({ stops: stops.map(hex) });

// gradient stops from shadow to highlight, plus a glow accent
const PALETTES = {
  toxic: { ...P('#1a0b2e', '#4b1d6b', '#2f8f5b', '#9be15d', '#effcb0'), glow: hex('#a6ff00') },
  bone: { ...P('#0d1b2a', '#1f4e5f', '#c9b37e', '#f3e5c0', '#fffaf0'), glow: hex('#ffd400') },
  wither: { ...P('#050505', '#1b0f2e', '#3d1f5c', '#7a3fb0', '#d6b0ff'), glow: hex('#ff2bd6') },
  neon: { ...P('#120018', '#5c0a5e', '#d61f8f', '#ff7ac8', '#fff0fa'), glow: hex('#00fff0') },
  crimson: { ...P('#0a0000', '#3d0000', '#a30f1f', '#ff5a1f', '#ffd08a'), glow: hex('#ff1f1f') },
  void: { ...P('#000000', '#0b0420', '#1c0d4a', '#3a2a8f', '#7f7fff'), glow: hex('#00e5ff') },
  steel: { ...P('#0b0f1a', '#243048', '#5d6f94', '#c9a227', '#fff3b0'), glow: hex('#ffb300') },
  frost: { ...P('#020c1b', '#0f3d6e', '#3aa0d8', '#a8e8ff', '#ffffff'), glow: hex('#7df9ff') },
  ember: { ...P('#140400', '#5a1400', '#c43c00', '#ff9a1f', '#fff2b0'), glow: hex('#ffea00') },
  royal: { ...P('#0d0726', '#2b1a6b', '#5b3fc4', '#e0b13a', '#fff1c2'), glow: hex('#ffd700') },
  jade: { ...P('#02130d', '#0b4f3a', '#1fa37a', '#7fe8c2', '#e8fff6'), glow: hex('#00ffa3') },
  sunset: { ...P('#1d0b29', '#6b1f4f', '#e2554f', '#ffb35c', '#fff0c9'), glow: hex('#ff4fd8') },
  ocean: { ...P('#010a1a', '#063b5c', '#0d8aa8', '#5fe0d6', '#e6fffb'), glow: hex('#00ffd5') },
  candy: { ...P('#2a0f3d', '#7b2c9e', '#ff6fb5', '#ffd1e8', '#ffffff'), glow: hex('#ffe600') },
  midnight: { ...P('#05070f', '#141a33', '#2f3d73', '#8a9be0', '#f0f4ff'), glow: hex('#9dffff') },
  rust: { ...P('#120806', '#4a1f12', '#9c4a21', '#e39b4f', '#ffe7c2'), glow: hex('#ff6a00') },
  aurora: { ...P('#04101f', '#103b5e', '#1fb38a', '#c06bff', '#f2e6ff'), glow: hex('#7dff6b') },
  gold: { ...P('#1a0f00', '#5c3a00', '#b8860b', '#ffd54a', '#fffbe0'), glow: hex('#fff176') },
  blood: { ...P('#050000', '#2b0006', '#6e0012', '#c2183b', '#ff9aa8'), glow: hex('#ff0040') },
  onyx: { ...P("#050505", "#231136", "#5b2a86", "#d4a017", "#fff2b0"), glow: hex("#ff3df2") },
  spirit: { ...P('#06121a', '#16404f', '#3f8fa1', '#a6f0ff', '#ffffff'), glow: hex('#b0ffff') },
};

// which palette each texture folder (or file prefix) gets
const FAMILY = {
  zombie: 'toxic', zombie_villager: 'toxic', skeleton: 'onyx', creeper: 'neon', spider: 'crimson', enderman: 'royal',
  iron_golem: 'steel', snow_golem: 'frost', blaze: 'ember', villager: 'royal', wandering_trader: 'jade', illager: 'blood',
  witch: 'aurora', piglin: 'gold', hoglin: 'rust', slime: 'jade', ghast: 'spirit', phantom: 'midnight', warden: 'aurora',
  wither: 'wither', enderdragon: 'void', guardian: 'ocean', squid: 'ocean', dolphin: 'ocean', turtle: 'jade', axolotl: 'candy',
  fish: 'sunset', frog: 'jade', tadpole: 'jade', bee: 'gold', chicken: 'sunset', cow: 'midnight', pig: 'aurora', sheep: 'frost',
  horse: 'royal', llama: 'sunset', camel: 'gold', cat: 'midnight', wolf: 'frost', fox: 'ember', rabbit: 'candy', parrot: 'aurora',
  panda: 'midnight', bear: 'frost', goat: 'bone', sniffer: 'jade', armadillo: 'rust', bat: 'blood', allay: 'spirit',
  vex: 'spirit', breeze: 'spirit', strider: 'ember', silverfish: 'steel', endermite: 'void', shulker: 'void', creaking: 'blood',
  copper_golem: 'steel', sulfur_cube: 'gold', nautilus: 'ocean', mooshroom: 'blood', trader_llama: 'jade',
};

// textures that are not mobs (blocks, gear, effects) stay untouched
const SKIP_DIRS = new Set(['armorstand', 'banner', 'beacon', 'bed', 'bell', 'boat', 'chest', 'chest_boat', 'conduit', 'cushion',
  'decorated_pot', 'enchantment', 'end_crystal', 'end_portal', 'equipment', 'experience', 'fishing', 'lead_knot', 'minecart',
  'player', 'projectiles', 'shield', 'signs', 'trident', 'sheep_wool']);
const SKIN_FAMILIES = new Set(['villager', 'wandering_trader', 'illager', 'witch']);

const lerp = (a, b, t) => a + (b - a) * t;

function gradient(stops, t) {
  const s = Math.min(stops.length - 1.0001, Math.max(0, t * (stops.length - 1)));
  const i = Math.floor(s);
  const f = s - i;
  return [0, 1, 2].map((k) => lerp(stops[i][k], stops[i + 1][k], f));
}

function hsv(r, g, b) {
  const mx = Math.max(r, g, b);
  const mn = Math.min(r, g, b);
  const d = mx - mn;
  let h = 0;
  if (d) {
    if (mx === r) h = ((g - b) / d) % 6;
    else if (mx === g) h = (b - r) / d + 2;
    else h = (r - g) / d + 4;
    h *= 60;
    if (h < 0) h += 360;
  }
  return [h, mx ? d / mx : 0, mx / 255];
}

function isSkin(r, g, b) {
  const [h, s, v] = hsv(r, g, b);
  return h >= 8 && h <= 42 && s >= 0.18 && s <= 0.72 && v >= 0.35;
}

function retexture(img, palette, keepSkin) {
  const { data } = img;
  // normalise luminance over the opaque pixels so every texture uses the whole gradient
  let lo = 255;
  let hi = 0;
  for (let i = 0; i < data.length; i += 4) {
    if (data[i + 3] < 8) continue;
    const l = 0.299 * data[i] + 0.587 * data[i + 1] + 0.114 * data[i + 2];
    lo = Math.min(lo, l);
    hi = Math.max(hi, l);
  }
  const span = Math.max(24, hi - lo);
  for (let i = 0; i < data.length; i += 4) {
    if (data[i + 3] === 0) continue;
    const [r, g, b] = [data[i], data[i + 1], data[i + 2]];
    if (keepSkin && isSkin(r, g, b)) {
      data[i] = Math.min(255, r * 1.04 + 4);
      data[i + 1] = g;
      data[i + 2] = Math.max(0, b * 0.96);
      continue;
    }
    const [, sat, val] = hsv(r, g, b);
    const l = 0.299 * r + 0.587 * g + 0.114 * b;
    const t = Math.pow((l - lo) / span, 0.9);
    let c = gradient(palette.stops, t);
    // vivid, bright pixels (eyes, glowing parts) become the neon accent
    if (sat > 0.55 && val > 0.7) c = c.map((v, k) => lerp(v, palette.glow[k], 0.75));
    data[i] = Math.round(c[0]);
    data[i + 1] = Math.round(c[1]);
    data[i + 2] = Math.round(c[2]);
  }
  return img;
}

function familyFor(rel) {
  const parts = rel.split('/');
  const dir = parts[0];
  const file = path.basename(rel, '.png');
  for (const key of [file, `${dir}_${file}`, dir]) if (FAMILY[key]) return key;
  for (const key of Object.keys(FAMILY)) if (file.startsWith(key)) return key;
  return null;
}

const DEFAULT_ORDER = Object.keys(PALETTES);
let made = 0;
let skipped = 0;
const usage = {};
function walk(dir) {
  for (const name of fs.readdirSync(dir)) {
    const full = path.join(dir, name);
    const rel = path.relative(SRC, full).split(path.sep).join('/');
    if (fs.statSync(full).isDirectory()) {
      if (SKIP_DIRS.has(name) && !rel.includes('/')) { skipped++; continue; }
      if (rel === 'sheep/wool' || name === 'wool' || rel.startsWith('sheep/wool')) { skipped++; continue; }
      walk(full);
      continue;
    }
    if (!name.endsWith('.png')) continue;
    const top = rel.split('/')[0];
    if (SKIP_DIRS.has(top)) continue;
    const fam = familyFor(rel);
    let key = fam ? FAMILY[fam] : DEFAULT_ORDER[[...rel].reduce((a, ch) => a + ch.charCodeAt(0), 0) % DEFAULT_ORDER.length];
    // sheep wool layers are dyed by the game; recolouring them would break dye colours
    if (/wool|_undercoat|_overlay/.test(name) && top === 'sheep') continue;
    let img;
    try { img = decode(fs.readFileSync(full)); } catch (e) { console.error('skip', rel, e.message); continue; }
    retexture(img, PALETTES[key], SKIN_FAMILIES.has(fam) || SKIN_FAMILIES.has(top));
    const dest = path.join(OUT, 'assets/minecraft/textures/entity', rel);
    fs.mkdirSync(path.dirname(dest), { recursive: true });
    fs.writeFileSync(dest, encode(img));
    if (fs.existsSync(full + '.mcmeta')) fs.copyFileSync(full + '.mcmeta', dest + '.mcmeta');
    usage[key] = (usage[key] || 0) + 1;
    made++;
  }
}
walk(SRC);
console.log(`retextured ${made} mob textures, skipped ${skipped} non-mob folders`);
console.log(Object.entries(usage).map(([k, v]) => `${k}:${v}`).join(' '));
