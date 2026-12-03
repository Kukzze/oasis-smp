// Gamer's Oasis Arsenal v4: six melee weapons with on-hit abilities, two right-click staffs, and quality-of-life
// crafting recipes for vanilla items. Writes only v4 paths into custom/dp and custom/rp, so it runs after v3.js.
// Usage: node v4.js
'use strict';
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');
const PNG = require('../../rp-work/gen/png.js');

const ROOT = path.resolve(__dirname, '..');
const DP = path.join(ROOT, 'dp');
const RP = path.join(ROOT, 'rp');
const NS = 'voidsmp';
const DD = path.join(DP, 'data', NS);
const RA = path.join(RP, 'assets', NS);
const CLIENT = path.resolve(ROOT, '..', 'rp-work', 'client.jar');

function write(file, content) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, content);
}
const json = (file, obj) => write(file, JSON.stringify(obj, null, 2) + '\n');
const fn = (name, lines) => write(path.join(DD, 'function', name + '.mcfunction'), lines.flat().join('\n') + '\n');
const text = (t, color, extra = {}) => ({ text: t, color, italic: false, ...extra });
const itemString = (base, comps) => `minecraft:${base}[${Object.entries(comps).map(([k, v]) => `${k}=${JSON.stringify(v)}`).join(',')}]`;
const holding = (id) => `items entity @s weapon.mainhand *[minecraft:custom_data~{${NS}:"${id}"}]`;

// ------------------------------------------------------------------ vanilla textures from the client jar
const jar = (() => {
  const buf = fs.readFileSync(CLIENT);
  let eocd = buf.length - 22;
  while (buf.readUInt32LE(eocd) !== 0x06054b50) eocd--;
  const count = buf.readUInt16LE(eocd + 10);
  let off = buf.readUInt32LE(eocd + 16);
  const map = new Map();
  for (let i = 0; i < count; i++) {
    const nlen = buf.readUInt16LE(off + 28);
    map.set(buf.toString('utf8', off + 46, off + 46 + nlen), {
      method: buf.readUInt16LE(off + 10), csize: buf.readUInt32LE(off + 20), local: buf.readUInt32LE(off + 42),
    });
    off += 46 + nlen + buf.readUInt16LE(off + 30) + buf.readUInt16LE(off + 32);
  }
  return (name) => {
    const e = map.get(name);
    if (!e) throw new Error('missing in client jar: ' + name);
    const start = e.local + 30 + buf.readUInt16LE(e.local + 26) + buf.readUInt16LE(e.local + 28);
    const data = buf.subarray(start, start + e.csize);
    return e.method === 8 ? zlib.inflateRawSync(data) : Buffer.from(data);
  };
})();
const hexRgb = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16));
function recolor(texture, stops) {
  const png = PNG.decode(jar(`assets/minecraft/textures/item/${texture}.png`));
  const S = stops.map(hexRgb);
  const { data } = png;
  const lum = (i) => 0.299 * data[i] + 0.587 * data[i + 1] + 0.114 * data[i + 2];
  let lo = 255; let hi = 0;
  for (let i = 0; i < data.length; i += 4) if (data[i + 3] >= 8) { lo = Math.min(lo, lum(i)); hi = Math.max(hi, lum(i)); }
  const span = Math.max(24, hi - lo);
  for (let i = 0; i < data.length; i += 4) {
    if (data[i + 3] === 0) continue;
    const t = Math.min(0.9999, Math.max(0, (lum(i) - lo) / span)) * (S.length - 1);
    const k = Math.floor(t);
    for (let c = 0; c < 3; c++) data[i + c] = Math.round(S[k][c] + (S[k + 1][c] - S[k][c]) * (t - k));
  }
  return PNG.encode(png);
}

// ------------------------------------------------------------------ items
const SHARD = 'minecraft:debug_stick';
const mods = (id, dmg, speed) => [
  { type: 'minecraft:attack_damage', id: `${NS}:${id}_damage`, amount: dmg - 1, operation: 'add_value', slot: 'mainhand' },
  { type: 'minecraft:attack_speed', id: `${NS}:${id}_speed`, amount: speed - 4, operation: 'add_value', slot: 'mainhand' },
];
// hit: commands run as and at each entity the wielder just hurt; the wielder is tagged v_owner
const WEAPONS = {
  ravan_khanda: {
    base: 'netherite_sword', texture: 'netherite_sword', name: 'Ravan Khanda', color: 'dark_red', dmg: 10, speed: 1.6,
    lore: ['The ten-headed king\'s blade', 'On hit: Wither II'],
    stops: ['#14060a', '#3b0a14', '#7f1d1d', '#dc2626', '#fca5a5'],
    hit: ['effect give @s minecraft:wither 4 1', 'particle minecraft:smoke ~ ~1 ~ 0.4 0.6 0.4 0.02 25 force'],
    recipe: { pattern: ['CWC', 'CSC', ' K '], key: { C: 'minecraft:crying_obsidian', W: 'minecraft:wither_rose', S: 'minecraft:netherite_sword', K: 'minecraft:wither_skeleton_skull' } },
  },
  bhim_gada: {
    base: 'mace', texture: 'mace', model: 'minecraft:item/handheld_mace', name: 'Bhim Gada', color: 'gold', dmg: 8, speed: 0.8,
    lore: ['Strength of the mightiest Pandava', 'On hit: ground slam hurts and slows everything nearby'],
    stops: ['#1c1208', '#5b3a12', '#a16207', '#facc15', '#fef9c3'],
    hit: [
      'particle minecraft:explosion ~ ~ ~ 1 0.2 1 0 4 force',
      'playsound minecraft:entity.generic.explode player @a ~ ~ ~ 0.8 1.4',
      `execute as @e[distance=..3.5,type=!#${NS}:non_living,tag=!v_owner] run function ${NS}:util/hit {amount:4}`,
      'effect give @e[distance=..3.5,type=!#voidsmp:non_living,tag=!v_owner] minecraft:slowness 3 2',
    ],
    recipe: { pattern: ['GGG', 'GMG', ' S '], key: { G: 'minecraft:gold_block', M: 'minecraft:mace', S: SHARD } },
  },
  chandra_katar: {
    base: 'iron_sword', texture: 'iron_sword', name: 'Chandra Katar', color: 'aqua', dmg: 7.5, speed: 2,
    lore: ['Cold as moonlight', 'On hit: freezes the target'],
    stops: ['#0b1e33', '#1e40af', '#38bdf8', '#bae6fd', '#ffffff'],
    hit: ['effect give @s minecraft:slowness 3 3', 'effect give @s minecraft:mining_fatigue 3 1', 'particle minecraft:snowflake ~ ~1 ~ 0.4 0.6 0.4 0.02 30 force', 'playsound minecraft:block.glass.break player @a ~ ~ ~ 0.6 1.6'],
    recipe: { pattern: ['BDB', 'BSB', ' B '], key: { B: 'minecraft:blue_ice', D: 'minecraft:diamond', S: 'minecraft:iron_sword' } },
  },
  pawan_kulhadi: {
    base: 'diamond_axe', texture: 'diamond_axe', name: 'Pawan Kulhadi', color: 'white', dmg: 10, speed: 1,
    lore: ['The wind god\'s axe', 'On hit: throws the target into the sky'],
    stops: ['#1f2937', '#64748b', '#cbd5e1', '#f1f5f9', '#ffffff'],
    hit: ['effect give @s minecraft:levitation 1 4', 'particle minecraft:cloud ~ ~0.5 ~ 0.4 0.2 0.4 0.05 20 force', 'playsound minecraft:entity.breeze.wind_burst player @a ~ ~ ~ 1 1'],
    recipe: { pattern: ['FBF', 'FAF', ' F '], key: { F: 'minecraft:feather', B: 'minecraft:breeze_rod', A: 'minecraft:diamond_axe' } },
  },
  durga_khadga: {
    base: 'netherite_sword', texture: 'netherite_sword', name: 'Durga Khadga', color: 'red', dmg: 9, speed: 1.6,
    lore: ['The goddess\'s sword against demons', 'On hit: you regenerate health'],
    stops: ['#2a0a0a', '#991b1b', '#ef4444', '#fbbf24', '#fef3c7'],
    hit: ['execute as @a[tag=v_owner] run effect give @s minecraft:regeneration 3 1', 'particle minecraft:heart ~ ~1.5 ~ 0.3 0.3 0.3 0 3 force'],
    recipe: { pattern: ['GAG', 'GSG', ' T '], key: { G: 'minecraft:gold_ingot', A: 'minecraft:golden_apple', S: 'minecraft:netherite_sword', T: 'minecraft:ghast_tear' } },
  },
  tandav_chhuri: {
    base: 'golden_sword', texture: 'golden_sword', name: 'Tandav Chhuri', color: 'light_purple', dmg: 6, speed: 2.8,
    lore: ['Dance of destruction, very fast', 'On hit: blinds the target, you get Speed'],
    stops: ['#1e0b2e', '#581c87', '#a855f7', '#e9d5ff', '#ffffff'],
    hit: ['effect give @s minecraft:blindness 2 0', 'execute as @a[tag=v_owner] run effect give @s minecraft:speed 3 1', 'particle minecraft:witch ~ ~1 ~ 0.3 0.5 0.3 0 15 force'],
    recipe: { shapeless: ['minecraft:golden_sword', 'minecraft:echo_shard', 'minecraft:phantom_membrane', 'minecraft:sugar'] },
  },
};
// staffs are warped fungus on a stick: right-click is counted by a statistic and handled by v4/use
const STAFFS = {
  shiv_netra: {
    texture: 'breeze_rod', name: 'Shiv Netra Staff', color: 'yellow', cooldown: 8,
    lore: ['The third eye of Mahadev', 'Right-click: lightning strikes where you look (8s cooldown)'],
    stops: ['#0c1a2b', '#1d4ed8', '#60a5fa', '#fde047', '#ffffff'],
    recipe: { pattern: ['ELE', ' B ', ' B '], key: { E: 'minecraft:ender_eye', L: 'minecraft:lightning_rod', B: 'minecraft:breeze_rod' } },
  },
  agni_dand: {
    texture: 'blaze_rod', name: 'Agni Dand', color: 'gold', cooldown: 3,
    lore: ['The fire god\'s staff', 'Right-click: shoots a fireball (3s cooldown)'],
    stops: ['#2b0a02', '#9a3412', '#f97316', '#fde047', '#fffbeb'],
    recipe: { pattern: ['FMF', ' B ', ' B '], key: { F: 'minecraft:fire_charge', M: 'minecraft:magma_cream', B: 'minecraft:blaze_rod' } },
  },
};

const STACKS = {};
const stack = (id, item, name, color, lore, comps) => {
  STACKS[id] = {
    id: `minecraft:${item}`,
    components: {
      'minecraft:item_model': `${NS}:${id}`,
      'minecraft:custom_name': text(name, color, { bold: true }),
      'minecraft:lore': lore.map((l, i) => text(l, i === 0 ? 'gray' : 'yellow')),
      'minecraft:custom_data': { [NS]: id },
      'minecraft:rarity': 'epic',
      'minecraft:unbreakable': {},
      ...comps,
    },
  };
};
for (const [id, w] of Object.entries(WEAPONS)) stack(id, w.base, w.name, w.color, w.lore, { 'minecraft:attribute_modifiers': mods(id, w.dmg, w.speed) });
for (const [id, s] of Object.entries(STAFFS)) {
  stack(id, 'warped_fungus_on_a_stick', s.name, s.color, s.lore, { 'minecraft:use_cooldown': { seconds: s.cooldown, cooldown_group: `${NS}:${id}` } });
}
const IDS = Object.keys(STACKS);

// ------------------------------------------------------------------ give functions
for (const id of IDS) fn(`give/${id}`, [`give @s ${itemString(STACKS[id].id.replace('minecraft:', ''), STACKS[id].components)} 1`]);
fn('give/v4', IDS.map((id) => `function ${NS}:give/${id}`));

// ------------------------------------------------------------------ on-hit abilities
fs.rmSync(path.join(DD, 'advancement', 'v4'), { recursive: true, force: true });
fs.rmSync(path.join(DD, 'function', 'v4'), { recursive: true, force: true });
for (const [id, w] of Object.entries(WEAPONS)) {
  json(path.join(DD, 'advancement', 'v4', `hit_${id}.json`), {
    criteria: {
      hit: {
        trigger: 'minecraft:player_hurt_entity',
        conditions: { damage: { type: { direct_entity: { 'minecraft:entity_type': 'minecraft:player', 'minecraft:equipment': { mainhand: { items: `minecraft:${w.base}`, predicates: { 'minecraft:custom_data': { [NS]: id } } } } } } } },
      },
    },
    rewards: { function: `${NS}:v4/hit/${id}` },
  });
  fn(`v4/hit/${id}`, [
    `advancement revoke @s only ${NS}:v4/hit_${id}`,
    'tag @s add v_owner',
    `execute as @e[distance=..8,nbt={HurtTime:10s},tag=!v_owner,type=!#${NS}:non_living] at @s run function ${NS}:v4/hit/${id}_target`,
    'tag @s remove v_owner',
  ]);
  fn(`v4/hit/${id}_target`, w.hit);
}

// ------------------------------------------------------------------ staffs
fn('v4/use', Object.keys(STAFFS).map((id) => `execute if ${holding(id)} run return run function ${NS}:v4/staff/${id}`));
// Shiv Netra: step along the look direction until a solid block, a living entity or 48 blocks, then strike there
fn('v4/staff/shiv_netra', [
  'scoreboard players set #ray v4_tmp 0',
  'tag @s add v_owner',
  `execute anchored eyes positioned ^ ^ ^1 run function ${NS}:v4/staff/shiv_ray`,
  'tag @s remove v_owner',
]);
fn('v4/staff/shiv_ray', [
  'scoreboard players add #ray v4_tmp 1',
  `execute unless block ~ ~ ~ #${NS}:passable run return run function ${NS}:v4/staff/shiv_strike`,
  `execute positioned ~-0.5 ~-0.5 ~-0.5 if entity @e[dx=0,dy=0,dz=0,tag=!v_owner,type=!#${NS}:non_living] positioned ~0.5 ~0.5 ~0.5 run return run function ${NS}:v4/staff/shiv_strike`,
  `execute if score #ray v4_tmp matches 96.. run return run function ${NS}:v4/staff/shiv_strike`,
  `execute positioned ^ ^ ^0.5 run function ${NS}:v4/staff/shiv_ray`,
]);
fn('v4/staff/shiv_strike', [
  'summon minecraft:lightning_bolt ~ ~ ~',
  'particle minecraft:electric_spark ~ ~1 ~ 1 1 1 0.2 60 force',
  `execute as @e[distance=..3,tag=!v_owner,type=!#${NS}:non_living] run function ${NS}:util/hit {amount:6}`,
]);
// Agni Dand: the direction comes from two markers one block apart along the look vector
fn('v4/staff/agni_dand', [
  'execute anchored eyes positioned ^ ^ ^ run summon minecraft:marker ~ ~ ~ {Tags:["v4_dir_a"]}',
  'execute anchored eyes positioned ^ ^ ^1 run summon minecraft:marker ~ ~ ~ {Tags:["v4_dir_b"]}',
  ...['0', '1', '2'].map((i) => [
    `execute store result score #a${i} v4_tmp run data get entity @n[type=minecraft:marker,tag=v4_dir_a] Pos[${i}] 1000`,
    `execute store result score #b${i} v4_tmp run data get entity @n[type=minecraft:marker,tag=v4_dir_b] Pos[${i}] 1000`,
    `scoreboard players operation #b${i} v4_tmp -= #a${i} v4_tmp`,
  ]),
  'execute anchored eyes positioned ^ ^ ^1.5 run summon minecraft:fireball ~ ~ ~ {Tags:["v4_new"],ExplosionPower:1b}',
  ...['0', '1', '2'].map((i) => `execute store result entity @n[type=minecraft:fireball,tag=v4_new] Motion[${i}] double 0.0012 run scoreboard players get #b${i} v4_tmp`),
  'data modify entity @n[type=minecraft:fireball,tag=v4_new] Owner set from entity @s UUID',
  'tag @e[type=minecraft:fireball,tag=v4_new] remove v4_new',
  'kill @e[type=minecraft:marker,tag=v4_dir_a]',
  'kill @e[type=minecraft:marker,tag=v4_dir_b]',
  'playsound minecraft:entity.blaze.shoot player @a ~ ~ ~ 1 0.8',
]);

// ------------------------------------------------------------------ load and tick
fn('v4/load', ['scoreboard objectives add v4_use minecraft.used:minecraft.warped_fungus_on_a_stick', 'scoreboard objectives add v4_tmp dummy']);
fn('v4/tick', [`execute as @a[scores={v4_use=1..}] at @s run function ${NS}:v4/use`, 'scoreboard players reset @a[scores={v4_use=1..}] v4_use']);
const tagFile = (t) => path.join(DP, 'data/minecraft/tags/function', t + '.json');
for (const [t, f] of [['load', 'v4/load'], ['tick', 'v4/tick']]) {
  const cur = JSON.parse(fs.readFileSync(tagFile(t), 'utf8'));
  if (!cur.values.includes(`${NS}:${f}`)) cur.values.push(`${NS}:${f}`);
  json(tagFile(t), cur);
}

// ------------------------------------------------------------------ recipes
const RECIPES = {};
for (const [id, def] of Object.entries({ ...WEAPONS, ...STAFFS })) {
  const result = { id: STACKS[id].id, count: 1, components: STACKS[id].components };
  RECIPES[id] = def.recipe.shapeless
    ? { type: 'minecraft:crafting_shapeless', category: 'equipment', group: `${NS}_v4`, result, ingredients: def.recipe.shapeless }
    : { type: 'minecraft:crafting_shaped', category: 'equipment', group: `${NS}_v4`, result, pattern: def.recipe.pattern, key: def.recipe.key };
}
// quality-of-life recipes for vanilla items
const out = (id, count = 1) => ({ id: `minecraft:${id}`, count });
const shaped = (result, pattern, key, category = 'misc') => ({ type: 'minecraft:crafting_shaped', category, result, pattern, key });
const shapeless = (result, ingredients, category = 'misc') => ({ type: 'minecraft:crafting_shapeless', category, result, ingredients });
const horseArmor = (metal, item) => shaped(out(`${metal}_horse_armor`), ['  M', 'MWM', 'M M'], { M: `minecraft:${item}`, W: '#minecraft:wool' }, 'equipment');
Object.assign(RECIPES, {
  qol_saddle: shaped(out('saddle'), ['LLL', 'LIL'], { L: 'minecraft:leather', I: 'minecraft:iron_ingot' }, 'equipment'),
  qol_name_tag: shapeless(out('name_tag'), ['minecraft:paper', 'minecraft:string', 'minecraft:iron_ingot']),
  qol_string: shapeless(out('string', 4), ['#minecraft:wool']),
  qol_flint: shapeless(out('flint', 3), ['minecraft:gravel', 'minecraft:gravel', 'minecraft:gravel']),
  qol_sand: shapeless(out('sand', 4), ['minecraft:sandstone']),
  qol_red_sand: shapeless(out('red_sand', 4), ['minecraft:red_sandstone']),
  qol_quartz: shapeless(out('quartz', 4), ['minecraft:quartz_block']),
  qol_glowstone_dust: shapeless(out('glowstone_dust', 4), ['minecraft:glowstone']),
  qol_cobweb: shaped(out('cobweb'), ['S S', ' S ', 'S S'], { S: 'minecraft:string' }),
  qol_chests: shaped(out('chest', 4), ['LLL', 'L L', 'LLL'], { L: '#minecraft:logs' }),
  qol_sticks: shaped(out('stick', 16), ['L', 'L'], { L: '#minecraft:logs' }),
  qol_enchanted_golden_apple: shaped(out('enchanted_golden_apple'), ['GGG', 'GAG', 'GGG'], { G: 'minecraft:gold_block', A: 'minecraft:apple' }),
  qol_trident: shaped(out('trident'), ['SSS', ' D ', ' D '], { S: 'minecraft:prismarine_shard', D: 'minecraft:diamond' }, 'equipment'),
  qol_experience_bottle: shapeless(out('experience_bottle'), ['minecraft:glass_bottle', 'minecraft:lapis_lazuli', 'minecraft:lapis_lazuli', 'minecraft:glowstone_dust']),
  qol_iron_horse_armor: horseArmor('iron', 'iron_ingot'),
  qol_golden_horse_armor: horseArmor('golden', 'gold_ingot'),
  qol_diamond_horse_armor: horseArmor('diamond', 'diamond'),
  qol_leather_from_flesh: { type: 'minecraft:smelting', category: 'misc', ingredient: 'minecraft:rotten_flesh', result: { id: 'minecraft:leather' }, experience: 0.1, cookingtime: 200 },
  qol_leather_from_flesh_smoker: { type: 'minecraft:smoking', category: 'food', ingredient: 'minecraft:rotten_flesh', result: { id: 'minecraft:leather' }, experience: 0.1, cookingtime: 100 },
});
fs.rmSync(path.join(DD, 'recipe', 'v4'), { recursive: true, force: true });
for (const [id, r] of Object.entries(RECIPES)) json(path.join(DD, 'recipe', 'v4', id + '.json'), r);
json(path.join(DD, 'advancement', 'v4', 'unlock_recipes.json'), {
  criteria: { online: { trigger: 'minecraft:tick' } },
  rewards: { recipes: Object.keys(RECIPES).map((id) => `${NS}:v4/${id}`) },
});

// ------------------------------------------------------------------ resource pack assets
for (const [id, def] of Object.entries({ ...WEAPONS, ...STAFFS })) {
  write(path.join(RA, 'textures/item', id + '.png'), recolor(def.texture, def.stops));
  const parent = def.model || (STAFFS[id] ? 'minecraft:item/handheld_rod' : 'minecraft:item/handheld');
  json(path.join(RA, 'models/item', id + '.json'), { parent, textures: { layer0: `${NS}:item/${id}` } });
  json(path.join(RA, 'items', id + '.json'), { model: { type: 'minecraft:model', model: `${NS}:item/${id}` } });
}
console.log(`v4: ${IDS.length} items, ${Object.keys(RECIPES).length} recipes`);
