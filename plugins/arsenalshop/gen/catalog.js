// Builds the ArsenalShop catalog from the voidsmp_arsenal datapack: every single-item give function becomes a
// shop entry with the exact item string, a category and a buy price derived from its crafting recipe.
// Prices are 1.5x the shop cost of the ingredients, so buying is always dearer than crafting and nothing can be
// sold back. Usage: node catalog.js [--deploy]   (--deploy also writes smp/plugins/ArsenalShop/catalog.json)
'use strict';
const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '..', '..', '..');
const SMP = path.join(ROOT, 'smp');
const DD = path.join(SMP, 'world', 'datapacks', 'voidsmp_arsenal', 'data', 'voidsmp');
const GIVE = path.join(DD, 'function', 'give');
const RECIPES = path.join(DD, 'recipe');
const SHOPS = path.join(SMP, 'plugins', 'EconomyShopGUI', 'shops');
const META = JSON.parse(fs.readFileSync(path.join(SMP, 'custom', 'v5-meta.json'), 'utf8'));
const OUT = path.resolve(__dirname, '..', 'src', 'main', 'resources', 'catalog.json');

const MARKUP = 1.5;
const MIN_PRICE = 50;
// boss drops and other parts with no crafting recipe
const FIXED = { mahisha_shringa: 30000, chandrahas_ratna: 40000 };
// vanilla items the server shop does not sell, valued by hand
const EXTRA = {
  nether_star: 25000, dragon_egg: 100000, elytra: 30000, heavy_core: 15000, totem_of_undying: 4000, trident: 3000,
  netherite_upgrade_smithing_template: 6000, enchanted_golden_apple: 8000, dragon_head: 20000, wither_skeleton_skull: 3000,
  echo_shard: 400, disc_fragment_5: 600, recovery_compass: 800, heart_of_the_sea: 4000, nautilus_shell: 300,
  shulker_shell: 600, phantom_membrane: 60, ghast_tear: 120, breeze_rod: 120, ominous_trial_key: 1500, trial_key: 300,
  sniffer_egg: 2000, armadillo_scute: 40, turtle_scute: 60, blaze_rod: 60, wind_charge: 30, mace: 30000,
  experience_bottle: 50, clock: 40, golden_apple: 300, enchanted_book: 300, creaking_heart: 400, resin_clump: 10,
};

// ------------------------------------------------------------------ shop prices
const shopPrice = new Map();
const sellPrice = new Map();
(function walk(d) {
  for (const e of fs.readdirSync(d, { withFileTypes: true })) {
    const f = path.join(d, e.name);
    if (e.isDirectory()) { walk(f); continue; }
    if (!f.endsWith('.yml')) continue;
    let mat = null;
    for (const line of fs.readFileSync(f, 'utf8').split(/\r?\n/)) {
      let m = /^\s+material:\s*"?([A-Za-z_]+)"?\s*$/.exec(line);
      if (m) { mat = m[1].toLowerCase(); continue; }
      m = /^\s+buy:\s*([\d.]+)/.exec(line);
      if (m && mat && !shopPrice.has(mat)) shopPrice.set(mat, +m[1]);
      m = /^\s+sell:\s*([\d.]+)/.exec(line);
      // the highest sell price wins when a material is listed more than once
      if (m && mat) sellPrice.set(mat, Math.max(sellPrice.get(mat) || 0, +m[1]));
    }
  }
})(SHOPS);

// ------------------------------------------------------------------ recipes and give functions
const readJson = (f) => JSON.parse(fs.readFileSync(f, 'utf8'));
const recipeFiles = [];
(function walk(d) {
  for (const e of fs.readdirSync(d, { withFileTypes: true })) {
    const f = path.join(d, e.name);
    if (e.isDirectory()) walk(f); else recipeFiles.push(f);
  }
})(RECIPES);

const keyOf = (cd) => {
  if (!cd) return null;
  if (typeof cd.voidsmp === 'string') return cd.voidsmp;
  const pbv = cd.PublicBukkitValues;
  if (pbv && pbv['voidsmp:vehicle']) return 'vehicle:' + pbv['voidsmp:vehicle'];
  return null;
};
const recipeByKey = new Map();
const recipeDir = new Map();
for (const f of recipeFiles) {
  const r = readJson(f);
  if (!/crafting_shape|smithing_transform|crafting_transmute/.test(r.type) || !r.result) continue;
  const k = keyOf(r.result.components && r.result.components['minecraft:custom_data']);
  if (!k || recipeByKey.has(k)) continue;
  recipeByKey.set(k, r);
  recipeDir.set(k, path.relative(RECIPES, path.dirname(f)).replace(/\\/g, '/'));
}

const items = [];
const vehicleGroup = new Map();
for (const f of fs.readdirSync(path.join(GIVE, 'vehicles'))) {
  if (f === 'all.mcfunction') continue;
  const group = f.replace('.mcfunction', '');
  for (const line of fs.readFileSync(path.join(GIVE, 'vehicles', f), 'utf8').split(/\r?\n/)) {
    const m = /give\/(\w+)$/.exec(line.trim());
    if (m) vehicleGroup.set(m[1], group);
  }
}
for (const f of fs.readdirSync(GIVE).sort()) {
  if (!f.endsWith('.mcfunction')) continue;
  const lines = fs.readFileSync(path.join(GIVE, f), 'utf8').split(/\r?\n/).filter((l) => l.trim());
  if (lines.length !== 1 || !lines[0].startsWith('give @s ')) continue;
  const m = /^give @s (.+) (\d+)$/.exec(lines[0]);
  if (!m) throw new Error('cannot parse ' + f);
  const id = f.replace('.mcfunction', '');
  const item = m[1];
  const cdMatch = /minecraft:custom_data=(\{.*?\})(?:,minecraft:|\]$)/.exec(item);
  let key = null;
  if (cdMatch) {
    try { key = keyOf(JSON.parse(cdMatch[1])); } catch { /* SNBT that is not JSON */ }
  }
  if (!key) {
    const v = /"voidsmp:vehicle":"(\w+)"/.exec(item);
    const s = /"voidsmp":"(\w+)"/.exec(item);
    key = v ? 'vehicle:' + v[1] : s ? s[1] : id;
  }
  const name = /minecraft:custom_name=\{"text":"((?:[^"\\]|\\.)*)"/.exec(item);
  items.push({ id, key, item, count: +m[2], name: name ? JSON.parse('"' + name[1] + '"') : id });
}

// ------------------------------------------------------------------ categories
const PRETTY = {
  aircraft: 'Aircraft', auto_rickshaws: 'Auto Rickshaws', bikes: 'Bikes', boats: 'Boats', cars: 'Cars',
  hover_cars: 'Hover Cars', karts: 'Karts', mythic_flyers: 'Mythic Flyers', off_road: 'Off-Road',
  sports_cars: 'Sports Cars', tanks: 'Tanks', trucks: 'Trucks', vehicle_parts: 'Vehicle Parts',
};
for (const it of items) {
  if (vehicleGroup.has(it.id)) { it.shop = 'garage'; it.category = PRETTY[vehicleGroup.get(it.id)] || vehicleGroup.get(it.id); continue; }
  it.shop = 'arsenal';
  if (META[it.id]) it.category = META[it.id].group.replace(/^Guns: (.)/, (_, c) => 'Guns: ' + c.toUpperCase());
  else it.category = 'Classic Arsenal';
}

// ------------------------------------------------------------------ prices
// survival-unobtainable bases stand for a custom part; value them as that part
const byId = new Map(items.map((it) => [it.id, it]));
const baseOf = (it) => /^([a-z0-9_:]+)\[/.exec(it.item)[1].replace('minecraft:', '');
const PART_BASES = new Set(['debug_stick', 'jigsaw', 'structure_block', 'command_block', 'chain_command_block', 'repeating_command_block', 'test_block', 'test_instance_block', 'command_block_minecart']);
const partFor = new Map();
for (const it of items) {
  const b = baseOf(it);
  if (PART_BASES.has(b) && !partFor.has(b)) partFor.set(b, it.id);
}

const missing = new Set();
const tagFirst = (tag) => {
  const t = tag.replace('#minecraft:', '');
  const guess = { planks: 'oak_planks', logs: 'oak_log', wool: 'white_wool', wooden_slabs: 'oak_slab', leaves: 'oak_leaves', saplings: 'oak_sapling', flowers: 'poppy', small_flowers: 'poppy', sand: 'sand', fishes: 'cod', wooden_buttons: 'oak_button', stone_buttons: 'stone_button', candles: 'candle', terracotta: 'terracotta', anvil: 'anvil', beds: 'white_bed', boats: 'oak_boat', wooden_fences: 'oak_fence', wooden_pressure_plates: 'oak_pressure_plate', glass: 'glass', bundles: 'bundle', stone_crafting_materials: 'cobblestone', coals: 'coal', soul_fire_base_blocks: 'soul_sand' }[t];
  if (!guess) throw new Error('no price mapping for tag ' + tag);
  return guess;
};
const price = new Map();
const visiting = new Set();
function valueOfIngredient(ing) {
  if (Array.isArray(ing)) return Math.min(...ing.map(valueOfIngredient));
  if (typeof ing === 'object') ing = ing.item || ing.tag;
  let id = ing.startsWith('#') ? tagFirst(ing) : ing.replace('minecraft:', '');
  if (id === 'iron_chain') id = 'chain';
  if (partFor.has(id)) return priceOf(byId.get(partFor.get(id)));
  if (shopPrice.has(id)) return shopPrice.get(id);
  if (EXTRA[id] !== undefined) return EXTRA[id];
  missing.add(id);
  return 100;
}
function priceOf(it) {
  if (price.has(it.id)) return price.get(it.id);
  if (FIXED[it.id] !== undefined) { price.set(it.id, FIXED[it.id]); return FIXED[it.id]; }
  if (visiting.has(it.id)) throw new Error('recipe cycle at ' + it.id);
  visiting.add(it.id);
  const r = recipeByKey.get(it.key);
  let p;
  if (!r) { p = 5000; it.noRecipe = true; }
  else {
    const ings = r.ingredients ? r.ingredients
      : r.pattern ? r.pattern.join('').split('').filter((c) => c !== ' ').map((c) => r.key[c])
      : [r.template, r.base, r.addition].filter(Boolean);
    const total = ings.reduce((s, ing) => s + valueOfIngredient(ing), 0);
    p = (total / ((r.result && r.result.count) || 1)) * MARKUP;
  }
  visiting.delete(it.id);
  price.set(it.id, p);
  return p;
}
const nice = (p) => {
  p = Math.max(MIN_PRICE, p);
  const mag = Math.pow(10, Math.floor(Math.log10(p)) - 1);
  return Math.ceil(p / mag) * mag;
};
for (const it of items) it.price = nice(priceOf(it) * it.count);

// The server shop buys items back by material, so a custom item must never cost less than selling its base item.
const SELL_FLOOR = 1.25;
const raised = [];
for (const it of items) {
  const base = /^([a-z0-9_:]+)/.exec(it.item)[1].replace('minecraft:', '');
  const floor = (sellPrice.get(base) || 0) * it.count * SELL_FLOOR;
  if (it.price < floor) {
    const was = it.price;
    it.price = nice(floor);
    raised.push(`${it.id} (${base}): ${was} -> ${it.price}`);
  }
}

// ------------------------------------------------------------------ recipes for the in-game viewer
// Each cell is "minecraft:<id>", "custom:<catalog id>" for a custom part, "tag:<tag>|minecraft:<shown id>" or null.
function cellOf(ing) {
  if (!ing) return null;
  if (Array.isArray(ing)) return cellOf(ing[0]);
  if (typeof ing === 'object') ing = ing.item || ing.tag;
  if (ing.startsWith('#')) return `tag:${ing.slice(1)}|minecraft:${tagFirst(ing)}`;
  const id = ing.replace('minecraft:', '');
  if (partFor.has(id)) return 'custom:' + partFor.get(id);
  return 'minecraft:' + id;
}
for (const it of items) {
  const r = recipeByKey.get(it.key);
  if (!r) continue;
  const type = r.type.replace('minecraft:', '');
  let grid;
  if (r.pattern) {
    grid = [0, 1, 2].flatMap((y) => [0, 1, 2].map((x) => { const ch = (r.pattern[y] || '')[x]; return ch && ch !== ' ' ? cellOf(r.key[ch]) : null; }));
  } else if (r.ingredients) {
    grid = Array.from({ length: 9 }, (_, i) => cellOf(r.ingredients[i]));
  } else {
    grid = [cellOf(r.template), cellOf(r.base), cellOf(r.addition), null, null, null, null, null, null];
  }
  it.recipe = { type, count: (r.result && r.result.count) || 1, grid };
}

// ------------------------------------------------------------------ output
const order = (it) => [it.shop, it.category, it.price];
items.sort((a, b) => (a.shop + a.category).localeCompare(b.shop + b.category) || a.price - b.price || a.id.localeCompare(b.id));
const catalog = {
  generated: new Date().toISOString().slice(0, 10),
  items: items.map((it) => ({ id: it.id, shop: it.shop, category: it.category, price: it.price, count: it.count, item: it.item, recipe: it.recipe || null })),
};
void order;
fs.mkdirSync(path.dirname(OUT), { recursive: true });
fs.writeFileSync(OUT, JSON.stringify(catalog, null, 1) + '\n');
if (process.argv.includes('--deploy')) {
  const dest = path.join(SMP, 'plugins', 'ArsenalShop', 'catalog.json');
  fs.mkdirSync(path.dirname(dest), { recursive: true });
  fs.writeFileSync(dest, JSON.stringify(catalog, null, 1) + '\n');
  console.log('deployed', dest);
}

const cats = {};
for (const it of items) cats[it.shop + ' / ' + it.category] = (cats[it.shop + ' / ' + it.category] || 0) + 1;
console.log('items:', items.length, 'categories:', Object.keys(cats).length);
console.log(cats);
console.log('no recipe:', items.filter((i) => i.noRecipe).map((i) => i.id).join(', ') || 'none');
console.log('raised to the sell floor:', raised.length ? '\n  ' + raised.join('\n  ') : 'none');
console.log('unpriced vanilla ingredients (valued at 100):', [...missing].join(', ') || 'none');
const ps = items.map((i) => i.price).sort((a, b) => a - b);
console.log('price min/median/max:', ps[0], ps[ps.length >> 1], ps[ps.length - 1]);
