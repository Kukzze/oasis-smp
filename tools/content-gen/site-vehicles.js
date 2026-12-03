// Exports the vehicles to the website: merges every vehicle recipe into oasis-site/data/recipes.json (replacing
// earlier vehicle entries, keeping everything else) and copies the vehicle icons. Vanilla ingredient icons that the
// site lacks are rendered with the helpers from site.js. Run after vehicles.js. Usage: node site-vehicles.js
'use strict';
const fs = require('fs');
const path = require('path');
const vm = require('vm');

const ROOT = path.resolve(__dirname, '..');
const SITE = path.resolve(ROOT, '..', '..', 'oasis-site');
const ICONS = path.join(SITE, 'icons');
const RECIPES = path.join(SITE, 'data', 'recipes.json');
const RECIPE_DIR = path.join(ROOT, 'dp', 'data', 'voidsmp', 'recipe', 'vehicles');
const VICONS = path.join(ROOT, 'vehicle-icons');
const META = JSON.parse(fs.readFileSync(path.join(ROOT, 'vehicles-meta.json'), 'utf8'));

// Reuse the icon helpers from site.js (everything before its helpers section) without running its export.
function iconHelpers() {
  const src = fs.readFileSync(path.join(__dirname, 'site.js'), 'utf8');
  const head = src.slice(0, src.indexOf('// ------------------------------------------------------------------ helpers'));
  const sandbox = { require: (m) => require(m.startsWith('.') ? path.join(__dirname, m) : m), __dirname, module: {}, Buffer };
  vm.runInNewContext(`${head}\nthis.out = { vanillaIcon, A, jar, decode, scaled };`, sandbox, { filename: 'site.js' });
  return sandbox.out;
}

const COLORS = { black: '#000000', dark_blue: '#0000AA', dark_green: '#00AA00', dark_aqua: '#00AAAA', dark_red: '#AA0000', dark_purple: '#AA00AA', gold: '#FFAA00', gray: '#AAAAAA', dark_gray: '#555555', blue: '#5555FF', green: '#55FF55', aqua: '#55FFFF', red: '#FF5555', light_purple: '#FF55FF', yellow: '#FFFF55', white: '#FFFFFF' };
const hexOf = (c) => (c && c.startsWith('#') ? c : COLORS[c] || '#FFFFFF');
const plainId = (id) => id.replace('minecraft:', '');

// crafting parts on survival-unobtainable bases show as the part they stand for
const PARTS = {
  debug_stick: { icon: 'voidsmp_asura_shard', name: 'Asura Shard' },
  jigsaw: { icon: 'voidsmp_mahisha_shringa', name: 'Mahisha Shringa (Mahishasura drop)' },
  structure_block: { icon: 'voidsmp_chandrahas_ratna', name: 'Chandrahas Ratna (Ravana drop)' },
  command_block_minecart: { icon: 'voidsmp_vehicle_engine', name: 'Vehicle Engine' },
};
// the v5 cores keep the names and icons site.js gives them
const existing = JSON.parse(fs.readFileSync(RECIPES, 'utf8'));
for (const r of existing) {
  for (const c of [...(r.grid || []).flat(), ...(r.items || [])]) {
    if (c && c.icon && !PARTS[c.id] && ['command_block', 'chain_command_block', 'repeating_command_block', 'test_block', 'test_instance_block'].includes(c.id)) PARTS[c.id] = { icon: c.icon, name: c.name };
  }
}
const neededIcons = new Set();
function cell(ing) {
  if (!ing) return null;
  if (ing.startsWith('#')) throw new Error('no site mapping for tag ' + ing);
  const id = plainId(ing);
  if (PARTS[id]) return { id, ...PARTS[id] };
  neededIcons.add(id);
  return { id };
}

const entries = [];
for (const file of fs.readdirSync(RECIPE_DIR).filter((f) => f.endsWith('.json')).sort()) {
  const id = file.slice(0, -5);
  const r = JSON.parse(fs.readFileSync(path.join(RECIPE_DIR, file), 'utf8'));
  const c = r.result.components;
  const name = c['minecraft:custom_name'];
  const entry = {
    key: id,
    group: (META[id] && META[id].group) || 'Vehicles',
    name: name.text,
    color: hexOf(name.color),
    icon: `voidsmp_${id}`,
    count: r.result.count || 1,
    lore: (c['minecraft:lore'] || []).map((l) => ({ t: l.text, c: hexOf(l.color) })),
    type: r.type.replace('minecraft:', ''),
    grid: [0, 1, 2].map((y) => [0, 1, 2].map((x) => {
      const ch = (r.pattern[y] || '')[x];
      return ch && ch !== ' ' ? cell(r.key[ch]) : null;
    })),
    veh: 1,
  };
  entries.push(entry);
}

fs.mkdirSync(ICONS, { recursive: true });
let made = 0;
for (const e of entries) {
  const src = path.join(VICONS, `${e.key}.png`);
  if (!fs.existsSync(src)) throw new Error('missing vehicle icon ' + src);
  fs.copyFileSync(src, path.join(ICONS, `${e.icon}.png`));
  made++;
}
const todo = [...neededIcons].filter((id) => !fs.existsSync(path.join(ICONS, `minecraft_${id}.png`)));
if (todo.length) {
  const { vanillaIcon, A, jar, decode, scaled } = iconHelpers();
  // items drawn by special renderers fall back to their item or block texture
  const flat = (id) => { const raw = jar(`assets/minecraft/textures/item/${id}.png`) || jar(`assets/minecraft/textures/block/${id}.png`); return raw ? scaled(decode(raw)) : null; };
  const missing = [];
  for (const id of todo) {
    const img = vanillaIcon(id) || flat(id);
    if (!img) { missing.push(id); continue; }
    fs.writeFileSync(path.join(ICONS, `minecraft_${id}.png`), A.encodePng(img));
    made++;
  }
  if (missing.length) throw new Error('could not render icons for: ' + missing.join(', '));
}

const merged = [...existing.filter((r) => !r.veh), ...entries];
fs.writeFileSync(RECIPES, JSON.stringify(merged) + '\n');
console.log(`site: ${entries.length} vehicle recipes, ${merged.length} total, ${made} icons written`);
