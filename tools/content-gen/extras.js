// Oasis SMP extras: crafting recipes for the Arsenal weapons, new tools and materials, and data-driven enchantments.
// Works on top of the tested Arsenal v1 data pack copied to custom/dp and its assets in custom/rp.
// Usage: node extras.js   (idempotent; rewrites only the files it owns)
'use strict';
const fs = require('fs');
const path = require('path');
const T = require('./textures.js');
const T3 = require('./textures3.js');

const ROOT = path.resolve(__dirname, '..');
const DP = path.join(ROOT, 'dp');
const RP = path.join(ROOT, 'rp');
const NS = 'voidsmp';
const DD = path.join(DP, 'data', NS);
const RA = path.join(RP, 'assets', NS);

function write(file, content) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, content);
}
const json = (file, obj) => write(file, JSON.stringify(obj, null, 2) + '\n');
const fn = (name, lines) => write(path.join(DD, 'function', name + '.mcfunction'), lines.flat().join('\n') + '\n');
const text = (t, color, extra = {}) => ({ text: t, color, italic: false, ...extra });
const itemString = (base, comps) => `minecraft:${base}[${Object.entries(comps).map(([k, v]) => `${k}=${JSON.stringify(v)}`).join(',')}]`;

// ============================================================ Asura Shard moves to an item survival cannot obtain
// Recipes cannot match custom data, so the shard uses minecraft:debug_stick (inert outside creative) as its base.
// That makes it a real recipe ingredient that only demon drops and the shard recipe produce.
const SHARD_BASE = 'debug_stick';
function patchShard(file) {
  let s = fs.readFileSync(file, 'utf8');
  const before = s;
  s = s.replace(/minecraft:amethyst_shard(?=\[minecraft:item_model="voidsmp:asura_shard")/g, `minecraft:${SHARD_BASE}`);
  s = s.replace(/"name": "minecraft:amethyst_shard"/g, `"name": "minecraft:${SHARD_BASE}"`);
  if (s.includes('voidsmp:asura_shard') && !s.includes('max_stack_size')) {
    s = s.replace(/"minecraft:item_model": "voidsmp:asura_shard",/g, '"minecraft:item_model": "voidsmp:asura_shard",\n                "minecraft:max_stack_size": 64,');
    s = s.replace(/minecraft:item_model="voidsmp:asura_shard",/g, 'minecraft:item_model="voidsmp:asura_shard",minecraft:max_stack_size=64,');
  }
  if (s !== before) fs.writeFileSync(file, s);
}
for (const dir of ['loot_table/entities', 'function/give']) {
  for (const f of fs.readdirSync(path.join(DD, dir))) patchShard(path.join(DD, dir, f));
}

// ============================================================ read the existing weapon stacks from the give functions
function splitTop(s) {
  const parts = [];
  let depth = 0; let inStr = false; let cur = '';
  for (let i = 0; i < s.length; i++) {
    const ch = s[i];
    if (inStr) {
      cur += ch;
      if (ch === '\\') { cur += s[++i]; continue; }
      if (ch === '"') inStr = false;
      continue;
    }
    if (ch === '"') { inStr = true; cur += ch; continue; }
    if ('[{'.includes(ch)) depth++;
    if (']}'.includes(ch)) depth--;
    if (ch === ',' && depth === 0) { parts.push(cur); cur = ''; continue; }
    cur += ch;
  }
  if (cur) parts.push(cur);
  return parts;
}
function parseGive(file) {
  const line = fs.readFileSync(file, 'utf8').split('\n').find((l) => l.startsWith('give @s '));
  const m = line.match(/^give @s (minecraft:[a-z_]+)\[(.*)\] (\d+)$/);
  if (!m) throw new Error('cannot parse ' + file);
  const components = {};
  for (const part of splitTop(m[2])) {
    const eq = part.indexOf('=');
    components[part.slice(0, eq)] = JSON.parse(part.slice(eq + 1));
  }
  return { id: m[1], components };
}
const WEAPON_IDS = ['trishul', 'vajra', 'sudarshan_chakra', 'hanuman_gada', 'brahmastra', 'agni_talwar', 'yamraj_scythe', 'kaal_bhairav'];
const STACKS = Object.fromEntries([...WEAPON_IDS, 'asura_shard'].map((id) => [id, parseGive(path.join(DD, 'function/give', id + '.mcfunction'))]));

// ============================================================ new tools and materials
const mods = (id, dmg, speed, slot = 'mainhand') => [
  { type: 'minecraft:attack_damage', id: `${NS}:${id}_damage`, amount: dmg - 1, operation: 'add_value', slot },
  { type: 'minecraft:attack_speed', id: `${NS}:${id}_speed`, amount: speed, operation: 'add_value', slot },
];
const ench = (o) => Object.fromEntries(Object.entries(o).map(([k, v]) => [k.includes(':') ? k : `minecraft:${k}`, v]));
const TOOLS = {
  vishwakarma_hammer: {
    base: 'netherite_pickaxe', name: 'Vishwakarma Hammer', color: 'gold',
    lore: ['The hammer of the divine architect', 'Mines a 3x3 area of stone and ore'],
    comps: { 'minecraft:enchantments': ench({ efficiency: 5, unbreaking: 3 }), 'minecraft:attribute_modifiers': mods('vishwakarma_hammer', 9, -3.0) },
  },
  kuber_pickaxe: {
    base: 'diamond_pickaxe', name: 'Kuber Pickaxe', color: 'yellow',
    lore: ['The pickaxe of the lord of wealth', 'Raw ores and ancient debris come out smelted'],
    comps: { 'minecraft:enchantments': ench({ efficiency: 5, fortune: 3, unbreaking: 3 }) },
  },
  krishi_hoe: {
    base: 'diamond_hoe', name: 'Krishi Hoe', color: 'green',
    lore: ['A blessing for every farmer', 'Sneak while holding: harvest and replant ripe crops around you'],
    comps: { 'minecraft:enchantments': ench({ efficiency: 5, unbreaking: 3 }) },
  },
  varuna_rod: {
    base: 'fishing_rod', name: 'Varuna Fishing Rod', color: 'aqua',
    lore: ['Blessed by the lord of the oceans', 'Treasure bites fast'],
    comps: { 'minecraft:enchantments': ench({ luck_of_the_sea: 5, lure: 3 }) },
  },
};
function toolComponents(id, t) {
  return {
    'minecraft:item_model': `${NS}:${id}`,
    'minecraft:custom_name': text(t.name, t.color, { bold: true }),
    'minecraft:lore': t.lore.map((l, i) => text(l, i === 0 ? 'gray' : 'yellow')),
    'minecraft:custom_data': { [NS]: id },
    'minecraft:unbreakable': {},
    'minecraft:rarity': 'epic',
    ...t.comps,
  };
}
for (const [id, t] of Object.entries(TOOLS)) STACKS[id] = { id: `minecraft:${t.base}`, components: toolComponents(id, t) };
STACKS.divya_ratna = {
  id: 'minecraft:heart_of_the_sea',
  components: {
    'minecraft:item_model': `${NS}:divya_ratna`,
    'minecraft:custom_name': text('Divya Ratna', 'aqua', { bold: true }),
    'minecraft:lore': [text('A jewel of the gods', 'gray'), text('Consume: absorption, regeneration and luck', 'yellow')],
    'minecraft:custom_data': { [NS]: 'divya_ratna' },
    'minecraft:rarity': 'epic',
    'minecraft:consumable': {
      consume_seconds: 1.2, animation: 'eat', sound: 'minecraft:block.amethyst_block.chime', has_consume_particles: true,
      on_consume_effects: [{
        type: 'minecraft:apply_effects',
        effects: [
          { id: 'minecraft:absorption', amplifier: 2, duration: 2400 },
          { id: 'minecraft:regeneration', amplifier: 1, duration: 200 },
          { id: 'minecraft:luck', amplifier: 1, duration: 6000 },
        ],
      }],
    },
    'minecraft:use_cooldown': { seconds: 30, cooldown_group: `${NS}:divya_ratna` },
  },
};
for (const id of [...Object.keys(TOOLS), 'divya_ratna']) {
  fn(`give/${id}`, [`give @s ${itemString(STACKS[id].id.replace('minecraft:', ''), STACKS[id].components)} 1`]);
}
fn('give/tools', [...Object.keys(TOOLS), 'divya_ratna'].map((id) => `function ${NS}:give/${id}`));

// ============================================================ recipes
const SHARD = `minecraft:${SHARD_BASE}`;
const RECIPES = {
  trishul: { pattern: ['SRS', ' T ', ' D '], key: { S: SHARD, R: 'minecraft:lightning_rod', T: 'minecraft:trident', D: 'minecraft:diamond_block' } },
  vajra: { pattern: ['GLG', 'SBS', ' B '], key: { G: 'minecraft:gold_block', L: 'minecraft:lightning_rod', S: SHARD, B: 'minecraft:blaze_rod' } },
  sudarshan_chakra: { pattern: ['SDS', 'DGD', 'SDS'], key: { S: SHARD, D: 'minecraft:diamond', G: 'minecraft:gold_block' } },
  hanuman_gada: { pattern: ['GSG', 'SMS', 'GSG'], key: { G: 'minecraft:gold_block', S: SHARD, M: 'minecraft:mace' } },
  brahmastra: { pattern: ['SDS', 'TBT', 'SDS'], key: { S: SHARD, D: 'minecraft:diamond', T: 'minecraft:tnt', B: 'minecraft:bow' } },
  agni_talwar: { pattern: ['BSB', 'SWS', 'BSB'], key: { B: 'minecraft:blaze_rod', S: SHARD, W: 'minecraft:netherite_sword' } },
  yamraj_scythe: { pattern: ['SKS', 'SHS', 'SES'], key: { S: SHARD, K: 'minecraft:wither_skeleton_skull', H: 'minecraft:netherite_hoe', E: 'minecraft:echo_shard' } },
  kaal_bhairav: { pattern: ['  S', ' E ', 'N  '], key: { S: SHARD, E: 'minecraft:echo_shard', N: 'minecraft:netherite_ingot' } },
  vishwakarma_hammer: { pattern: ['BBB', 'BPB', ' K '], key: { B: 'minecraft:iron_block', P: 'minecraft:netherite_pickaxe', K: 'minecraft:stick' } },
  kuber_pickaxe: { pattern: ['GGG', 'GPG', ' R '], key: { G: 'minecraft:gold_block', P: 'minecraft:diamond_pickaxe', R: 'minecraft:blaze_rod' } },
  krishi_hoe: { shapeless: ['minecraft:diamond_hoe', 'minecraft:emerald', 'minecraft:emerald', 'minecraft:emerald', 'minecraft:emerald', 'minecraft:bone_block', 'minecraft:hay_block'] },
  varuna_rod: { shapeless: ['minecraft:fishing_rod', 'minecraft:heart_of_the_sea', 'minecraft:nautilus_shell', 'minecraft:prismarine_crystals', 'minecraft:prismarine_crystals', 'minecraft:prismarine_crystals'] },
  divya_ratna: { pattern: ['GEG', 'EDE', 'GEG'], key: { G: 'minecraft:gold_ingot', E: 'minecraft:emerald', D: 'minecraft:diamond' } },
  asura_shard: { shapeless: ['minecraft:amethyst_shard', 'minecraft:nether_wart', 'minecraft:redstone', 'minecraft:ghast_tear'], count: 2 },
};
const RECIPE_IDS = Object.keys(RECIPES).map((id) => `${NS}:${id}`);
for (const [id, r] of Object.entries(RECIPES)) {
  const result = { id: STACKS[id].id, count: r.count || 1, components: STACKS[id].components };
  const base = { category: ['divya_ratna', 'asura_shard'].includes(id) ? 'misc' : 'equipment', group: `${NS}_arsenal`, result };
  json(path.join(DD, 'recipe', id + '.json'), r.shapeless
    ? { type: 'minecraft:crafting_shapeless', ...base, ingredients: r.shapeless }
    : { type: 'minecraft:crafting_shaped', ...base, pattern: r.pattern, key: r.key });
}
// every player unlocks every recipe the first tick they are online
json(path.join(DD, 'advancement', 'unlock_recipes.json'), {
  criteria: { online: { trigger: 'minecraft:tick' } },
  rewards: { recipes: RECIPE_IDS },
});

// ============================================================ tool mechanics
json(path.join(DD, 'tags/block/hammer_breakable.json'), {
  values: ['#minecraft:base_stone_overworld', '#minecraft:base_stone_nether', 'minecraft:cobblestone', 'minecraft:cobbled_deepslate',
    'minecraft:mossy_cobblestone', '#minecraft:coal_ores', '#minecraft:iron_ores', '#minecraft:copper_ores', '#minecraft:gold_ores',
    '#minecraft:redstone_ores', '#minecraft:lapis_ores', '#minecraft:diamond_ores', '#minecraft:emerald_ores', 'minecraft:nether_quartz_ore',
    'minecraft:nether_gold_ore', 'minecraft:sandstone', 'minecraft:red_sandstone', 'minecraft:end_stone', '#minecraft:terracotta', 'minecraft:calcite',
    'minecraft:smooth_basalt', 'minecraft:dripstone_block', 'minecraft:amethyst_block'],
});
json(path.join(DD, 'predicate/sneaking.json'), { type: 'minecraft:entity_properties', entity: 'this', predicate: { 'minecraft:flags': { is_sneaking: true } } });
const holding = (id) => `items entity @s weapon.mainhand *[minecraft:custom_data~{${NS}:"${id}"}]`;
fn('extras/load', [
  'scoreboard objectives add v_hmu minecraft.used:minecraft.netherite_pickaxe',
  'scoreboard objectives add v_kpu minecraft.used:minecraft.diamond_pickaxe',
  'scoreboard objectives add v_axis dummy',
  'scoreboard objectives add v_clock dummy',
]);
fn('extras/tick', [
  // resolve blocks broken this tick using the aim stored on the previous tick
  `execute as @a[scores={v_hmu=1..}] if ${holding('vishwakarma_hammer')} run function ${NS}:tools/hammer_mined`,
  `execute as @a[scores={v_kpu=1..}] if ${holding('kuber_pickaxe')} run function ${NS}:tools/kuber_mined`,
  'scoreboard players reset @a[scores={v_hmu=1..}] v_hmu',
  'scoreboard players reset @a[scores={v_kpu=1..}] v_kpu',
  `execute as @a if ${holding('vishwakarma_hammer')} at @s run function ${NS}:tools/aim`,
  `execute as @a if ${holding('kuber_pickaxe')} at @s run function ${NS}:tools/aim`,
  // markers whose owner stopped holding a tool are cleaned up
  `execute as @e[type=minecraft:marker,tag=v_tgt] run function ${NS}:tools/marker_check`,
  'scoreboard players add #clock v_clock 1',
  `execute if score #clock v_clock matches 10.. as @a[predicate=${NS}:sneaking] if ${holding('krishi_hoe')} at @s run function ${NS}:tools/harvest`,
  'execute if score #clock v_clock matches 10.. run scoreboard players set #clock v_clock 0',
]);
fn('tools/aim', [
  `scoreboard players operation #cur v_pid = @s v_pid`,
  `execute as @e[type=minecraft:marker,tag=v_tgt] if score @s v_pid = #cur v_pid run tag @s add v_mine`,
  `execute unless entity @e[type=minecraft:marker,tag=v_mine] run summon minecraft:marker ~ ~ ~ {Tags:["v_tgt","v_mine","v_fresh"]}`,
  `scoreboard players operation @e[type=minecraft:marker,tag=v_fresh] v_pid = #cur v_pid`,
  'tag @e[type=minecraft:marker,tag=v_fresh] remove v_fresh',
  'scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis 0',
  'scoreboard players set #ray v_tmp 0',
  `execute anchored eyes positioned ^ ^ ^ run function ${NS}:tools/ray`,
  // plane of the 3x3: 1 = looking up or down, 2 = looking along x, 3 = looking along z
  'execute if entity @s[x_rotation=45..90] run scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis 1',
  'execute if entity @s[x_rotation=-90..-45] run scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis 1',
  'execute if entity @s[x_rotation=-45..45,y_rotation=-45..45] run scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis 3',
  'execute if entity @s[x_rotation=-45..45,y_rotation=135..180] run scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis 3',
  'execute if entity @s[x_rotation=-45..45,y_rotation=-180..-135] run scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis 3',
  'execute if entity @s[x_rotation=-45..45,y_rotation=45..135] run scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis 2',
  'execute if entity @s[x_rotation=-45..45,y_rotation=-135..-45] run scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis 2',
  'tag @e[type=minecraft:marker,tag=v_mine] add v_seen_tick',
  'tag @e[type=minecraft:marker,tag=v_mine] remove v_mine',
]);
fn('tools/ray', [
  'scoreboard players add #ray v_tmp 1',
  `execute unless block ~ ~ ~ #${NS}:passable align xyz positioned ~0.5 ~0.5 ~0.5 run return run tp @e[type=minecraft:marker,tag=v_mine,limit=1] ~ ~ ~`,
  'execute if score #ray v_tmp matches 55.. run return run scoreboard players set @e[type=minecraft:marker,tag=v_mine] v_axis -1',
  `execute positioned ^ ^ ^0.1 run function ${NS}:tools/ray`,
]);
fn('tools/marker_check', [
  'execute if entity @s[tag=!v_seen_tick] run return run kill @s',
  'tag @s remove v_seen_tick',
]);
const atMyMarker = (f) => [
  'scoreboard players operation #cur v_pid = @s v_pid',
  `execute as @e[type=minecraft:marker,tag=v_tgt] if score @s v_pid = #cur v_pid unless score @s v_axis matches ..0 at @s if block ~ ~ ~ #${NS}:passable run function ${NS}:${f}`,
];
fn('tools/hammer_mined', atMyMarker('tools/hammer_plane'));
const offsets = (axis) => {
  const out = [];
  for (const u of [-1, 0, 1]) for (const v of [-1, 0, 1]) {
    if (!u && !v) continue;
    out.push(axis === 1 ? [u, 0, v] : axis === 2 ? [0, u, v] : [u, v, 0]);
  }
  return out;
};
fn('tools/hammer_plane', [1, 2, 3].map((axis) => `execute if score @s v_axis matches ${axis} run function ${NS}:tools/hammer_axis${axis}`));
for (const axis of [1, 2, 3]) {
  fn(`tools/hammer_axis${axis}`, offsets(axis).map(([x, y, z]) => `execute positioned ~${x} ~${y} ~${z} if block ~ ~ ~ #${NS}:hammer_breakable run setblock ~ ~ ~ minecraft:air destroy`));
}
const SMELT = [['raw_iron', 'iron_ingot'], ['raw_gold', 'gold_ingot'], ['raw_copper', 'copper_ingot'], ['ancient_debris', 'netherite_scrap'],
  ['iron_ore', 'iron_ingot'], ['gold_ore', 'gold_ingot'], ['copper_ore', 'copper_ingot'], ['deepslate_iron_ore', 'iron_ingot'],
  ['deepslate_gold_ore', 'gold_ingot'], ['deepslate_copper_ore', 'copper_ingot'], ['nether_gold_ore', 'gold_ingot']];
fn('tools/kuber_mined', atMyMarker('tools/kuber_smelt'));
fn('tools/kuber_smelt', [
  ...SMELT.map(([from, to]) => `execute as @e[type=minecraft:item,distance=..1.6] if items entity @s contents minecraft:${from} run data modify entity @s Item.id set value "minecraft:${to}"`),
  'particle minecraft:flame ~ ~ ~ 0.3 0.3 0.3 0.01 8',
]);
const CROPS = [['wheat', 7], ['carrots', 7], ['potatoes', 7], ['beetroots', 3], ['nether_wart', 3]];
const harvest = [];
for (let dx = -2; dx <= 2; dx++) for (let dz = -2; dz <= 2; dz++) for (let dy = -1; dy <= 1; dy++) {
  for (const [crop, age] of CROPS) {
    harvest.push(`execute if block ~${dx} ~${dy} ~${dz} minecraft:${crop}[age=${age}] run setblock ~${dx} ~${dy} ~${dz} minecraft:${crop}[age=0] destroy`);
  }
}
fn('tools/harvest', harvest);
fn('ench/magnet', ['tp @e[type=minecraft:item,distance=..7,nbt={PickupDelay:0s}] @s', 'tp @e[type=minecraft:experience_orb,distance=..7] @s']);

// hook the extras into the load and tick tags
json(path.join(DP, 'data/minecraft/tags/function/load.json'), { values: [`${NS}:load`, `${NS}:extras/load`, `${NS}:v3/load`] });
json(path.join(DP, 'data/minecraft/tags/function/tick.json'), { values: [`${NS}:tick`, `${NS}:extras/tick`, `${NS}:v3/tick`] });

// ============================================================ enchantments
const lin = (base, per) => ({ type: 'minecraft:linear', base, per_level_above_first: per });
const chance = (base, per) => ({ type: 'minecraft:random_chance', chance: { type: 'minecraft:enchantment_level', amount: lin(base, per) } });
const direct = { type: 'minecraft:damage_source_properties', predicate: { is_direct: true } };
const all = (...terms) => ({ type: 'minecraft:all_of', terms });
const effectOn = (who, id, seconds, amp) => ({
  type: 'minecraft:apply_mob_effect', to_apply: `minecraft:${id}`, min_duration: seconds, max_duration: seconds, min_amplifier: amp, max_amplifier: amp,
});
const attr = (id, attribute, amount, operation = 'add_value') => ({ attribute: `minecraft:${attribute}`, id: `${NS}:enchantment.${id}`, amount, operation });
const periodic = (n, extra = {}) => ({ type: 'minecraft:entity_properties', entity: 'this', predicate: { 'minecraft:periodic_tick': n, ...extra } });
const ENCH = {
  lifesteal: {
    name: 'Lifesteal', max: 3, weight: 2, items: '#minecraft:enchantable/melee_weapon', slots: ['mainhand'], treasure: false,
    desc: 'Chance on hit to heal the wielder',
    effects: { 'minecraft:post_attack': [{ enchanted: 'attacker', affected: 'attacker', effect: effectOn('attacker', 'instant_health', 1, 0), requirements: all(direct, chance(0.12, 0.08)) }] },
  },
  thunderstrike: {
    name: 'Thunderstrike', max: 2, weight: 1, items: '#minecraft:enchantable/melee_weapon', slots: ['mainhand'], treasure: true,
    desc: 'Chance on hit to call lightning on the target',
    effects: { 'minecraft:post_attack': [{ enchanted: 'attacker', affected: 'victim', effect: { type: 'minecraft:summon_entity', entity: 'minecraft:lightning_bolt' }, requirements: all(direct, chance(0.06, 0.06)) }] },
  },
  explosive_arrows: {
    name: 'Explosive Arrows', max: 2, weight: 1, items: '#minecraft:enchantable/bow', slots: ['mainhand'], treasure: false,
    desc: 'Arrows burst on hit without breaking blocks',
    effects: {
      'minecraft:post_attack': [{
        enchanted: 'attacker', affected: 'victim',
        effect: {
          type: 'minecraft:explode', attribute_to_user: true, radius: lin(1.6, 0.6), block_interaction: 'none',
          small_particle: { type: 'minecraft:explosion' }, large_particle: { type: 'minecraft:explosion_emitter' }, sound: 'minecraft:entity.generic.explode',
        },
        requirements: { type: 'minecraft:damage_source_properties', predicate: { is_direct: false } },
      }],
    },
  },
  venom: {
    name: 'Venom', max: 3, weight: 3, items: '#minecraft:enchantable/sharp_weapon', slots: ['mainhand'], treasure: false,
    desc: 'Poisons the target on hit',
    effects: { 'minecraft:post_attack': [{ enchanted: 'attacker', affected: 'victim', effect: { type: 'minecraft:apply_mob_effect', to_apply: 'minecraft:poison', min_duration: lin(3, 2), max_duration: lin(3, 2), min_amplifier: 0, max_amplifier: lin(0, 0.5) }, requirements: direct }] },
  },
  frost_aspect: {
    name: 'Frost Aspect', max: 2, weight: 3, items: '#minecraft:enchantable/sharp_weapon', slots: ['mainhand'], treasure: false,
    desc: 'Slows the target and its attacks',
    effects: {
      'minecraft:post_attack': [{
        enchanted: 'attacker', affected: 'victim', requirements: direct,
        effect: { type: 'minecraft:all_of', effects: [
          { type: 'minecraft:apply_mob_effect', to_apply: 'minecraft:slowness', min_duration: lin(3, 2), max_duration: lin(3, 2), min_amplifier: lin(0, 1), max_amplifier: lin(0, 1) },
          { type: 'minecraft:apply_mob_effect', to_apply: 'minecraft:mining_fatigue', min_duration: 3, max_duration: 3, min_amplifier: 0, max_amplifier: 0 },
          { type: 'minecraft:play_sound', sound: 'minecraft:block.powder_snow.break', volume: 1, pitch: 1.2 },
        ] },
      }],
    },
  },
  berserk: {
    name: 'Berserk', max: 3, weight: 2, items: '#minecraft:enchantable/melee_weapon', slots: ['mainhand'], treasure: false,
    desc: 'More attack damage, less armor',
    effects: { 'minecraft:attributes': [attr('berserk_damage', 'attack_damage', lin(1.5, 1.5)), attr('berserk_armor', 'armor', lin(-1, -1))] },
  },
  overload: {
    name: 'Overload', max: 3, weight: 2, items: '#minecraft:enchantable/mining', slots: ['mainhand'], treasure: false,
    desc: 'Breaks blocks much faster',
    effects: { 'minecraft:attributes': [attr('overload', 'block_break_speed', lin(0.3, 0.3), 'add_multiplied_base')] },
  },
  reach: {
    name: 'Reach', max: 3, weight: 2, items: '#minecraft:enchantable/mining', slots: ['mainhand'], treasure: false,
    desc: 'Reach blocks from further away',
    effects: { 'minecraft:attributes': [attr('reach', 'block_interaction_range', lin(0.75, 0.75))] },
  },
  wisdom: {
    name: 'Wisdom', max: 3, weight: 2, items: '#minecraft:enchantable/mining', slots: ['mainhand'], treasure: false,
    desc: 'Mined blocks drop more experience',
    effects: { 'minecraft:block_experience': [{ effect: { type: 'minecraft:add', value: lin(1, 1) } }] },
  },
  swiftness: {
    name: 'Swiftness', max: 3, weight: 2, items: '#minecraft:enchantable/foot_armor', slots: ['feet'], treasure: false,
    desc: 'Run faster',
    effects: { 'minecraft:attributes': [attr('swiftness', 'movement_speed', lin(0.06, 0.06), 'add_multiplied_base')] },
  },
  leaping: {
    name: 'Leaping', max: 3, weight: 2, items: '#minecraft:enchantable/foot_armor', slots: ['feet'], treasure: false,
    desc: 'Jump higher and fall safer',
    effects: { 'minecraft:attributes': [attr('leaping_jump', 'jump_strength', lin(0.07, 0.07)), attr('leaping_fall', 'safe_fall_distance', lin(1.5, 1.5))] },
  },
  vitality: {
    name: 'Vitality', max: 3, weight: 2, items: '#minecraft:enchantable/chest_armor', slots: ['chest'], treasure: false,
    desc: 'Extra hearts',
    effects: { 'minecraft:attributes': [attr('vitality', 'max_health', lin(2, 2))] },
  },
  reflection: {
    name: 'Reflection', max: 3, weight: 2, items: '#minecraft:enchantable/chest_armor', slots: ['chest'], treasure: false,
    desc: 'Chance to hurt attackers back hard',
    effects: { 'minecraft:post_attack': [{ enchanted: 'victim', affected: 'attacker', effect: { type: 'minecraft:damage_entity', damage_type: 'minecraft:thorns', min_damage: lin(2, 1), max_damage: lin(4, 2) }, requirements: chance(0.2, 0.1) }] },
  },
  night_vision: {
    name: 'Night Vision', max: 1, weight: 2, items: '#minecraft:enchantable/head_armor', slots: ['head'], treasure: false,
    desc: 'See in the dark',
    effects: { 'minecraft:tick': [{ effect: effectOn('this', 'night_vision', 16, 0), requirements: periodic(100) }] },
  },
  glider: {
    name: 'Glider', max: 1, weight: 1, items: '#minecraft:enchantable/chest_armor', slots: ['chest'], treasure: true,
    desc: 'Sneak while falling to float down',
    effects: { 'minecraft:tick': [{ effect: effectOn('this', 'slow_falling', 1, 0), requirements: periodic(5, { 'minecraft:flags': { is_sneaking: true, is_on_ground: false }, 'minecraft:movement': { fall_distance: { min: 1.5 } } }) }] },
  },
  magnetic: {
    name: 'Magnetic', max: 1, weight: 1, items: '#minecraft:enchantable/leg_armor', slots: ['legs'], treasure: true,
    desc: 'Pulls nearby drops and experience to you',
    effects: { 'minecraft:tick': [{ effect: { type: 'minecraft:run_function', function: `${NS}:ench/magnet` }, requirements: periodic(5) }] },
  },
};
const ENCH_IDS = Object.keys(ENCH);
// enchantments live in their own pack: registries only load at server start, so this pack must never be hot-enabled
const EDP = path.join(ROOT, 'dp_enchantments');
fs.rmSync(EDP, { recursive: true, force: true });
fs.rmSync(path.join(DD, 'enchantment'), { recursive: true, force: true });
fs.rmSync(path.join(DP, 'data/minecraft/tags/enchantment'), { recursive: true, force: true });
json(path.join(EDP, 'pack.mcmeta'), { pack: { description: 'Oasis SMP custom enchantments', min_format: 121, max_format: 121 } });
for (const [id, e] of Object.entries(ENCH)) {
  const rare = e.weight <= 1;
  json(path.join(EDP, 'data', NS, 'enchantment', id + '.json'), {
    anvil_cost: rare ? 8 : 4,
    description: { translate: `enchantment.${NS}.${id}`, fallback: e.name },
    effects: e.effects,
    max_cost: { base: rare ? 65 : 55, per_level_above_first: 10 },
    max_level: e.max,
    min_cost: { base: rare ? 20 : 10, per_level_above_first: 10 },
    slots: e.slots,
    supported_items: e.items,
    weight: e.weight,
  });
}
const TAGS = path.join(EDP, 'data/minecraft/tags/enchantment');
json(path.join(TAGS, 'non_treasure.json'), { values: ENCH_IDS.filter((id) => !ENCH[id].treasure).map((id) => `${NS}:${id}`) });
json(path.join(TAGS, 'treasure.json'), { values: ENCH_IDS.filter((id) => ENCH[id].treasure).map((id) => `${NS}:${id}`) });
for (const t of ['tradeable', 'on_random_loot']) json(path.join(TAGS, t + '.json'), { values: ENCH_IDS.filter((id) => ENCH[id].treasure).map((id) => `${NS}:${id}`) });

// ============================================================ resource pack assets for the new items + lang
function saveTexture(rel, entry) {
  const img = entry.frames.length > 1 ? T.strip(entry.frames) : entry.frames[0];
  write(path.join(RA, 'textures', rel + '.png'), T.encodePng(img));
  if (entry.frames.length > 1) json(path.join(RA, 'textures', rel + '.png.mcmeta'), { animation: { frametime: entry.frametime || 2 } });
}
const handheld = new Set(['vishwakarma_hammer', 'kuber_pickaxe', 'krishi_hoe']);
for (const id of ['vishwakarma_hammer', 'kuber_pickaxe', 'krishi_hoe', 'divya_ratna']) {
  saveTexture(`item/${id}`, T3[id]);
  json(path.join(RA, 'models/item', id + '.json'), { parent: handheld.has(id) ? 'minecraft:item/handheld' : 'minecraft:item/generated', textures: { layer0: `${NS}:item/${id}` } });
  json(path.join(RA, 'items', id + '.json'), { model: { type: 'minecraft:model', model: `${NS}:item/${id}` } });
}
saveTexture('item/varuna_rod', T3.varuna_rod);
saveTexture('item/varuna_rod_cast', T3.varuna_rod_cast);
json(path.join(RA, 'models/item/varuna_rod.json'), { parent: 'minecraft:item/handheld_rod', textures: { layer0: `${NS}:item/varuna_rod` } });
json(path.join(RA, 'models/item/varuna_rod_cast.json'), { parent: 'minecraft:item/handheld_rod', textures: { layer0: `${NS}:item/varuna_rod_cast` } });
json(path.join(RA, 'items/varuna_rod.json'), {
  model: {
    type: 'minecraft:condition', property: 'minecraft:fishing_rod/cast',
    on_false: { type: 'minecraft:model', model: `${NS}:item/varuna_rod` },
    on_true: { type: 'minecraft:model', model: `${NS}:item/varuna_rod_cast` },
  },
});
json(path.join(RA, 'lang/en_us.json'), Object.fromEntries(ENCH_IDS.map((id) => [`enchantment.${NS}.${id}`, ENCH[id].name])));

// ============================================================ validate
let n = 0;
for (const root of [DP, EDP, RP]) {
  (function walk(d) {
    for (const e of fs.readdirSync(d, { withFileTypes: true })) {
      const p = path.join(d, e.name);
      if (e.isDirectory()) walk(p);
      else if (/\.(json|mcmeta)$/.test(e.name)) { JSON.parse(fs.readFileSync(p, 'utf8')); n++; }
    }
  })(root);
}
console.log(`recipes: ${RECIPE_IDS.length}, enchantments: ${ENCH_IDS.length}, json validated: ${n}`);
module.exports = { RECIPE_IDS, ENCH_IDS, ENCH, RECIPES };
