// Gives villagers (and the wandering trader) an Indian look: warm brown skin, dark eyes, black hair and a
// moustache on adults, and clothing recoloured into kurta, saffron, maroon, peacock and other festive palettes,
// with a pagdi (turban) on some village types. Reads the vanilla textures from src/ and writes into mobs/,
// so it must run before monsters.js and package.js.
// Usage: node indian.js
'use strict';
const fs = require('fs');
const path = require('path');
const { decode, encode } = require('./png');

const WORK = path.resolve(__dirname, '..');
const SRC = path.join(WORK, 'src', 'assets', 'minecraft', 'textures', 'entity');
const OUT = path.join(WORK, 'mobs', 'assets', 'minecraft', 'textures', 'entity');

const hex = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16));

// Vanilla villager skin tones and the main tone everything is scaled from.
const SKIN = new Set(['#be886c', '#b78272', '#b37b62', '#905e43', '#75472f', '#774235', '#a36b4d', '#b57b67', '#bd8b72', '#b07a68']);
const SKIN_MAIN = hex('#be886c');
const SKIN_TARGET = hex('#8a573a');
const EYE_GREEN = '#009611';
const EYE_NEW = hex('#3a2212');
const HAIR = hex('#17110d');
const HAIR_SHINE = hex('#2b221c');
const MOUSTACHE = hex('#120c08');

// Four-stop gradient maps (dark to light) applied by luminance to clothing pixels.
const PALETTES = {
  kurta: ['#4b3d30', '#a8977d', '#e6dac4', '#fffaf0'],
  saffron: ['#4f1904', '#ad430b', '#ee8a25', '#ffd884'],
  mustard: ['#352c06', '#83700f', '#d6b52f', '#fff09d'],
  maroon: ['#26050d', '#6a1222', '#a3303a', '#e9a59b'],
  bottle: ['#0a2111', '#1e572c', '#3f984f', '#c0e8a8'],
  peacock: ['#03232a', '#0a5c68', '#14a19f', '#9ff0de'],
  indigo: ['#0c1130', '#212e78', '#4862c6', '#bac6ff'],
  gamchha: ['#380907', '#991c15', '#df523a', '#ffdcc6'],
  scholar: ['#191330', '#3b316e', '#d8cda5', '#fff6df'],
  smith: ['#19191d', '#47474f', '#c6992c', '#ffe089'],
  butcher: ['#470c0c', '#b02121', '#efe5da', '#ffffff'],
  teal: ['#0d2a33', '#1c6476', '#e6d5a7', '#fff6e0'],
  river: ['#0a223f', '#1a548f', '#7ec0e7', '#e6f6ff'],
  leaf: ['#29200f', '#5e6a22', '#b8c35b', '#f2f7c7'],
  leather: ['#2d150a', '#793e17', '#c8772e', '#f6c98d'],
  stone: ['#292121', '#695454', '#c6a69f', '#f3e3dc'],
  rani: ['#2b0923', '#891e6b', '#df59a7', '#ffd0ea'],
  neon: ['#092910', '#1e7929', '#5ae26a', '#e0ffe0'],
};
const TYPE_PALETTE = { plains: 'kurta', desert: 'saffron', savanna: 'mustard', snow: 'maroon', swamp: 'bottle', jungle: 'peacock', taiga: 'indigo' };
const PROFESSION_PALETTE = {
  farmer: 'gamchha', librarian: 'scholar', cleric: 'saffron', armorer: 'smith', weaponsmith: 'smith', toolsmith: 'smith',
  butcher: 'butcher', cartographer: 'teal', fisherman: 'river', fletcher: 'leaf', leatherworker: 'leather', mason: 'stone',
  shepherd: 'rani', nitwit: 'neon',
};
// Village types that get a pagdi drawn on the hat layer (desert already has a head wrap in vanilla).
const TURBANS = { plains: ['#c8321e', '#f2a23a'], taiga: ['#e0b020', '#c2271c'], savanna: ['#d8431c', '#ffffff'], jungle: ['#e6497a', '#f6c542'] };

const read = (rel) => decode(fs.readFileSync(path.join(SRC, rel)));
function write(rel, img) {
  const file = path.join(OUT, rel);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, encode(img));
}
const key = (d, i) => '#' + [0, 1, 2].map((k) => d[i + k].toString(16).padStart(2, '0')).join('');
const lum = (d, i) => (0.299 * d[i] + 0.587 * d[i + 1] + 0.114 * d[i + 2]) / 255;
const clamp = (v) => Math.max(0, Math.min(255, Math.round(v)));

function setPx(img, x, y, rgb) {
  const i = (y * img.width + x) * 4;
  img.data[i] = rgb[0]; img.data[i + 1] = rgb[1]; img.data[i + 2] = rgb[2]; img.data[i + 3] = 255;
}

function gradient(stops, t) {
  const cols = stops.map(hex);
  const pos = Math.max(0, Math.min(1, t)) * (cols.length - 1);
  const a = Math.floor(Math.min(pos, cols.length - 2));
  const f = pos - a;
  return [0, 1, 2].map((k) => clamp(cols[a][k] + (cols[a + 1][k] - cols[a][k]) * f));
}

// Recolours skin and eyes; everything else that is opaque is clothing and gets the gradient map (if one is given).
function recolour(img, paletteName) {
  const d = img.data;
  let lo = 1;
  let hi = 0;
  const cloth = [];
  for (let i = 0; i < d.length; i += 4) {
    if (d[i + 3] < 10) continue;
    const k = key(d, i);
    if (SKIN.has(k)) {
      for (let c = 0; c < 3; c++) d[i + c] = clamp(d[i + c] * (SKIN_TARGET[c] / SKIN_MAIN[c]));
    } else if (k === EYE_GREEN) {
      d[i] = EYE_NEW[0]; d[i + 1] = EYE_NEW[1]; d[i + 2] = EYE_NEW[2];
    } else if (paletteName) {
      const l = lum(d, i);
      lo = Math.min(lo, l);
      hi = Math.max(hi, l);
      cloth.push([i, l]);
    }
  }
  if (!paletteName) return;
  const span = Math.max(0.05, hi - lo);
  for (const [i, l] of cloth) {
    const rgb = gradient(PALETTES[paletteName], (l - lo) / span);
    d[i] = rgb[0]; d[i + 1] = rgb[1]; d[i + 2] = rgb[2];
  }
}

// Adult villager head (8x10x8 box at uv 0,0): top 8..16 x 0..8, sides/front/back on rows 8..17.
function addHairAndMoustache(img) {
  for (let y = 0; y < 8; y++) for (let x = 8; x < 16; x++) setPx(img, x, y, (x + y) % 5 === 0 ? HAIR_SHINE : HAIR);
  for (let x = 8; x < 16; x++) setPx(img, x, 8, HAIR); // hairline on the forehead
  for (let y = 8; y < 11; y++) {
    for (let x = 0; x < 8; x++) setPx(img, x, y, HAIR); // right side
    for (let x = 16; x < 24; x++) setPx(img, x, y, HAIR); // left side
  }
  for (let y = 8; y < 13; y++) for (let x = 24; x < 32; x++) setPx(img, x, y, (x + y) % 4 === 0 ? HAIR_SHINE : HAIR); // back
  addMoustache(img);
}

function addMoustache(img) {
  // Handlebar moustache: beside the nose on row 15, curling down at the ends, plus the bottom of the nose front.
  for (const x of [9, 10, 13, 14]) setPx(img, x, 15, MOUSTACHE);
  for (const x of [9, 14]) setPx(img, x, 16, MOUSTACHE);
  for (const x of [26, 27]) setPx(img, x, 5, MOUSTACHE);
}

// Pagdi on the hat layer (8x10x8 box at uv 32,0): wrapped stripes over the top and the upper rows of every side.
function addTurban(img, [main, stripe]) {
  const m = hex(main);
  const s = hex(stripe);
  const shade = m.map((v) => clamp(v * 0.72));
  for (let y = 0; y < 8; y++) for (let x = 40; x < 48; x++) setPx(img, x, y, (x + 2 * y) % 6 < 2 ? s : m);
  for (let y = 8; y < 13; y++) {
    for (let x = 32; x < 64; x++) {
      const band = (x + y * 2) % 7;
      setPx(img, x, y, y === 12 ? shade : band < 2 ? s : m);
    }
  }
  // folded crest on the front of the turban
  for (const [x, y] of [[43, 9], [44, 9], [43, 10], [44, 10], [44, 8]]) setPx(img, x, y, s);
}

let count = 0;
function paint(rel, palette, extra) {
  const img = read(rel);
  recolour(img, palette);
  if (extra) extra(img);
  write(rel, img);
  count++;
}

paint('villager/villager.png', 'kurta', addHairAndMoustache);
paint('villager/villager_baby.png', 'kurta');
for (const [type, pal] of Object.entries(TYPE_PALETTE)) {
  paint(`villager/type/${type}.png`, pal, TURBANS[type] ? (img) => addTurban(img, TURBANS[type]) : null);
  paint(`villager/baby/${type}.png`, pal);
}
for (const [prof, pal] of Object.entries(PROFESSION_PALETTE)) paint(`villager/profession/${prof}.png`, pal);
paint('wandering_trader/wandering_trader.png', 'peacock', addMoustache); // the hood and scarf already cover the head
console.log(`indian villager textures written: ${count}`);
