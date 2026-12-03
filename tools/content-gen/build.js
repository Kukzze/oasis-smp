// Builds the Oasis SMP Arsenal resource pack (custom/rp) and data pack (custom/dp), then zips the resource pack.
// Usage: node build.js
'use strict';
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');
const T = require('./textures.js');

const ROOT = path.resolve(__dirname, '..');
const RP = path.join(ROOT, 'rp');
const DP = path.join(ROOT, 'dp');
const NS = 'voidsmp';
const RESOURCE_FORMAT = 97;
const DATA_FORMAT = 121;

function write(file, content) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, content);
}
const json = (file, obj) => write(file, JSON.stringify(obj, null, 2) + '\n');
const fn = (name, lines) => write(path.join(DP, 'data', NS, 'function', name + '.mcfunction'), lines.flat().join('\n') + '\n');
fs.rmSync(RP, { recursive: true, force: true });
fs.rmSync(DP, { recursive: true, force: true });

// ------------------------------------------------------------------ weapons
const text = (t, color, extra = {}) => ({ text: t, color, italic: false, ...extra });
const mods = (id, dmg, speed) => [
  { type: 'minecraft:attack_damage', id: `${NS}:${id}_damage`, amount: dmg - 1, operation: 'add_value', slot: 'mainhand' },
  { type: 'minecraft:attack_speed', id: `${NS}:${id}_speed`, amount: speed, operation: 'add_value', slot: 'mainhand' },
];
const WEAPONS = {
  trishul: {
    base: 'trident', name: 'Trishul', color: 'aqua',
    lore: ['The trident of Mahadev', 'Thrown: lightning strikes where it lands'],
    ench: { loyalty: 3, impaling: 5 }, attrs: mods('trishul', 13, -2.6),
  },
  vajra: {
    base: 'carrot_on_a_stick', name: 'Vajra', color: 'yellow',
    lore: ['The thunderbolt of Indra', 'Right-click: call lightning where you look (64 blocks)'],
    ench: {}, attrs: mods('vajra', 8, -2.4), cooldown: 2, glint: true,
  },
  sudarshan_chakra: {
    base: 'carrot_on_a_stick', name: 'Sudarshan Chakra', color: 'gold',
    lore: ['The spinning disc of Vishnu', 'Right-click: throw it - it cuts through enemies and returns'],
    ench: {}, attrs: mods('sudarshan_chakra', 6, -2.0), cooldown: 1.5, glint: true,
  },
  hanuman_gada: {
    base: 'mace', name: 'Hanuman Gada', color: 'gold',
    lore: ['The mace of Bajrang Bali', 'On hit: a shockwave hurls nearby enemies'],
    ench: { density: 5, breach: 3, wind_burst: 2 }, attrs: mods('hanuman_gada', 10, -3.2),
  },
  brahmastra: {
    base: 'bow', name: 'Brahmastra', color: 'light_purple',
    lore: ['The ultimate divine weapon', 'Arrows explode on impact (no block damage)'],
    ench: { power: 7, infinity: 1, flame: 1 }, attrs: null,
  },
  agni_talwar: {
    base: 'netherite_sword', name: 'Agni Talwar', color: 'red',
    lore: ['The blade of Agni Dev', 'On hit: a flame burst sets nearby enemies ablaze'],
    ench: { fire_aspect: 3, sharpness: 6, sweeping_edge: 3 }, attrs: mods('agni_talwar', 12, -2.4),
  },
  yamraj_scythe: {
    base: 'netherite_hoe', name: 'Yamraj ki Scythe', color: 'dark_purple',
    lore: ['The scythe of the lord of death', 'On hit: steals life and withers the target'],
    ench: { sharpness: 5, sweeping_edge: 3 }, attrs: mods('yamraj_scythe', 14, -2.8),
  },
  kaal_bhairav: {
    base: 'carrot_on_a_stick', name: 'Kaal Bhairav Dagger', color: 'dark_red',
    lore: ['The dagger of Kaal Bhairav', 'Right-click: shadow blink forward', 'On hit: poisons the target'],
    ench: {}, attrs: mods('kaal_bhairav', 9, -1.2), cooldown: 4, glint: true,
  },
};
function components(id, w) {
  const c = {
    'minecraft:item_model': `${NS}:${id}`,
    'minecraft:custom_name': text(w.name, w.color, { bold: true }),
    'minecraft:lore': w.lore.map((l, i) => text(l, i === 0 ? 'gray' : 'yellow')),
    'minecraft:custom_data': { [NS]: id },
    'minecraft:unbreakable': {},
    'minecraft:rarity': 'epic',
  };
  if (Object.keys(w.ench).length) {
    c['minecraft:enchantments'] = Object.fromEntries(Object.entries(w.ench).map(([k, v]) => [`minecraft:${k}`, v]));
  }
  if (w.attrs) c['minecraft:attribute_modifiers'] = w.attrs;
  if (w.cooldown) c['minecraft:use_cooldown'] = { seconds: w.cooldown, cooldown_group: `${NS}:${id}` };
  if (w.glint) c['minecraft:enchantment_glint_override'] = true;
  return c;
}
const SHARD = {
  'minecraft:item_model': `${NS}:asura_shard`,
  'minecraft:custom_name': text('Asura Shard', 'red', { bold: true }),
  'minecraft:lore': [text('A crystal of demon blood', 'gray')],
  'minecraft:custom_data': { [NS]: 'asura_shard' },
  'minecraft:rarity': 'rare',
};
// SNBT for item-stack component syntax: JSON objects are valid SNBT, keys stay quoted.
const itemString = (base, comps) => `minecraft:${base}[${Object.entries(comps).map(([k, v]) => `${k}=${JSON.stringify(v)}`).join(',')}]`;

// ------------------------------------------------------------------ mobs
const MOBS = {
  rakshas: { base: 'zombie', name: 'Rakshas', color: 'dark_red', hp: 80, dmg: 9, speed: 0.26, scale: 1.6, armor: 6, kb: 0.4, dye: 0x7f1d1d, held: 'minecraft:iron_axe', horns: 'ivory', drop: ['agni_talwar', 'hanuman_gada'], chance: 0.05, shards: [1, 3] },
  pishach: { base: 'zombie', name: 'Pishach', color: 'dark_green', hp: 40, dmg: 6, speed: 0.36, scale: 1.1, armor: 2, kb: 0, dye: 0x3f4d3a, drop: ['kaal_bhairav'], chance: 0.04, shards: [0, 2] },
  bhoot: { base: 'zombie', name: 'Bhoot', color: 'aqua', hp: 34, dmg: 7, speed: 0.3, scale: 1.0, armor: 0, kb: 0, dye: null, invisible: true, drop: ['yamraj_scythe'], chance: 0.05, shards: [1, 2] },
  chudail: { base: 'zombie', name: 'Chudail', color: 'dark_purple', hp: 50, dmg: 6, speed: 0.3, scale: 1.05, armor: 2, kb: 0, dye: 0x111111, drop: ['sudarshan_chakra'], chance: 0.05, shards: [1, 2] },
  daanav: { base: 'zombie', name: 'Daanav Brute', color: 'light_purple', hp: 200, dmg: 16, speed: 0.22, scale: 2.4, armor: 12, kb: 1, dye: 0x2e1065, held: 'minecraft:netherite_axe', horns: 'gold', drop: ['vajra', 'trishul', 'hanuman_gada'], chance: 0.12, shards: [3, 6] },
  naag: { base: 'skeleton', name: 'Naag', color: 'green', hp: 50, dmg: 5, speed: 0.27, scale: 1.3, armor: 4, kb: 0, dye: 0x14532d, held: 'minecraft:bow', drop: ['brahmastra'], chance: 0.05, shards: [1, 2] },
};

// ================================================================== RESOURCE PACK
json(path.join(RP, 'pack.mcmeta'), {
  pack: { description: { text: 'Oasis SMP Arsenal - divine weapons and demons', color: 'gold' }, min_format: RESOURCE_FORMAT, max_format: 99 },
});
const RA = path.join(RP, 'assets', NS);
function saveTexture(rel, entry) {
  const img = entry.frames.length > 1 ? T.strip(entry.frames) : entry.frames[0];
  write(path.join(RA, 'textures', rel + '.png'), T.encodePng(img));
  if (entry.frames.length > 1) json(path.join(RA, 'textures', rel + '.png.mcmeta'), { animation: { frametime: entry.frametime || 2 } });
}
for (const [id, entry] of Object.entries(T.weapons)) saveTexture(`item/${id}`, entry);
const handDisplay = (s) => ({
  thirdperson_righthand: { rotation: [0, -90, 55], translation: [0, 4.0, 0.5], scale: [0.85 * s, 0.85 * s, 0.85 * s] },
  thirdperson_lefthand: { rotation: [0, 90, -55], translation: [0, 4.0, 0.5], scale: [0.85 * s, 0.85 * s, 0.85 * s] },
  firstperson_righthand: { rotation: [0, -90, 25], translation: [1.13, 3.2, 1.13], scale: [0.68 * s, 0.68 * s, 0.68 * s] },
  firstperson_lefthand: { rotation: [0, 90, -25], translation: [1.13, 3.2, 1.13], scale: [0.68 * s, 0.68 * s, 0.68 * s] },
});
const SCALE = { trishul: 1.35, hanuman_gada: 1.3, yamraj_scythe: 1.4, agni_talwar: 1.2, vajra: 1.1, kaal_bhairav: 1.0 };
for (const id of Object.keys(WEAPONS)) {
  if (id === 'brahmastra') continue;
  const parent = id === 'sudarshan_chakra' ? 'minecraft:item/generated' : 'minecraft:item/handheld';
  const model = { parent, textures: { layer0: `${NS}:item/${id}` } };
  if (SCALE[id]) model.display = handDisplay(SCALE[id]);
  json(path.join(RA, 'models/item', id + '.json'), model);
  json(path.join(RA, 'items', id + '.json'), { model: { type: 'minecraft:model', model: `${NS}:item/${id}` } });
}
json(path.join(RA, 'models/item/brahmastra.json'), { parent: 'minecraft:item/bow', textures: { layer0: `${NS}:item/brahmastra` } });
json(path.join(RA, 'models/item/brahmastra_pulling.json'), { parent: 'minecraft:item/bow', textures: { layer0: `${NS}:item/brahmastra_pulling` } });
json(path.join(RA, 'items/brahmastra.json'), {
  model: {
    type: 'minecraft:condition', property: 'minecraft:using_item',
    on_false: { type: 'minecraft:model', model: `${NS}:item/brahmastra` },
    on_true: { type: 'minecraft:model', model: `${NS}:item/brahmastra_pulling` },
  },
});
json(path.join(RA, 'models/item/asura_shard.json'), { parent: 'minecraft:item/generated', textures: { layer0: `${NS}:item/asura_shard` } });
json(path.join(RA, 'items/asura_shard.json'), { model: { type: 'minecraft:model', model: `${NS}:item/asura_shard` } });

// mob heads: a full cube with a face on the north side, plus horn elements for some demons
for (const [name, set] of Object.entries(T.heads)) {
  for (const [part, img] of Object.entries(set)) write(path.join(RA, 'textures/block', `head_${name}_${part}.png`), T.encodePng(img));
}
for (const [k, img] of Object.entries(T.horns)) write(path.join(RA, 'textures/block', `horn_${k}.png`), T.encodePng(img));
const face = (tex) => ({ texture: tex });
const allFaces = (tex) => ({ down: face(tex), up: face(tex), north: face(tex), south: face(tex), west: face(tex), east: face(tex) });
for (const [name, m] of Object.entries(MOBS)) {
  const elements = [{
    from: [0, 0, 0], to: [16, 16, 16],
    faces: { down: face('#bottom'), up: face('#top'), north: face('#face'), south: face('#back'), west: face('#side'), east: face('#side') },
  }];
  const textures = {
    particle: `${NS}:block/head_${name}_face`, face: `${NS}:block/head_${name}_face`, side: `${NS}:block/head_${name}_side`,
    back: `${NS}:block/head_${name}_back`, top: `${NS}:block/head_${name}_top`, bottom: `${NS}:block/head_${name}_bottom`,
  };
  if (m.horns) {
    textures.horn = `${NS}:block/horn_${m.horns}`;
    const big = m.horns === 'gold';
    for (const s of [0, 1]) {
      const x = s ? 12 : 1;
      elements.push({ from: [x, 16, 5], to: [x + 3, big ? 21 : 19, 8], faces: allFaces('#horn') });
      elements.push({ from: [s ? x + 1 : x - 1, big ? 21 : 19, 5.5], to: [s ? x + 3 : x + 1, big ? 25 : 22, 7.5], faces: allFaces('#horn') });
    }
  }
  json(path.join(RA, 'models/block', `head_${name}.json`), { parent: 'minecraft:block/block', textures, elements });
  json(path.join(RA, 'items', `head_${name}.json`), { model: { type: 'minecraft:model', model: `${NS}:block/head_${name}` } });
}

// ================================================================== DATA PACK
json(path.join(DP, 'pack.mcmeta'), {
  pack: { description: 'Oasis SMP Arsenal - divine weapons and demons', min_format: DATA_FORMAT, max_format: DATA_FORMAT },
});
const DD = path.join(DP, 'data', NS);
json(path.join(DP, 'data/minecraft/tags/function/load.json'), { values: [`${NS}:load`, `${NS}:load2`] });
json(path.join(DP, 'data/minecraft/tags/function/tick.json'), { values: [`${NS}:tick`, `${NS}:tick2`] });
json(path.join(DD, 'tags/block/passable.json'), { values: ['#minecraft:replaceable', 'minecraft:cave_air', 'minecraft:void_air', 'minecraft:light', '#minecraft:flowers', 'minecraft:torch', 'minecraft:wall_torch'] });
json(path.join(DD, 'tags/entity_type/non_living.json'), {
  values: ['#minecraft:impact_projectiles', 'minecraft:item', 'minecraft:experience_orb', 'minecraft:item_display', 'minecraft:block_display',
    'minecraft:text_display', 'minecraft:marker', 'minecraft:lightning_bolt', 'minecraft:falling_block', 'minecraft:item_frame',
    'minecraft:glow_item_frame', 'minecraft:painting', 'minecraft:area_effect_cloud', 'minecraft:interaction', 'minecraft:armor_stand',
    'minecraft:ender_pearl', 'minecraft:fishing_bobber', '#minecraft:boat'],
});
json(path.join(DD, 'tags/entity_type/convert_zombie.json'), { values: ['minecraft:zombie', 'minecraft:husk'] });
json(path.join(DD, 'tags/entity_type/convert_skeleton.json'), { values: ['minecraft:skeleton', 'minecraft:stray'] });
json(path.join(DD, 'predicate/convert_chance.json'), { type: 'minecraft:random_chance', chance: 0.07 });
json(path.join(DD, 'predicate/riding.json'), { type: 'minecraft:entity_properties', entity: 'this', predicate: { 'minecraft:vehicle': {} } });

// on-hit advancements: the reward only tags the player; the next tick resolves the victim (HurtTime is 10 then)
const ONHIT = { hanuman_gada: 'mace', agni_talwar: 'netherite_sword', yamraj_scythe: 'netherite_hoe', kaal_bhairav: 'carrot_on_a_stick' };
for (const [id, base] of Object.entries(ONHIT)) {
  json(path.join(DD, 'advancement', `hit_${id}.json`), {
    criteria: {
      hit: {
        trigger: 'minecraft:player_hurt_entity',
        conditions: {
          damage: {
            type: {
              direct_entity: {
                'minecraft:entity_type': 'minecraft:player',
                'minecraft:equipment': { mainhand: { items: `minecraft:${base}`, predicates: { 'minecraft:custom_data': { [NS]: id } } } },
              },
            },
          },
        },
      },
    },
    requirements: [['hit']],
    rewards: { function: `${NS}:hit/reward_${id}` },
  });
  fn(`hit/reward_${id}`, [`advancement revoke @s only ${NS}:hit_${id}`, `tag @s add v_hit_${id}`]);
}

// loot tables
const weaponEntry = (id) => ({ type: 'minecraft:item', name: `minecraft:${WEAPONS[id].base}`, modifier: { type: 'minecraft:set_components', components: components(id, WEAPONS[id]) } });
for (const [name, m] of Object.entries(MOBS)) {
  const common = m.base === 'skeleton' ? 'minecraft:bone' : 'minecraft:rotten_flesh';
  json(path.join(DD, 'loot_table/entities', name + '.json'), {
    type: 'minecraft:entity',
    pools: [
      { rolls: 1, entries: [{ type: 'minecraft:item', name: common, modifier: { type: 'minecraft:set_count', count: { type: 'minecraft:uniform', min: 0, max: 2 } } }] },
      {
        rolls: 1, condition: { type: 'minecraft:killed_by_player' },
        entries: [{ type: 'minecraft:item', name: 'minecraft:amethyst_shard', modifier: [
          { type: 'minecraft:set_components', components: SHARD },
          { type: 'minecraft:set_count', count: { type: 'minecraft:uniform', min: m.shards[0], max: m.shards[1] } },
        ] }],
      },
      {
        rolls: 1,
        condition: { type: 'minecraft:all_of', terms: [{ type: 'minecraft:killed_by_player' }, { type: 'minecraft:random_chance', chance: m.chance }] },
        entries: m.drop.map(weaponEntry),
      },
    ],
  });
}

// ------------------------------------------------------------------ functions
const SCORES = [
  ['v_pid', 'dummy'], ['v_cd', 'dummy'], ['v_ls', 'dummy'], ['v_ray', 'dummy'], ['v_life', 'dummy'], ['v_mcd', 'dummy'], ['v_tmp', 'dummy'],
  ['v_age', 'dummy'], ['v_use', 'minecraft.used:minecraft.carrot_on_a_stick'], ['v_bow', 'minecraft.used:minecraft.bow'],
];
fn('load', [
  SCORES.map(([n, c]) => `scoreboard objectives add ${n} ${c}`),
  'scoreboard players set #3 v_tmp 3',
  `schedule function ${NS}:mob/second 20t replace`,
]);
fn('tick', [
  `execute as @a unless score @s v_pid matches 1.. run function ${NS}:util/pid`,
  'scoreboard players remove @a[scores={v_cd=1..}] v_cd 1',
  'scoreboard players remove @a[scores={v_ls=1..}] v_ls 1',
  `execute as @a[scores={v_use=1..}] at @s run function ${NS}:use/dispatch`,
  'scoreboard players reset @a[scores={v_use=1..}] v_use',
  `execute as @a[scores={v_bow=1..}] at @s run function ${NS}:brahmastra/fired`,
  `execute as @a[scores={v_bow=1..}] at @s run function ${NS}:gandiva/fired`,
  'scoreboard players reset @a[scores={v_bow=1..}] v_bow',
  Object.keys(ONHIT).map((id) => `execute as @a[tag=v_hit_${id}] at @s run function ${NS}:hit/${id}`),
  `execute as @e[type=minecraft:item_display,tag=v_chakra] at @s run function ${NS}:chakra/tick`,
  `execute as @e[type=minecraft:arrow,tag=v_brahma] at @s run function ${NS}:brahmastra/arrow_tick`,
  `execute as @e[type=minecraft:item_display,tag=v_bmark] at @s run function ${NS}:brahmastra/mark_tick`,
  `execute as @e[type=minecraft:trident,tag=!v_tchecked] run function ${NS}:trishul/check`,
  `execute as @e[type=minecraft:trident,tag=v_trishul,tag=!v_struck] at @s run function ${NS}:trishul/tick`,
  `execute as @e[type=minecraft:marker,tag=v_ext] at @s run function ${NS}:util/extinguish`,
]);
fn('util/pid', ['scoreboard players add #next v_pid 1', 'scoreboard players operation @s v_pid = #next v_pid']);
fn('util/owner', ['tag @a remove v_owner', 'execute as @a if score @s v_pid = #cur v_pid run tag @s add v_owner']);
fn('util/hit', [
  '$execute if entity @a[tag=v_owner] run return run damage @s $(amount) minecraft:player_attack by @a[tag=v_owner,limit=1]',
  '$damage @s $(amount) minecraft:magic',
]);
fn('util/strike', ['summon minecraft:lightning_bolt ~ ~ ~', 'summon minecraft:marker ~ ~ ~ {Tags:["v_ext"]}']);
fn('util/extinguish', [
  'scoreboard players add @s v_age 1',
  'execute if score @s v_age matches 5.. run fill ~-3 ~-2 ~-3 ~3 ~3 ~3 minecraft:air replace #minecraft:fire',
  'execute if score @s v_age matches 5.. run kill @s',
]);

// give
for (const [id, w] of Object.entries(WEAPONS)) fn(`give/${id}`, [`give @s ${itemString(w.base, components(id, w))} 1`]);
fn('give/asura_shard', [`give @s ${itemString('amethyst_shard', SHARD)} 8`]);
fn('give/all', [Object.keys(WEAPONS).map((id) => `function ${NS}:give/${id}`), 'give @s minecraft:arrow 1']);

// right-click dispatch
fn('use/dispatch', [
  'execute if score @s v_cd matches 1.. run return 0',
  `execute if items entity @s weapon.mainhand *[minecraft:custom_data~{${NS}:"vajra"}] run return run function ${NS}:vajra/use`,
  `execute if items entity @s weapon.mainhand *[minecraft:custom_data~{${NS}:"sudarshan_chakra"}] run return run function ${NS}:chakra/use`,
  `execute if items entity @s weapon.mainhand *[minecraft:custom_data~{${NS}:"kaal_bhairav"}] run return run function ${NS}:dagger/use`,
  `function ${NS}:use/dispatch2`,
]);

// Vajra: lightning raycast
fn('vajra/use', [
  'scoreboard players set @s v_cd 40',
  'scoreboard players set @s v_ray 0',
  'tag @s add v_caster',
  'playsound minecraft:item.trident.thunder player @a ~ ~ ~ 0.6 1.6',
  `execute anchored eyes positioned ^ ^ ^1 run function ${NS}:vajra/ray`,
  'tag @s remove v_caster',
]);
fn('vajra/ray', [
  'scoreboard players add @s v_ray 1',
  'particle minecraft:electric_spark ~ ~ ~ 0 0 0 0 1',
  `execute unless block ~ ~ ~ #${NS}:passable run return run function ${NS}:util/strike`,
  `execute positioned ~-0.5 ~-0.5 ~-0.5 if entity @e[dx=0,dy=0,dz=0,tag=!v_caster,type=!#${NS}:non_living] positioned ~0.5 ~0.5 ~0.5 run return run function ${NS}:util/strike`,
  `execute if score @s v_ray matches 128.. run return run function ${NS}:util/strike`,
  `execute positioned ^ ^ ^0.5 run function ${NS}:vajra/ray`,
]);

// Sudarshan Chakra: thrown spinning disc that returns
fn('chakra/use', [
  'scoreboard players set @s v_cd 30',
  `execute anchored eyes positioned ^ ^-0.3 ^1 run summon minecraft:item_display ~ ~ ~ {Tags:["v_chakra","v_new"],teleport_duration:1,item_display:"fixed",brightness:{sky:15,block:15},item:{id:"minecraft:carrot_on_a_stick",count:1,components:{"minecraft:item_model":"${NS}:sudarshan_chakra"}},transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:{angle:1.5708f,axis:[1f,0f,0f]},translation:[0f,0f,0f],scale:[1.3f,1.3f,1.3f]}}`,
  'execute anchored eyes positioned ^ ^-0.3 ^1 run tp @e[type=minecraft:item_display,tag=v_new,limit=1] ~ ~ ~ ~ ~',
  'scoreboard players operation @e[type=minecraft:item_display,tag=v_new] v_pid = @s v_pid',
  'scoreboard players set @e[type=minecraft:item_display,tag=v_new] v_life 40',
  'tag @e[type=minecraft:item_display,tag=v_new] remove v_new',
  'playsound minecraft:item.trident.throw player @a ~ ~ ~ 1 1.4',
]);
fn('chakra/tick', [
  'scoreboard players remove @s v_life 1',
  'scoreboard players operation #cur v_pid = @s v_pid',
  `function ${NS}:util/owner`,
  `execute if score @s v_life matches ..0 run return run function ${NS}:chakra/vanish`,
  'execute if score @s v_life matches 20.. run tp @s ^ ^ ^1.1',
  `execute if score @s v_life matches ..19 run function ${NS}:chakra/return`,
  `execute unless block ~ ~ ~ #${NS}:passable run return run function ${NS}:chakra/vanish`,
  `execute as @e[distance=..1.7,type=!#${NS}:non_living,tag=!v_owner] run function ${NS}:util/hit {amount:9}`,
  'particle minecraft:flame ~ ~ ~ 0.2 0.05 0.2 0.01 2',
  'scoreboard players operation #m v_tmp = @s v_life',
  'scoreboard players operation #m v_tmp %= #3 v_tmp',
  'execute if score #m v_tmp matches 0 run data merge entity @s {start_interpolation:0,interpolation_duration:1,transformation:{left_rotation:{angle:0f,axis:[0f,1f,0f]}}}',
  'execute if score #m v_tmp matches 1 run data merge entity @s {start_interpolation:0,interpolation_duration:1,transformation:{left_rotation:{angle:2.0944f,axis:[0f,1f,0f]}}}',
  'execute if score #m v_tmp matches 2 run data merge entity @s {start_interpolation:0,interpolation_duration:1,transformation:{left_rotation:{angle:4.1888f,axis:[0f,1f,0f]}}}',
  'execute if score #m v_tmp matches 0 run playsound minecraft:entity.breeze.idle_air player @a ~ ~ ~ 0.25 2',
]);
fn('chakra/return', [
  'execute unless entity @a[tag=v_owner] run return run tp @s ^ ^ ^1.1',
  `execute if entity @a[tag=v_owner,distance=..1.6] run return run function ${NS}:chakra/vanish`,
  'execute facing entity @a[tag=v_owner,limit=1] eyes run tp @s ^ ^ ^1.25 ~ ~',
]);
fn('chakra/vanish', ['particle minecraft:crit ~ ~ ~ 0.2 0.2 0.2 0.3 12', 'playsound minecraft:item.trident.return player @a ~ ~ ~ 0.6 1.4', 'kill @s']);

// Kaal Bhairav: shadow blink
fn('dagger/use', [
  'scoreboard players set @s v_cd 80',
  'scoreboard players set @s v_ray 0',
  'particle minecraft:large_smoke ~ ~1 ~ 0.3 0.6 0.3 0.02 25',
  'playsound minecraft:entity.enderman.teleport player @a ~ ~ ~ 1 0.6',
  `execute anchored eyes positioned ^ ^ ^0.5 run function ${NS}:dagger/ray`,
  'effect give @s minecraft:invisibility 2 0 true',
  'effect give @s minecraft:speed 2 1 true',
]);
fn('dagger/ray', [
  'scoreboard players add @s v_ray 1',
  'particle minecraft:smoke ~ ~ ~ 0.1 0.1 0.1 0 2',
  `execute if score @s v_ray matches 20.. run return run function ${NS}:dagger/land`,
  `execute positioned ^ ^ ^0.5 unless block ~ ~ ~ #${NS}:passable run return run function ${NS}:dagger/land`,
  `execute positioned ^ ^ ^0.5 positioned ~ ~-1.5 ~ unless block ~ ~ ~ #${NS}:passable run return run function ${NS}:dagger/land`,
  `execute positioned ^ ^ ^0.5 run function ${NS}:dagger/ray`,
]);
fn('dagger/land', ['tp @s ~ ~-1.62 ~', 'particle minecraft:large_smoke ~ ~-0.6 ~ 0.3 0.6 0.3 0.02 25']);

// Brahmastra: exploding arrows (a display rides each arrow to remember where it hit)
fn('brahmastra/fired', [
  `execute unless items entity @s weapon.mainhand minecraft:bow[minecraft:custom_data~{${NS}:"brahmastra"}] unless items entity @s weapon.offhand minecraft:bow[minecraft:custom_data~{${NS}:"brahmastra"}] run return 0`,
  'scoreboard players operation #cur v_pid = @s v_pid',
  `execute as @e[type=minecraft:arrow,distance=..5,tag=!v_aseen,sort=nearest,limit=1] at @s run function ${NS}:brahmastra/tag`,
]);
fn('brahmastra/tag', [
  'tag @s add v_aseen',
  'tag @s add v_brahma',
  'scoreboard players operation @s v_pid = #cur v_pid',
  'summon minecraft:item_display ~ ~ ~ {Tags:["v_bmark","v_new"]}',
  'scoreboard players operation @e[type=minecraft:item_display,tag=v_new] v_pid = #cur v_pid',
  'ride @e[type=minecraft:item_display,tag=v_new,limit=1] mount @s',
  'tag @e[type=minecraft:item_display,tag=v_new] remove v_new',
]);
fn('brahmastra/arrow_tick', [
  'particle minecraft:flame ~ ~ ~ 0.05 0.05 0.05 0.01 2',
  `execute if entity @s[nbt={inGround:1b}] run function ${NS}:brahmastra/explode`,
  'execute if entity @s[nbt={inGround:1b}] on passengers run kill @s',
  'execute if entity @s[nbt={inGround:1b}] run kill @s',
]);
fn('brahmastra/mark_tick', [
  'scoreboard players add @s v_age 1',
  `execute unless predicate ${NS}:riding run function ${NS}:brahmastra/explode`,
  `execute unless predicate ${NS}:riding run return run kill @s`,
  'execute if score @s v_age matches 200.. on vehicle run kill @s',
  'execute if score @s v_age matches 200.. run kill @s',
]);
fn('brahmastra/explode', [
  'scoreboard players operation #cur v_pid = @s v_pid',
  `function ${NS}:util/owner`,
  'particle minecraft:explosion_emitter ~ ~ ~ 0 0 0 0 1 force',
  'particle minecraft:flame ~ ~ ~ 1.5 1.5 1.5 0.15 60 force',
  'playsound minecraft:entity.generic.explode player @a ~ ~ ~ 2 0.9',
  `execute as @e[distance=..4.5,type=!#${NS}:non_living,tag=!v_owner] run function ${NS}:util/hit {amount:12}`,
]);

// Trishul: lightning where the thrown trident lands
fn('trishul/check', [
  'tag @s add v_tchecked',
  `execute if entity @s[nbt={item:{components:{"minecraft:custom_data":{${NS}:"trishul"}}}}] run tag @s add v_trishul`,
]);
fn('trishul/tick', [
  'particle minecraft:electric_spark ~ ~ ~ 0.1 0.1 0.1 0 2',
  `execute if entity @s[nbt={inGround:1b}] run return run function ${NS}:trishul/strike`,
  `execute if entity @s[nbt={DealtDamage:1b}] run return run function ${NS}:trishul/strike`,
]);
fn('trishul/strike', ['tag @s add v_struck', `function ${NS}:util/strike`]);

// on-hit effects (run as the attacker on the tick after the hit)
const victims = (id, fnName) => [
  `tag @s remove v_hit_${id}`,
  'tag @s add v_owner',
  `execute as @e[distance=..8,nbt={HurtTime:10s},tag=!v_owner,type=!#${NS}:non_living] at @s run function ${NS}:${fnName}`,
  'tag @s remove v_owner',
];
fn('hit/hanuman_gada', victims('hanuman_gada', 'hit/gada_shock'));
fn('hit/gada_shock', [
  'particle minecraft:explosion ~ ~1 ~ 1 0.3 1 0 4 force',
  'playsound minecraft:entity.generic.explode player @a ~ ~ ~ 0.8 1.4',
  `execute as @e[distance=..3.5,type=!#${NS}:non_living,tag=!v_owner] run function ${NS}:util/hit {amount:6}`,
  `effect give @e[distance=..3.5,type=!#${NS}:non_living,tag=!v_owner] minecraft:levitation 1 3 true`,
]);
fn('hit/agni_talwar', victims('agni_talwar', 'hit/agni_burst'));
fn('hit/agni_burst', [
  'particle minecraft:flame ~ ~1 ~ 1 1 1 0.05 40 force',
  'playsound minecraft:item.firecharge.use player @a ~ ~ ~ 1 1',
  `execute as @e[distance=..3.5,type=!#${NS}:non_living,tag=!v_owner,type=!minecraft:player] run data merge entity @s {Fire:120s}`,
  `execute as @e[distance=..3.5,type=!#${NS}:non_living,tag=!v_owner] run function ${NS}:util/hit {amount:3}`,
]);
fn('hit/yamraj_scythe', [
  victims('yamraj_scythe', 'hit/scythe_reap'),
  'execute unless score @s v_ls matches 1.. run effect give @s minecraft:instant_health 1 0 true',
  'scoreboard players set @s v_ls 20',
  'particle minecraft:soul ~ ~1 ~ 0.3 0.5 0.3 0.02 8',
]);
fn('hit/scythe_reap', ['effect give @s minecraft:wither 3 1', 'particle minecraft:soul ~ ~1 ~ 0.4 0.6 0.4 0.03 15', 'playsound minecraft:particle.soul_escape player @a ~ ~ ~ 1 0.8']);
fn('hit/kaal_bhairav', victims('kaal_bhairav', 'hit/dagger_poison'));
fn('hit/dagger_poison', ['effect give @s minecraft:poison 3 1', 'particle minecraft:damage_indicator ~ ~1 ~ 0.3 0.3 0.3 0.1 6']);

// ------------------------------------------------------------------ mob functions
const head = (name) => `minecraft:paper[minecraft:item_model="${NS}:head_${name}"]`;
for (const [name, m] of Object.entries(MOBS)) {
  const armor = (slot, item) => (m.dye === null ? [] : [`item replace entity @s armor.${slot} with minecraft:${item}[minecraft:dyed_color=${m.dye}]`]);
  fn(`mob/${name}/apply`, [
    'tag @s add v_mob', `tag @s add v_${name}`, 'tag @s add v_seen',
    `data merge entity @s {CustomName:${JSON.stringify(text(m.name, m.color, { bold: true }))},DeathLootTable:"${NS}:entities/${name}",drop_chances:{head:0f,chest:0f,legs:0f,feet:0f,mainhand:0f,offhand:0f},CanPickUpLoot:0b,IsBaby:0b}`,
    `attribute @s minecraft:max_health base set ${m.hp}`,
    `data modify entity @s Health set value ${m.hp}f`,
    `attribute @s minecraft:attack_damage base set ${m.dmg}`,
    `attribute @s minecraft:movement_speed base set ${m.speed}`,
    `attribute @s minecraft:scale base set ${m.scale}`,
    `attribute @s minecraft:armor base set ${m.armor}`,
    `attribute @s minecraft:knockback_resistance base set ${m.kb}`,
    'attribute @s minecraft:follow_range base set 40',
    `item replace entity @s armor.head with ${head(name)}`,
    armor('chest', 'leather_chestplate'), armor('legs', 'leather_leggings'), armor('feet', 'leather_boots'),
    m.held ? [`item replace entity @s weapon.mainhand with ${m.held}`] : ['item replace entity @s weapon.mainhand with minecraft:air'],
    name === 'naag' ? ['item replace entity @s weapon.offhand with minecraft:tipped_arrow[minecraft:potion_contents={potion:"minecraft:strong_poison"}] 1'] : [],
    m.invisible ? ['effect give @s minecraft:invisibility infinite 0 true', 'data merge entity @s {Silent:1b}'] : [],
    'execute store result score @s v_mcd run random value 2..5',
  ]);
  fn(`mob/${name}`, [
    `summon minecraft:${m.base} ~ ~ ~ {Tags:["v_new"]}`,
    `execute as @e[type=minecraft:${m.base},tag=v_new,limit=1] run function ${NS}:mob/${name}/apply`,
    'tag @e[tag=v_new] remove v_new',
  ]);
}
const players = (r) => `@a[distance=..${r},gamemode=!creative,gamemode=!spectator]`;
fn('mob/rakshas/ability', [
  'scoreboard players set @s v_mcd 7',
  'playsound minecraft:entity.ravager.roar hostile @a ~ ~ ~ 1.5 0.8',
  'particle minecraft:angry_villager ~ ~2.5 ~ 1 0.5 1 0 8',
  `effect give ${players(8)} minecraft:slowness 3 1`,
  `effect give ${players(8)} minecraft:nausea 4 0`,
]);
fn('mob/pishach/ability', [
  'scoreboard players set @s v_mcd 5',
  'effect give @s minecraft:speed 3 2', 'effect give @s minecraft:jump_boost 3 2',
  'playsound minecraft:entity.zombie.ambient hostile @a ~ ~ ~ 1.2 0.5',
  `effect give ${players(5)} minecraft:hunger 5 1`,
]);
fn('mob/bhoot/ability', [
  'scoreboard players set @s v_mcd 9',
  'tag @s add v_cur',
  `execute as ${players(16).replace(']', ',sort=nearest,limit=1]')} at @s rotated ~ 0 positioned ^ ^ ^-2.5 if block ~ ~ ~ #${NS}:passable if block ~ ~1 ~ #${NS}:passable run function ${NS}:mob/bhoot/haunt`,
  'tag @s remove v_cur',
]);
fn('mob/bhoot/haunt', [
  'tp @e[tag=v_cur,limit=1] ~ ~ ~ facing entity @s',
  'effect give @s minecraft:blindness 2 0',
  'playsound minecraft:entity.vex.charge hostile @s ~ ~ ~ 1 0.5',
  'particle minecraft:soul ~ ~1 ~ 0.4 0.8 0.4 0.02 20',
]);
fn('mob/chudail/ability', [
  'scoreboard players set @s v_mcd 9',
  'playsound minecraft:entity.witch.celebrate hostile @a ~ ~ ~ 1.4 0.7',
  'particle minecraft:witch ~ ~1.5 ~ 1.5 1 1.5 0 40',
  `effect give ${players(10)} minecraft:levitation 2 0`,
  `effect give ${players(10)} minecraft:weakness 6 0`,
]);
fn('mob/daanav/ability', [
  'scoreboard players set @s v_mcd 6',
  'tag @s add v_cur',
  'particle minecraft:explosion ~ ~ ~ 2 0.2 2 0 6 force',
  'playsound minecraft:entity.generic.explode hostile @a ~ ~ ~ 1.2 0.6',
  `execute as ${players(5)} run damage @s 8 minecraft:mob_attack by @e[tag=v_cur,limit=1]`,
  `effect give ${players(5)} minecraft:levitation 1 4`,
  'tag @s remove v_cur',
]);
fn('mob/naag/ability', [
  'scoreboard players set @s v_mcd 6',
  'playsound minecraft:entity.cat.hiss hostile @a ~ ~ ~ 1.5 0.6',
  'particle minecraft:item_slime ~ ~1.5 ~ 1 0.5 1 0 25',
  `effect give ${players(6)} minecraft:poison 4 1`,
]);
fn('mob/second', [
  `schedule function ${NS}:mob/second 20t replace`,
  'scoreboard players remove @e[tag=v_mob,scores={v_mcd=1..}] v_mcd 1',
  Object.keys(MOBS).map((n) => `execute as @e[tag=v_${n},scores={v_mcd=..0}] at @s if entity ${players(n === 'bhoot' ? 16 : n === 'chudail' ? 10 : 8)} run function ${NS}:mob/${n}/ability`),
  'execute as @e[tag=v_bhoot] at @s run particle minecraft:soul ~ ~1.6 ~ 0.25 0.3 0.25 0.01 2',
  'execute as @e[tag=v_daanav] at @s run particle minecraft:dust_plume ~ ~0.2 ~ 0.6 0 0.6 0 3',
  'execute as @e[tag=v_rakshas] at @s run particle minecraft:small_flame ~ ~2.6 ~ 0.2 0.1 0.2 0 1',
  `function ${NS}:mob/second2`,
  `function ${NS}:spawn/scan`,
]);
fn('spawn/scan', [
  'execute store result score #count v_tmp if entity @e[tag=v_mob]',
  'execute if score #count v_tmp matches 30.. run return 0',
  `execute in minecraft:overworld positioned 0 0 0 as @e[type=#${NS}:convert_zombie,tag=!v_seen,distance=0..] run function ${NS}:spawn/zombie`,
  `execute in minecraft:overworld positioned 0 0 0 as @e[type=#${NS}:convert_skeleton,tag=!v_seen,distance=0..] run function ${NS}:spawn/skeleton`,
]);
fn('spawn/zombie', [
  'tag @s add v_seen',
  'execute if entity @s[nbt={IsBaby:1b}] run return 0',
  'execute if data entity @s CustomName run return 0',
  `execute unless predicate ${NS}:convert_chance run return 0`,
  'execute store result score #r v_tmp run random value 1..15',
  'execute store result score #sarps v_tmp if entity @e[tag=v_kaal_sarp]',
  'execute if score #r v_tmp matches 15 if score #sarps v_tmp matches 2.. run scoreboard players set #r v_tmp 1',
  `execute if score #r v_tmp matches 1..3 run return run function ${NS}:mob/rakshas/apply`,
  `execute if score #r v_tmp matches 4..5 run return run function ${NS}:mob/pishach/apply`,
  `execute if score #r v_tmp matches 6..7 run return run function ${NS}:mob/bhoot/apply`,
  `execute if score #r v_tmp matches 8 run return run function ${NS}:mob/chudail/apply`,
  `execute if score #r v_tmp matches 9 run return run function ${NS}:mob/daanav/apply`,
  `execute if score #r v_tmp matches 10..11 run return run function ${NS}:mob/vetal/apply`,
  `execute if score #r v_tmp matches 12 run return run function ${NS}:mob/yaksha/apply`,
  `execute if score #r v_tmp matches 13 run return run function ${NS}:mob/brahmarakshas/apply`,
  `execute if score #r v_tmp matches 14 run return run function ${NS}:mob/mayavi/apply`,
  `execute if score #r v_tmp matches 15 run return run function ${NS}:mob/kaal_sarp/apply`,
]);
fn('spawn/skeleton', [
  'tag @s add v_seen',
  'execute if data entity @s CustomName run return 0',
  `execute unless predicate ${NS}:convert_chance run return 0`,
  'execute store result score #r v_tmp run random value 1..2',
  `execute if score #r v_tmp matches 1 run return run function ${NS}:mob/naag/apply`,
  `function ${NS}:mob/asura_archer/apply`,
]);

// ================================================================== v2 content
const V2 = require('./build2.js')({ json, fn, write, text, mods, components, itemString, saveTexture, encodePng: T.encodePng, handDisplay, RA, DD, NS, WEAPONS, SHARD });

// ================================================================== zip the resource pack
function zipDir(dir, out) {
  const files = [];
  (function walk(d) {
    for (const e of fs.readdirSync(d, { withFileTypes: true })) {
      const p = path.join(d, e.name);
      if (e.isDirectory()) walk(p); else files.push(p);
    }
  })(dir);
  files.sort();
  const crcTable = new Uint32Array(256).map((_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
  const crc32 = (b) => { let c = 0xffffffff; for (const x of b) c = crcTable[(c ^ x) & 0xff] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; };
  const locals = []; const centrals = []; let offset = 0;
  for (const f of files) {
    const name = Buffer.from(path.relative(dir, f).split(path.sep).join('/'), 'utf8');
    const data = fs.readFileSync(f);
    const comp = zlib.deflateRawSync(data, { level: 9 });
    const crc = crc32(data);
    const lh = Buffer.alloc(30);
    lh.writeUInt32LE(0x04034b50, 0); lh.writeUInt16LE(20, 4); lh.writeUInt16LE(0x0800, 6); lh.writeUInt16LE(8, 8);
    lh.writeUInt16LE(0, 10); lh.writeUInt16LE(0x21, 12); lh.writeUInt32LE(crc, 14); lh.writeUInt32LE(comp.length, 18);
    lh.writeUInt32LE(data.length, 22); lh.writeUInt16LE(name.length, 26); lh.writeUInt16LE(0, 28);
    const ch = Buffer.alloc(46);
    ch.writeUInt32LE(0x02014b50, 0); ch.writeUInt16LE(20, 4); ch.writeUInt16LE(20, 6); ch.writeUInt16LE(0x0800, 8); ch.writeUInt16LE(8, 10);
    ch.writeUInt16LE(0, 12); ch.writeUInt16LE(0x21, 14); ch.writeUInt32LE(crc, 16); ch.writeUInt32LE(comp.length, 20);
    ch.writeUInt32LE(data.length, 24); ch.writeUInt16LE(name.length, 28); ch.writeUInt32LE(offset, 42);
    locals.push(lh, name, comp); centrals.push(ch, name);
    offset += lh.length + name.length + comp.length;
  }
  const cd = Buffer.concat(centrals);
  const end = Buffer.alloc(22);
  end.writeUInt32LE(0x06054b50, 0); end.writeUInt16LE(files.length, 8); end.writeUInt16LE(files.length, 10);
  end.writeUInt32LE(cd.length, 12); end.writeUInt32LE(offset, 16);
  fs.writeFileSync(out, Buffer.concat([...locals, cd, end]));
  return files.length;
}
const zipPath = path.join(ROOT, 'VoidSMP-Arsenal-v2.zip');
const count = zipDir(RP, zipPath);
const sha1 = require('crypto').createHash('sha1').update(fs.readFileSync(zipPath)).digest('hex');

// validate every JSON file we wrote
let jsonCount = 0;
(function walk(d) {
  for (const e of fs.readdirSync(d, { withFileTypes: true })) {
    const p = path.join(d, e.name);
    if (e.isDirectory()) walk(p);
    else if (/\.(json|mcmeta)$/.test(e.name)) { JSON.parse(fs.readFileSync(p, 'utf8')); jsonCount++; }
  }
})(RP);
(function walk(d) {
  for (const e of fs.readdirSync(d, { withFileTypes: true })) {
    const p = path.join(d, e.name);
    if (e.isDirectory()) walk(p);
    else if (/.(json|mcmeta)$/.test(e.name)) { JSON.parse(fs.readFileSync(p, "utf8")); jsonCount++; }
  }
})(DP);
console.log(`resource pack: ${count} files -> ${zipPath}`);
console.log(`sha1: ${sha1}`);
console.log(`json files validated: ${jsonCount}`);
