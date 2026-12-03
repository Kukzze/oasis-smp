// Exports the v5 arsenal to the website: merges every v5 recipe into oasis-site/data/recipes.json (replacing earlier
// v5 entries, keeping everything else) and writes 64x64 icons for v5 items and any vanilla ingredient that lacks one.
// Run after v5.js. Usage: node site.js
'use strict';
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');
const PNG = require('../../rp-work/gen/png.js');
const A = require('./v5art.js');

const ROOT = path.resolve(__dirname, '..');
const SITE = path.resolve(ROOT, '..', '..', 'oasis-site');
const ICONS = path.join(SITE, 'icons');
const RECIPES = path.join(SITE, 'data', 'recipes.json');
const DD = path.join(ROOT, 'dp', 'data', 'voidsmp');
const TEX = path.join(ROOT, 'rp', 'assets', 'voidsmp', 'textures', 'item', 'v5');
const { ids: IDS } = JSON.parse(fs.readFileSync(path.join(ROOT, 'v5-manifest.json'), 'utf8'));
const META = JSON.parse(fs.readFileSync(path.join(ROOT, 'v5-meta.json'), 'utf8'));

// ------------------------------------------------------------------ client jar
const jar = (() => {
  const buf = fs.readFileSync(path.resolve(ROOT, '..', 'rp-work', 'client.jar'));
  let eocd = buf.length - 22;
  while (buf.readUInt32LE(eocd) !== 0x06054b50) eocd--;
  const count = buf.readUInt16LE(eocd + 10);
  let off = buf.readUInt32LE(eocd + 16);
  const map = new Map();
  for (let i = 0; i < count; i++) {
    const nlen = buf.readUInt16LE(off + 28);
    map.set(buf.toString('utf8', off + 46, off + 46 + nlen), { method: buf.readUInt16LE(off + 10), csize: buf.readUInt32LE(off + 20), local: buf.readUInt32LE(off + 42) });
    off += 46 + nlen + buf.readUInt16LE(off + 30) + buf.readUInt16LE(off + 32);
  }
  const read = (name) => {
    const e = map.get(name);
    if (!e) return null;
    const start = e.local + 30 + buf.readUInt16LE(e.local + 26) + buf.readUInt16LE(e.local + 28);
    const data = buf.subarray(start, start + e.csize);
    return e.method === 8 ? zlib.inflateRawSync(data) : Buffer.from(data);
  };
  return read;
})();

// decode a PNG into an image, applying grayscale tRNS keys and keeping only the first animation frame
function decode(raw) {
  const p = PNG.decode(raw);
  const trns = raw.indexOf('tRNS');
  if (raw[25] === 0 && trns > 0) {
    const key = raw.readUInt16BE(trns + 4) * (raw[24] === 16 ? 1 / 257 : 255 / ((1 << raw[24]) - 1));
    for (let i = 0; i < p.data.length; i += 4) if (Math.abs(p.data[i] - key) < 0.5) p.data[i + 3] = 0;
  }
  const w = p.width; const h = Math.min(p.height, p.width);
  const img = A.canvas(w, h);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) { const i = (y * w + x) * 4; A.put(img, x, y, [p.data[i], p.data[i + 1], p.data[i + 2], p.data[i + 3]]); }
  return img;
}
function scaled(img, size = 64) {
  const out = A.canvas(size, size);
  for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) A.put(out, x, y, A.get(img, Math.floor((x * img.w) / size), Math.floor((y * img.h) / size)));
  return out;
}
// an isometric block icon from top and side textures
function isometric(top, side) {
  const out = A.canvas(64, 64);
  const sample = (img, u, v, shade) => {
    const c = A.get(img, Math.min(img.w - 1, Math.max(0, Math.floor(u * img.w))), Math.min(img.h - 1, Math.max(0, Math.floor(v * img.h))));
    return [Math.round(c[0] * shade), Math.round(c[1] * shade), Math.round(c[2] * shade), c[3]];
  };
  for (let y = 0; y < 64; y++) {
    for (let x = 0; x < 64; x++) {
      const px = x + 0.5; const py = y + 0.5;
      const a = (px - 32) / 28; const b = (py - 2) / 14;
      const u = (a + b) / 2; const v = (b - a) / 2;
      if (u >= 0 && u <= 1 && v >= 0 && v <= 1) { A.put(out, x, y, sample(top, u, v, 1)); continue; }
      if (px >= 4 && px < 32) {
        const s = (px - 4) / 28; const t = (py - 16 - s * 14) / 32;
        if (t >= 0 && t <= 1) A.put(out, x, y, sample(side, s, t, 0.78));
      } else if (px >= 32 && px <= 60) {
        const s = (px - 32) / 28; const t = (py - 30 + s * 14) / 32;
        if (t >= 0 && t <= 1) A.put(out, x, y, sample(side, s, t, 0.6));
      }
    }
  }
  return out;
}
// resolve a vanilla item icon through its item definition and model chain
function vanillaIcon(id) {
  const def = jar(`assets/minecraft/items/${id}.json`);
  if (!def) return null;
  let model = JSON.parse(def).model;
  while (model && model.type !== 'minecraft:model') model = model.fallback || model.model || (model.cases && model.cases[0].model) || (model.entries && model.entries[0].model) || model.on_false;
  if (!model) return null;
  const textures = {};
  let ref = model.model;
  while (ref) {
    const raw = jar(`assets/minecraft/models/${ref.replace('minecraft:', '')}.json`);
    if (!raw) break;
    const m = JSON.parse(raw);
    for (const [k, v] of Object.entries(m.textures || {})) if (!(k in textures)) textures[k] = v;
    ref = m.parent && !m.parent.startsWith('builtin/') ? m.parent : null;
  }
  const load = (t) => {
    while (t && typeof t === 'object') t = t.sprite;
    while (t && t.startsWith('#')) { t = textures[t.slice(1)]; if (t && typeof t === 'object') t = t.sprite; }
    if (!t) return null;
    const raw = jar(`assets/minecraft/textures/${t.replace('minecraft:', '')}.png`);
    return raw ? decode(raw) : null;
  };
  if (textures.layer0) return scaled(load(textures.layer0));
  const top = load(textures.top || textures.end || textures.all || textures.particle);
  const side = load(textures.side || textures.front || textures.all || textures.particle);
  if (!top || !side) return null;
  return isometric(top, side);
}

// ------------------------------------------------------------------ helpers
const COLORS = { black: '#000000', dark_blue: '#0000AA', dark_green: '#00AA00', dark_aqua: '#00AAAA', dark_red: '#AA0000', dark_purple: '#AA00AA', gold: '#FFAA00', gray: '#AAAAAA', dark_gray: '#555555', blue: '#5555FF', green: '#55FF55', aqua: '#55FFFF', red: '#FF5555', light_purple: '#FF55FF', yellow: '#FFFF55', white: '#FFFFFF' };
const hexOf = (c) => (c && c.startsWith('#') ? c : COLORS[c] || '#FFFFFF');
const plainId = (id) => id.replace('minecraft:', '');
const roman = (n) => ['', 'I', 'II', 'III', 'IV', 'V', 'VI', 'VII', 'VIII', 'IX', 'X'][n] || String(n);
const pretty = (id) => id.replace(/_/g, ' ').replace(/\b./g, (c) => c.toUpperCase());

// crafting parts on survival-unobtainable bases show as the part they stand for
const PARTS = {
  debug_stick: { icon: 'voidsmp_asura_shard', name: 'Asura Shard' },
  jigsaw: { icon: 'voidsmp_mahisha_shringa', name: 'Mahisha Shringa (Mahishasura drop)' },
  structure_block: { icon: 'voidsmp_chandrahas_ratna', name: 'Chandrahas Ratna (Ravana drop)' },
};
const recipeOf = (id) => JSON.parse(fs.readFileSync(path.join(DD, 'recipe', 'v5', id + '.json'), 'utf8'));
for (const id of IDS) {
  const base = plainId(recipeOf(id).result.id);
  if (['command_block', 'chain_command_block', 'repeating_command_block', 'test_block', 'test_instance_block'].includes(base)) {
    PARTS[base] = { icon: `voidsmp_${id}`, name: recipeOf(id).result.components['minecraft:custom_name'].text };
  }
}
const TAGS = { '#minecraft:planks': { id: 'oak_planks', any: 'planks' } };
const neededIcons = new Set();
function cell(ing) {
  if (!ing) return null;
  if (ing.startsWith('#')) {
    if (!TAGS[ing]) throw new Error('no site mapping for tag ' + ing);
    neededIcons.add(TAGS[ing].id);
    return { ...TAGS[ing] };
  }
  const id = plainId(ing);
  if (PARTS[id]) return { id, ...PARTS[id] };
  neededIcons.add(id);
  return { id };
}

// ------------------------------------------------------------------ build entries
const entries = [];
for (const id of IDS) {
  const r = recipeOf(id);
  const c = r.result.components;
  const name = c['minecraft:custom_name'];
  const entry = {
    key: id,
    group: META[id].group,
    name: name.text,
    color: hexOf(name.color),
    icon: `voidsmp_${id}`,
    count: r.result.count || 1,
    lore: (c['minecraft:lore'] || []).map((l) => ({ t: l.text, c: hexOf(l.color) })),
    type: r.type.replace('minecraft:', ''),
  };
  if (r.type === 'minecraft:crafting_shaped') {
    entry.grid = [0, 1, 2].map((y) => [0, 1, 2].map((x) => {
      const ch = (r.pattern[y] || '')[x];
      return ch && ch !== ' ' ? cell(r.key[ch]) : null;
    }));
  } else entry.items = r.ingredients.map(cell);
  for (const m of c['minecraft:attribute_modifiers'] || []) {
    const t = m.type.replace('minecraft:', '');
    if (t === 'attack_damage' && m.slot === 'mainhand' && m.id.endsWith('_attack_damage')) entry.damage = +(m.amount + 1).toFixed(2);
    if (t === 'attack_speed' && m.slot === 'mainhand' && m.id.endsWith('_attack_speed')) entry.speed = +(m.amount + 4).toFixed(2);
    if (t === 'armor') entry.armor = m.amount;
    if (t === 'armor_toughness') entry.toughness = m.amount;
  }
  const ench = Object.entries(c['minecraft:enchantments'] || {}).filter(([k]) => k.startsWith('minecraft:')).map(([k, lv]) => `${pretty(plainId(k))} ${roman(lv)}`);
  if (ench.length) entry.ench = ench;
  entries.push(entry);
}

// ------------------------------------------------------------------ icons
fs.mkdirSync(ICONS, { recursive: true });
let made = 0;
for (const id of IDS) {
  fs.writeFileSync(path.join(ICONS, `voidsmp_${id}.png`), A.encodePng(scaled(decode(fs.readFileSync(path.join(TEX, id + '.png'))))));
  made++;
}
const missing = [];
for (const id of neededIcons) {
  const file = path.join(ICONS, `minecraft_${id}.png`);
  if (fs.existsSync(file)) continue;
  const img = vanillaIcon(id);
  if (!img) { missing.push(id); continue; }
  fs.writeFileSync(file, A.encodePng(img));
  made++;
}
if (missing.length) throw new Error('could not render icons for: ' + missing.join(', '));

// ------------------------------------------------------------------ merge into recipes.json
const v5 = new Set(IDS);
const current = JSON.parse(fs.readFileSync(RECIPES, 'utf8')).filter((r) => !r.v5);
for (const e of entries) e.v5 = 1;
const merged = [...current, ...entries];
fs.writeFileSync(RECIPES, JSON.stringify(merged) + '\n');
console.log(`site: ${entries.length} v5 recipes, ${merged.length} total, ${made} icons written`);
