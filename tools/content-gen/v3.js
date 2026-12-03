// Oasis SMP v3: armor sets, shields, accessories, foods, scrolls, bosses, guns, ammo and gadgets.
// Writes into custom/dp (data pack) and custom/rp (resource pack assets). Idempotent: owns data/voidsmp/function/v3,
// the v3 recipes/advancements/loot tables and the asset files it names.
// Usage: node v3.js
'use strict';
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');
const A = require('./v3art.js');
const PNG = require('../../rp-work/gen/png.js');

const T = A.T;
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
const fn = (name, lines) => write(path.join(DD, 'function', name + '.mcfunction'), lines.flat().filter((l) => l !== null).join('\n') + '\n');
const text = (t, color, extra = {}) => ({ text: t, color, italic: false, ...extra });
const itemString = (base, comps) => `minecraft:${base}[${Object.entries(comps).map(([k, v]) => `${k}=${JSON.stringify(v)}`).join(',')}]`;
const has = (slot, id) => `items entity @s ${slot} *[minecraft:custom_data~{${NS}:"${id}"}]`;
const hasSet = (slot, set) => `items entity @s ${slot} *[minecraft:custom_data~{${NS}_set:"${set}"}]`;

fs.rmSync(path.join(DD, 'function', 'v3'), { recursive: true, force: true });

// ------------------------------------------------------------------ read vanilla textures from the client jar
const jarIndex = (() => {
  const buf = fs.readFileSync(CLIENT);
  let eocd = buf.length - 22;
  while (buf.readUInt32LE(eocd) !== 0x06054b50) eocd--;
  const count = buf.readUInt16LE(eocd + 10);
  let off = buf.readUInt32LE(eocd + 16);
  const map = new Map();
  for (let i = 0; i < count; i++) {
    const method = buf.readUInt16LE(off + 10);
    const csize = buf.readUInt32LE(off + 20);
    const nlen = buf.readUInt16LE(off + 28);
    const xlen = buf.readUInt16LE(off + 30);
    const clen = buf.readUInt16LE(off + 32);
    const local = buf.readUInt32LE(off + 42);
    const name = buf.toString('utf8', off + 46, off + 46 + nlen);
    map.set(name, { method, csize, local });
    off += 46 + nlen + xlen + clen;
  }
  return { buf, map };
})();
function jarFile(name) {
  const e = jarIndex.map.get(name);
  if (!e) throw new Error('missing in client jar: ' + name);
  const { buf } = jarIndex;
  const start = e.local + 30 + buf.readUInt16LE(e.local + 26) + buf.readUInt16LE(e.local + 28);
  const data = buf.subarray(start, start + e.csize);
  return e.method === 8 ? zlib.inflateRawSync(data) : Buffer.from(data);
}
const hexRgb = (h) => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];
function gradientMap(png, stops) {
  const S = stops.map(hexRgb);
  const { data } = png;
  let lo = 255; let hi = 0;
  for (let i = 0; i < data.length; i += 4) {
    if (data[i + 3] < 8) continue;
    const l = 0.299 * data[i] + 0.587 * data[i + 1] + 0.114 * data[i + 2];
    lo = Math.min(lo, l); hi = Math.max(hi, l);
  }
  const span = Math.max(24, hi - lo);
  for (let i = 0; i < data.length; i += 4) {
    if (data[i + 3] === 0) continue;
    const t = Math.min(0.9999, Math.max(0, (0.299 * data[i] + 0.587 * data[i + 1] + 0.114 * data[i + 2] - lo) / span)) * (S.length - 1);
    const k = Math.floor(t);
    const f = t - k;
    for (let c = 0; c < 3; c++) data[i + c] = Math.round(S[k][c] + (S[k + 1][c] - S[k][c]) * f);
  }
  return png;
}
const recolor = (jarPath, stops) => PNG.encode(gradientMap(PNG.decode(jarFile(jarPath)), stops));

// ------------------------------------------------------------------ stacks
const STACKS = {};
const base = (id, item, name, color, lore, extra = {}) => {
  STACKS[id] = {
    id: `minecraft:${item}`,
    components: {
      'minecraft:item_model': `${NS}:${id}`,
      'minecraft:custom_name': text(name, color, { bold: true }),
      'minecraft:lore': lore.map((l, i) => text(l, i === 0 ? 'gray' : 'yellow')),
      'minecraft:custom_data': { [NS]: id, ...(extra.data || {}) },
      'minecraft:rarity': extra.rarity || 'epic',
      ...(extra.comps || {}),
    },
  };
};
const effects = (list) => ({ type: 'minecraft:apply_effects', effects: list.map(([id, amp, sec]) => ({ id: `minecraft:${id}`, amplifier: amp, duration: sec * 20 })) });

// ---- armor sets
const PIECES = [
  ['helmet', 'head', 'Mukut', 3], ['chestplate', 'chest', 'Kavach', 8], ['leggings', 'legs', 'Pairhan', 6], ['boots', 'feet', 'Paduka', 3],
];
const SETS = {
  indra: { name: 'Indra', color: 'aqua', base: 'diamond', stops: ['#0a1030', '#1e3a8a', '#3b82f6', '#facc15', '#fffbe6'], mat: 'minecraft:lightning_rod', bonus: 'Speed; Resistance during storms' },
  agni: { name: 'Agni', color: 'gold', base: 'diamond', stops: ['#1a0500', '#7f1d1d', '#ea580c', '#fbbf24', '#fff7d6'], mat: 'minecraft:blaze_rod', bonus: 'Fire immunity; attackers catch fire' },
  naag: { name: 'Naag', color: 'green', base: 'diamond', stops: ['#021a10', '#065f46', '#10b981', '#a3e635', '#f7fee7'], mat: 'minecraft:turtle_scute', bonus: 'Poison immunity, night vision, water breathing' },
  hanuman: { name: 'Hanuman', color: 'red', base: 'diamond', stops: ['#1a0505', '#7f1d1d', '#be123c', '#e11d48', '#fbbf24'], mat: 'minecraft:gold_block', bonus: 'Strength, jump boost, knockback resistance', kb: 0.15 },
  garuda: { name: 'Garuda', color: 'white', base: 'diamond', stops: ['#0b1320', '#334155', '#cbd5e1', '#f59e0b', '#ffffff'], mat: 'minecraft:phantom_membrane', bonus: 'Speed II; sneak in the air to glide down' },
  vaikuntha: { name: 'Vaikuntha', color: 'light_purple', base: 'netherite', stops: ['#0c0a2a', '#312e81', '#a78bfa', '#f0abfc', '#ffffff'], bonus: 'Regeneration, resistance and absorption', kb: 0.1, tough: 3 },
};
for (const [set, s] of Object.entries(SETS)) {
  for (const [piece, slot, pname, armor] of PIECES) {
    const id = `${set}_${piece}`;
    const mods = [
      { type: 'minecraft:armor', id: `${NS}:${id}_armor`, amount: armor, operation: 'add_value', slot },
      { type: 'minecraft:armor_toughness', id: `${NS}:${id}_toughness`, amount: s.tough || 2, operation: 'add_value', slot },
    ];
    if (s.kb) mods.push({ type: 'minecraft:knockback_resistance', id: `${NS}:${id}_kb`, amount: s.kb, operation: 'add_value', slot });
    base(id, `${s.base}_${piece}`, `${s.name} ${pname}`, s.color, [`Part of the ${s.name} set`, `Full set: ${s.bonus}`], {
      data: { [`${NS}_set`]: set },
      comps: {
        'minecraft:equippable': { slot, asset_id: `${NS}:${set}`, equip_sound: `minecraft:item.armor.equip_${s.base}` },
        'minecraft:attribute_modifiers': mods,
      },
    });
  }
}
// ---- shields, accessories, gadgets
base('sudarshan_dhaal', 'shield', 'Sudarshan Dhaal', 'gold', ['A shield spun from the divine discus', 'In offhand: Resistance'], { comps: { 'minecraft:unbreakable': {} } });
base('naag_dhaal', 'shield', 'Naag Dhaal', 'green', ['Scales of the serpent king', 'In offhand: poison immunity'], { comps: { 'minecraft:unbreakable': {} } });
const ACC = { 'minecraft:max_stack_size': 1 };
base('rudraksha_mala', 'paper', 'Rudraksha Mala', 'gold', ['Sacred beads of Mahadev', 'Offhand: Regeneration'], { comps: ACC });
base('kaustubh_mani', 'paper', 'Kaustubh Mani', 'aqua', ['The jewel of Vishnu', 'Offhand: Luck and bonus experience'], { comps: ACC });
base('naag_mani', 'paper', 'Naag Mani', 'green', ['The gem of the serpent king', 'Offhand: water breathing and night vision'], { comps: ACC });
base('magnet', 'paper', 'Magnet', 'red', ['Keep it anywhere in your inventory', 'Pulls nearby drops and experience'], { comps: ACC });
base('jetpack', 'iron_chestplate', 'Jetpack', 'gold', ['Wear it, then sneak + jump to blast off', 'Uses 1 Fuel per burst'], {
  comps: {
    'minecraft:equippable': { slot: 'chest', asset_id: `${NS}:jetpack`, equip_sound: 'minecraft:item.armor.equip_iron' },
    'minecraft:attribute_modifiers': [{ type: 'minecraft:armor', id: `${NS}:jetpack_armor`, amount: 5, operation: 'add_value', slot: 'chest' }],
  },
});
const COA = (seconds, group) => ({ 'minecraft:unbreakable': {}, ...(seconds ? { 'minecraft:use_cooldown': { seconds, cooldown_group: `${NS}:${group}` } } : {}) });
base('grappling_hook', 'carrot_on_a_stick', 'Grappling Hook', 'yellow', ['Right-click a block up to 32 blocks away', 'Pulls you to it'], { comps: COA(1.5, 'grappling_hook') });
// ---- foods and consumables
const food = (id, name, color, lore, nutrition, sat, list, opts = {}) => base(id, 'paper', name, color, lore, {
  rarity: opts.rarity || 'uncommon',
  comps: {
    'minecraft:max_stack_size': opts.stack || 16,
    ...(nutrition !== null ? { 'minecraft:food': { nutrition, saturation: sat, can_always_eat: !!opts.always } } : {}),
    'minecraft:consumable': { consume_seconds: opts.secs || 1.6, animation: opts.anim || 'eat', sound: opts.sound || 'minecraft:entity.generic.eat', has_consume_particles: opts.anim !== 'drink', on_consume_effects: [effects(list), ...(opts.extra || [])] },
    ...(opts.cooldown ? { 'minecraft:use_cooldown': { seconds: opts.cooldown, cooldown_group: `${NS}:${id}` } } : {}),
  },
});
const DRINK = { anim: 'drink', sound: 'minecraft:entity.generic.drink' };
food('ladoo', 'Besan Ladoo', 'gold', ['Made with love by Dadi', 'Regeneration'], 6, 8, [['regeneration', 0, 6]]);
food('samosa', 'Samosa', 'gold', ['Crispy, spicy, perfect', 'Very filling + Strength'], 8, 12, [['strength', 0, 30]]);
food('chai', 'Cutting Chai', 'gold', ['Garam garam chai', 'Speed and Haste'], 2, 2, [['speed', 1, 60], ['haste', 0, 60]], { ...DRINK, always: true });
food('jalebi', 'Jalebi', 'gold', ['Sugar rush in a spiral', 'Speed and Jump Boost'], 4, 5, [['speed', 0, 30], ['jump_boost', 0, 30]]);
food('amrit', 'Amrit', 'yellow', ['The nectar of immortality', 'Big heal, regeneration and absorption'], 4, 10, [['instant_health', 2, 1], ['regeneration', 2, 10], ['absorption', 1, 60]], { ...DRINK, always: true, cooldown: 60, rarity: 'epic', stack: 4 });
food('soma', 'Soma Ras', 'light_purple', ['Drink of the gods', 'Strength II and Resistance'], 2, 4, [['strength', 1, 120], ['resistance', 0, 120]], { ...DRINK, always: true, cooldown: 120, rarity: 'epic', stack: 4 });
food('bandage', 'Bandage', 'white', ['Wrap it up', 'Regeneration II for 6s'], null, 0, [['regeneration', 1, 6]], { secs: 2, anim: 'block', sound: 'minecraft:item.armor.equip_leather', stack: 32 });
food('medkit', 'Medkit', 'red', ['Full first aid', 'Heals and cures poison, wither and more'], null, 0, [['instant_health', 1, 1], ['regeneration', 1, 10]], {
  secs: 3, anim: 'block', sound: 'minecraft:item.armor.equip_leather', stack: 8,
  extra: [{ type: 'minecraft:remove_effects', effects: ['minecraft:poison', 'minecraft:wither', 'minecraft:hunger', 'minecraft:nausea', 'minecraft:blindness', 'minecraft:weakness'] }],
});
// ---- scrolls and summon items (consumed; an advancement runs their function)
const USE_ITEMS = {
  scroll_ghar_wapsi: ['Ghar Wapsi Scroll', 'aqua', ['A scroll that knows the way home', 'Use: teleport to world spawn'], 'minecraft:item.book.page_turn'],
  scroll_baan_varsha: ['Baan Varsha Scroll', 'red', ['Arrows rain from the sky', 'Use: arrow storm around you'], 'minecraft:item.book.page_turn'],
  scroll_aarogya: ['Aarogya Scroll', 'green', ['A healer\'s blessing', 'Use: heal everyone near you'], 'minecraft:item.book.page_turn'],
  scroll_sahayak: ['Sahayak Scroll', 'gray', ['Call a guardian', 'Use: an iron golem fights for you for 90s'], 'minecraft:item.book.page_turn'],
  mahisha_aahvan: ['Mahisha Aahvan', 'dark_red', ['A horn that calls the buffalo demon', 'Use: summon Mahishasura (boss)'], 'minecraft:entity.ravager.roar'],
  lanka_mukut: ['Lanka Mukut', 'dark_purple', ['The crown of the king of Lanka', 'Use: summon Ravana (boss)'], 'minecraft:entity.evoker.prepare_summon'],
};
for (const [id, [name, color, lore, sound]] of Object.entries(USE_ITEMS)) {
  base(id, 'paper', name, color, lore, { comps: { 'minecraft:max_stack_size': 16, 'minecraft:consumable': { consume_seconds: 1.2, animation: id.startsWith('scroll') ? 'bow' : 'toot_horn', sound, has_consume_particles: false } } });
}
// ---- boss drops (bases survival cannot obtain, so recipes can require them)
base('mahisha_shringa', 'jigsaw', 'Mahisha Shringa', 'dark_red', ['Horn of the slain Mahishasura', 'Used to forge Vaikuntha armor'], { comps: { 'minecraft:max_stack_size': 64 } });
base('chandrahas_ratna', 'structure_block', 'Chandrahas Ratna', 'dark_purple', ['A jewel from Ravana\'s sword', 'Used to forge Vaikuntha armor'], { comps: { 'minecraft:max_stack_size': 64 } });
// ---- guns and ammo
const AMMO = {
  bullet: ['trial_key', 'Bullets', 'yellow', ['Ammo for Katta, AK-47, Sniper and Minigun']],
  shell: ['ominous_trial_key', 'Shotgun Shells', 'red', ['Ammo for the Shotgun']],
  rocket: ['flow_banner_pattern', 'Rocket', 'green', ['Ammo for the Rocket Launcher']],
  fuel: ['guster_banner_pattern', 'Fuel Canister', 'gold', ['Fuel for the Flamethrower and Jetpack']],
};
for (const [id, [item, name, color, lore]] of Object.entries(AMMO)) base(id, item, name, color, lore, { rarity: 'uncommon', comps: { 'minecraft:max_stack_size': 64 } });
const GUNS = {
  desi_katta: { name: 'Desi Katta', color: 'gold', lore: 'Pistol: 6 damage, fast', ammo: 'bullet', dmg: 6, range: 40, cd: 0.35, sound: ['minecraft:entity.firework_rocket.blast', 1.7], trail: 'minecraft:crit', rays: [[0, 0]] },
  ak47: { name: 'AK-47', color: 'red', lore: 'Hold right-click: 4 damage. 30-round magazine (sneak + right-click to reload)', ammo: 'bullet', dmg: 4, range: 60, cd: 0, mag: 30, sound: ['minecraft:entity.firework_rocket.blast', 1.4], trail: 'minecraft:crit', rays: [[0, 0]] },
  shotgun: { name: 'Shotgun', color: 'dark_red', lore: '5 pellets x 4 damage, short range', ammo: 'shell', dmg: 4, range: 16, cd: 1.0, sound: ['minecraft:entity.generic.explode', 1.6], trail: 'minecraft:smoke', rays: [[0, 0], [3.5, 0], [-3.5, 0], [0, 3], [0, -3]] },
  sniper: { name: 'Sniper', color: 'aqua', lore: '20 damage, 120 block range. Sneak to zoom', ammo: 'bullet', dmg: 20, range: 120, cd: 2.0, sound: ['minecraft:entity.generic.explode', 1.9], trail: 'minecraft:end_rod', rays: [[0, 0]] },
  rocket_launcher: { name: 'Rocket Launcher', color: 'green', lore: 'Explodes on impact (no block damage)', ammo: 'rocket', dmg: 14, range: 80, cd: 3.0, sound: ['minecraft:entity.firework_rocket.launch', 0.6], trail: 'minecraft:large_smoke', rays: [[0, 0]], kind: 'rocket' },
  minigun: { name: 'Minigun', color: 'yellow', lore: 'Two bullets per shot, 3 damage each. Very heavy', ammo: 'bullet', dmg: 3, range: 50, cd: 0, sound: ['minecraft:entity.firework_rocket.blast', 1.2], trail: 'minecraft:crit', rays: [[1.2, 0.6], [-1.2, -0.6]] },
  flamethrower: { name: 'Flamethrower', color: 'gold', lore: 'Short flame cone that sets targets on fire', ammo: 'fuel', dmg: 2, range: 7, cd: 0, sound: ['minecraft:item.firecharge.use', 1.3], trail: 'minecraft:flame', rays: [[0, 0], [7, 0], [-7, 0], [0, 6], [0, -6]], kind: 'flame', fuelPerUse: 6 },
  taser: { name: 'Taser', color: 'blue', lore: 'Stuns a target: heavy slowness and weakness', ammo: null, dmg: 1, range: 15, cd: 2.5, sound: ['minecraft:entity.lightning_bolt.impact', 2.0], trail: 'minecraft:electric_spark', rays: [[0, 0]], kind: 'taser' },
};
for (const [id, g] of Object.entries(GUNS)) {
  base(id, 'carrot_on_a_stick', g.name, g.color, ['Right-click to fire' + (g.ammo ? ` (uses ${AMMO[g.ammo][1]})` : ''), g.lore], { comps: COA(g.cd, id) });
}
const ALL_IDS = Object.keys(STACKS);

// ------------------------------------------------------------------ give functions
for (const id of ALL_IDS) fn(`give/${id}`, [`give @s ${itemString(STACKS[id].id.replace('minecraft:', ''), STACKS[id].components)} 1`]);
fn('give/v3', ALL_IDS.map((id) => `function ${NS}:give/${id}`));
fn('give/guns', [...Object.keys(GUNS), ...Object.keys(AMMO)].map((id) => `function ${NS}:give/${id}`));

// ------------------------------------------------------------------ recipes
const SHARD = 'minecraft:debug_stick';
const R = {};
for (const [set, s] of Object.entries(SETS)) {
  for (const [piece] of PIECES) {
    R[`${set}_${piece}`] = set === 'vaikuntha'
      ? { pattern: [' M ', 'CPC', ' M '], key: { M: 'minecraft:jigsaw', C: 'minecraft:structure_block', P: `minecraft:netherite_${piece}` } }
      : { pattern: [' S ', 'MPM', ' S '], key: { S: SHARD, M: s.mat, P: `minecraft:${s.base}_${piece}` } };
  }
}
Object.assign(R, {
  sudarshan_dhaal: { pattern: ['GSG', 'GDG', ' G '], key: { G: 'minecraft:gold_ingot', S: SHARD, D: 'minecraft:shield' } },
  naag_dhaal: { pattern: ['TST', 'TDT', ' T '], key: { T: 'minecraft:turtle_scute', S: SHARD, D: 'minecraft:shield' } },
  rudraksha_mala: { pattern: ['CSC', 'C C', 'CAC'], key: { C: 'minecraft:cocoa_beans', S: SHARD, A: 'minecraft:golden_apple' } },
  kaustubh_mani: { pattern: ['GSG', 'SDS', 'GSG'], key: { G: 'minecraft:gold_block', S: SHARD, D: 'minecraft:diamond_block' } },
  naag_mani: { pattern: ['TST', 'SES', 'TST'], key: { T: 'minecraft:turtle_scute', S: SHARD, E: 'minecraft:emerald_block' } },
  magnet: { pattern: ['R R', 'I I', ' I '], key: { R: 'minecraft:redstone', I: 'minecraft:iron_ingot' } },
  jetpack: { pattern: ['IFI', 'ICI', 'B B'], key: { I: 'minecraft:iron_ingot', F: 'minecraft:firework_rocket', C: 'minecraft:iron_chestplate', B: 'minecraft:blaze_rod' } },
  grappling_hook: { pattern: ['  T', ' IS', 'I  '], key: { T: 'minecraft:tripwire_hook', I: 'minecraft:iron_ingot', S: 'minecraft:string' } },
  ladoo: { shapeless: ['minecraft:sugar', 'minecraft:sugar', 'minecraft:wheat', 'minecraft:honey_bottle'], count: 4 },
  samosa: { shapeless: ['minecraft:baked_potato', 'minecraft:wheat', 'minecraft:wheat', 'minecraft:carrot'], count: 2 },
  chai: { shapeless: ['minecraft:glass_bottle', 'minecraft:sugar', 'minecraft:cocoa_beans', '#minecraft:leaves'] },
  jalebi: { shapeless: ['minecraft:wheat', 'minecraft:sugar', 'minecraft:sugar', 'minecraft:orange_dye'], count: 3 },
  amrit: { pattern: ['GTG', 'GAG', 'GBG'], key: { G: 'minecraft:gold_block', T: 'minecraft:ghast_tear', A: 'minecraft:golden_apple', B: 'minecraft:glass_bottle' } },
  soma: { pattern: ['CEC', 'CPC', 'CBC'], key: { C: 'minecraft:chorus_fruit', E: 'minecraft:ender_eye', P: 'minecraft:blaze_powder', B: 'minecraft:glass_bottle' } },
  bandage: { shapeless: ['minecraft:white_wool', 'minecraft:string', 'minecraft:paper'], count: 2 },
  medkit: { shapeless: ['minecraft:white_wool', 'minecraft:glistering_melon_slice', 'minecraft:red_dye', 'minecraft:leather'] },
  scroll_ghar_wapsi: { shapeless: ['minecraft:paper', 'minecraft:ender_pearl', 'minecraft:compass'] },
  scroll_baan_varsha: { shapeless: ['minecraft:paper', 'minecraft:arrow', 'minecraft:arrow', 'minecraft:arrow', 'minecraft:gunpowder'] },
  scroll_aarogya: { shapeless: ['minecraft:paper', 'minecraft:glistering_melon_slice', 'minecraft:golden_carrot'] },
  scroll_sahayak: { shapeless: ['minecraft:paper', 'minecraft:iron_block', 'minecraft:carved_pumpkin'] },
  mahisha_aahvan: { pattern: ['SLS', 'LNL', 'SGS'], key: { S: SHARD, L: 'minecraft:leather', N: 'minecraft:netherite_ingot', G: 'minecraft:gold_block' } },
  lanka_mukut: { pattern: ['GDG', 'SES', 'GSG'], key: { G: 'minecraft:gold_block', D: 'minecraft:diamond_block', S: SHARD, E: 'minecraft:ender_eye' } },
  desi_katta: { pattern: ['III', ' GP'], key: { I: 'minecraft:iron_ingot', G: 'minecraft:gunpowder', P: '#minecraft:planks' } },
  ak47: { pattern: ['III', 'GBI', 'P T'], key: { I: 'minecraft:iron_ingot', G: 'minecraft:gunpowder', B: 'minecraft:iron_block', P: '#minecraft:planks', T: 'minecraft:tripwire_hook' } },
  shotgun: { pattern: ['III', 'IGP', '  P'], key: { I: 'minecraft:iron_ingot', G: 'minecraft:gunpowder', P: '#minecraft:planks' } },
  sniper: { pattern: ['  S', 'IBI', 'PG '], key: { S: 'minecraft:spyglass', I: 'minecraft:iron_ingot', B: 'minecraft:iron_block', P: '#minecraft:planks', G: 'minecraft:gunpowder' } },
  rocket_launcher: { pattern: ['III', 'FBT', 'III'], key: { I: 'minecraft:iron_ingot', F: 'minecraft:fire_charge', B: 'minecraft:iron_block', T: 'minecraft:tnt' } },
  minigun: { pattern: ['IBI', 'BRB', 'IBI'], key: { I: 'minecraft:iron_ingot', B: 'minecraft:iron_block', R: 'minecraft:redstone_block' } },
  flamethrower: { pattern: ['IIF', 'BLI', '  I'], key: { I: 'minecraft:iron_ingot', F: 'minecraft:fire_charge', B: 'minecraft:blaze_rod', L: 'minecraft:lava_bucket' } },
  taser: { pattern: ['  C', 'IRI', 'IG '], key: { C: 'minecraft:copper_ingot', I: 'minecraft:iron_ingot', R: 'minecraft:redstone', G: 'minecraft:glowstone_dust' } },
  bullet: { shapeless: ['minecraft:iron_nugget', 'minecraft:iron_nugget', 'minecraft:gunpowder'], count: 12 },
  shell: { shapeless: ['minecraft:iron_nugget', 'minecraft:gunpowder', 'minecraft:gunpowder', 'minecraft:paper'], count: 6 },
  rocket: { shapeless: ['minecraft:tnt', 'minecraft:firework_rocket', 'minecraft:iron_ingot'], count: 2 },
  fuel: { shapeless: ['minecraft:blaze_powder', '#minecraft:coals'], count: 4 },
});
const CATEGORY = (id) => (STACKS[id].components['minecraft:food'] || ['bandage', 'medkit'].includes(id) ? 'misc' : 'equipment');
fs.rmSync(path.join(DD, 'recipe', 'v3'), { recursive: true, force: true });
for (const [id, r] of Object.entries(R)) {
  const result = { id: STACKS[id].id, count: r.count || 1, components: STACKS[id].components };
  const head = { category: CATEGORY(id), group: `${NS}_v3`, result };
  json(path.join(DD, 'recipe', 'v3', id + '.json'), r.shapeless
    ? { type: 'minecraft:crafting_shapeless', ...head, ingredients: r.shapeless }
    : { type: 'minecraft:crafting_shaped', ...head, pattern: r.pattern, key: r.key });
}
const RECIPE_IDS = Object.keys(R).map((id) => `${NS}:v3/${id}`);
json(path.join(DD, 'advancement', 'unlock_recipes_v3.json'), { criteria: { online: { trigger: 'minecraft:tick' } }, rewards: { recipes: RECIPE_IDS } });
// boss drops are only obtainable by defeating the bosses
const missing = ALL_IDS.filter((id) => !R[id] && !['mahisha_shringa', 'chandrahas_ratna'].includes(id));
if (missing.length) throw new Error('items without a recipe: ' + missing.join(', '));

// ------------------------------------------------------------------ predicates
json(path.join(DD, 'predicate', 'v3', 'raining.json'), { type: 'minecraft:weather_check', raining: true });
json(path.join(DD, 'predicate', 'v3', 'airborne.json'), { type: 'minecraft:entity_properties', entity: 'this', predicate: { 'minecraft:flags': { is_on_ground: false } } });

// ------------------------------------------------------------------ consume advancements
fs.rmSync(path.join(DD, 'advancement', 'v3'), { recursive: true, force: true });
for (const id of Object.keys(USE_ITEMS)) {
  json(path.join(DD, 'advancement', 'v3', `use_${id}.json`), {
    criteria: { used: { trigger: 'minecraft:consume_item', conditions: { item: { items: 'minecraft:paper', predicates: { 'minecraft:custom_data': { [NS]: id } } } } } },
    rewards: { function: `${NS}:v3/use_item/${id}` },
  });
  fn(`v3/use_item/${id}`, [`advancement revoke @s only ${NS}:v3/use_${id}`, `execute at @s run function ${NS}:v3/${id.startsWith('scroll') ? 'scroll' : 'boss'}/${id.replace('scroll_', '')}`]);
}

// ------------------------------------------------------------------ load, tick and the once-a-second loop
fn('v3/load', [
  'scoreboard objectives add v3_use minecraft.used:minecraft.carrot_on_a_stick',
  'scoreboard objectives add v3_jump minecraft.custom:minecraft.jump',
  ...['v3_ray', 'v3_hits', 'v3_tmp', 'v3_mag', 'v3_fl', 'v3_jcd', 'v3_gt', 'v3_idle', 'v3_hp', 'v3_acd', 'v3_life', 'v3_sec'].map((o) => `scoreboard objectives add ${o} dummy`),
  `schedule function ${NS}:v3/second 20t replace`,
]);
const FULL = (set) => PIECES.map(([, slot]) => `if ${hasSet(`armor.${slot}`, set)}`).join(' ');
fn('v3/tick', [
  `execute as @a[scores={v3_use=1..}] at @s run function ${NS}:v3/use`,
  'scoreboard players reset @a[scores={v3_use=1..}] v3_use',
  `execute as @a[scores={v3_jump=1..},predicate=${NS}:sneaking] if ${has('armor.chest', 'jetpack')} at @s run function ${NS}:v3/gadget/jetpack`,
  'scoreboard players reset @a[scores={v3_jump=1..}] v3_jump',
  'scoreboard players remove @a[scores={v3_jcd=1..}] v3_jcd 1',
  `execute as @a[scores={v3_gt=1..}] at @s run function ${NS}:v3/gadget/grapple_pull`,
  `execute as @a[predicate=${NS}:sneaking,predicate=${NS}:v3/airborne] ${FULL('garuda')} run effect give @s minecraft:slow_falling 1 0 true`,
  `execute as @a if ${has('weapon.mainhand', 'minigun')} run effect give @s minecraft:slowness 1 2 true`,
  `execute as @a[predicate=${NS}:sneaking] if ${has('weapon.mainhand', 'sniper')} run effect give @s minecraft:slowness 1 5 true`,
  'scoreboard players add #t v3_tmp 1',
  `execute if score #t v3_tmp matches 5.. as @a if ${has('container.*', 'magnet')} at @s run function ${NS}:ench/magnet`,
  'execute if score #t v3_tmp matches 5.. run scoreboard players set #t v3_tmp 0',
]);
const SET_BONUS = {
  indra: ['effect give @s minecraft:speed 3 0 true', `execute if predicate ${NS}:v3/raining run effect give @s minecraft:resistance 3 0 true`],
  agni: ['effect give @s minecraft:fire_resistance 3 0 true', 'execute on attacker run data modify entity @s Fire set value 80s'],
  naag: ['effect clear @s minecraft:poison', 'effect give @s minecraft:night_vision 15 0 true', 'effect give @s minecraft:water_breathing 3 0 true'],
  hanuman: ['effect give @s minecraft:strength 3 0 true', 'effect give @s minecraft:jump_boost 3 1 true'],
  garuda: ['effect give @s minecraft:speed 3 1 true'],
  vaikuntha: ['effect give @s minecraft:regeneration 3 0 true', 'effect give @s minecraft:resistance 3 0 true', 'execute if score #s30 v3_sec matches 0 run effect give @s minecraft:absorption 40 1 true'],
};
for (const [set, lines] of Object.entries(SET_BONUS)) fn(`v3/set/${set}`, lines);
fn('v3/second', [
  `schedule function ${NS}:v3/second 20t replace`,
  'scoreboard players add #s30 v3_sec 1',
  'execute if score #s30 v3_sec matches 30.. run scoreboard players set #s30 v3_sec 0',
  'scoreboard players add #s10 v3_sec 1',
  'execute if score #s10 v3_sec matches 10.. run scoreboard players set #s10 v3_sec 0',
  ...Object.keys(SETS).map((set) => `execute as @a ${FULL(set)} at @s run function ${NS}:v3/set/${set}`),
  `execute as @a if ${has('weapon.offhand', 'rudraksha_mala')} run effect give @s minecraft:regeneration 3 0 true`,
  `execute as @a if ${has('weapon.offhand', 'kaustubh_mani')} run effect give @s minecraft:luck 3 1 true`,
  `execute if score #s10 v3_sec matches 0 as @a if ${has('weapon.offhand', 'kaustubh_mani')} run xp add @s 3 points`,
  `execute as @a if ${has('weapon.offhand', 'naag_mani')} run effect give @s minecraft:water_breathing 3 0 true`,
  `execute as @a if ${has('weapon.offhand', 'naag_mani')} run effect give @s minecraft:night_vision 15 0 true`,
  `execute as @a if ${has('weapon.offhand', 'sudarshan_dhaal')} run effect give @s minecraft:resistance 3 0 true`,
  `execute as @a if ${has('weapon.offhand', 'naag_dhaal')} run effect clear @s minecraft:poison`,
  // allied golems from the Sahayak scroll expire
  'scoreboard players remove @e[type=minecraft:iron_golem,tag=v3_ally] v3_life 1',
  `execute as @e[type=minecraft:iron_golem,tag=v3_ally,scores={v3_life=..0}] at @s run function ${NS}:v3/scroll/sahayak_end`,
  // bosses
  `execute as @e[tag=v3_mahisha] at @s run function ${NS}:v3/boss/mahishasura/second`,
  `execute unless entity @e[tag=v3_mahisha] run bossbar remove ${NS}:mahishasura`,
  `execute as @e[tag=v3_ravana] at @s run function ${NS}:v3/boss/ravana/second`,
  `execute unless entity @e[tag=v3_ravana] run bossbar remove ${NS}:ravana`,
  `execute as @e[type=minecraft:item_display,tag=v3_ravana_head] at @s unless entity @e[tag=v3_ravana,distance=..8] run kill @s`,
]);

// ------------------------------------------------------------------ guns
const useLines = [];
for (const [id, g] of Object.entries(GUNS)) {
  useLines.push(`execute if ${has('weapon.mainhand', id)} run return run function ${NS}:v3/gun/${id}/fire`);
  const ammoCheck = g.ammo ? [
    `execute unless ${has('container.*', g.ammo)} run return run title @s actionbar {"text":"No ${AMMO[g.ammo][1]}! Craft some first.","color":"red"}`,
  ] : [];
  const fire = [];
  if (g.mag) {
    fire.push(`execute if predicate ${NS}:sneaking run return run function ${NS}:v3/gun/${id}/reload`);
    fire.push(`execute unless score @s v3_mag matches 1.. run return run title @s actionbar {"text":"Magazine empty - sneak + right-click to reload","color":"red"}`);
    fire.push('scoreboard players remove @s v3_mag 1');
  } else if (g.fuelPerUse) {
    fire.push(`execute unless score @s v3_fl matches 1.. unless ${has('container.*', g.ammo)} run return run title @s actionbar {"text":"No Fuel Canister!","color":"red"}`);
    fire.push(`execute unless score @s v3_fl matches 1.. run clear @s *[minecraft:custom_data~{${NS}:"${g.ammo}"}] 1`);
    fire.push(`execute unless score @s v3_fl matches 1.. run scoreboard players set @s v3_fl ${g.fuelPerUse}`);
    fire.push('scoreboard players remove @s v3_fl 1');
  } else if (g.ammo) {
    fire.push(...ammoCheck, `clear @s *[minecraft:custom_data~{${NS}:"${g.ammo}"}] 1`);
  }
  fire.push(`function ${NS}:v3/gun/${id}/shoot`);
  if (g.mag) fire.push(`title @s actionbar [{"text":"${g.name}  ","color":"gold","bold":true},{"score":{"name":"@s","objective":"v3_mag"},"color":"white"},{"text":"/${g.mag}","color":"gray"}]`);
  fn(`v3/gun/${id}/fire`, fire);
  fn(`v3/gun/${id}/shoot`, [
    'tag @s add v3_shooter',
    `playsound ${g.sound[0]} player @a ~ ~ ~ 1 ${g.sound[1]}`,
    ...g.rays.map(([yaw, pitch]) => `scoreboard players set #r v3_ray 0\nexecute anchored eyes positioned ^ ^ ^ rotated ~${yaw} ~${pitch} positioned ^ ^ ^0.6 run function ${NS}:v3/gun/${id}/ray`),
    // multi-ray guns count hits per target and deal one combined hit (hurt immunity would drop the rest)
    ...(g.rays.length > 1 && g.kind !== 'rocket' ? [`execute as @e[tag=v3_hit] at @s run function ${NS}:v3/gun/${id}/apply_hits`] : []),
    'tag @s remove v3_shooter',
  ]);
  const steps = Math.round(g.range / 0.5);
  fn(`v3/gun/${id}/ray`, [
    'scoreboard players add #r v3_ray 1',
    `particle ${g.trail} ~ ~ ~ 0 0 0 0 1 force @a[distance=..96]`,
    `execute unless block ~ ~ ~ #${NS}:passable run return run function ${NS}:v3/gun/${id}/impact`,
    `execute positioned ~-0.4 ~-0.4 ~-0.4 if entity @e[dx=0,dy=0,dz=0,tag=!v3_shooter,type=!#${NS}:non_living] positioned ~0.4 ~0.4 ~0.4 run return run function ${NS}:v3/gun/${id}/hit`,
    `execute if score #r v3_ray matches ${steps}.. run return run function ${NS}:v3/gun/${id}/impact`,
    `execute positioned ^ ^ ^0.5 run function ${NS}:v3/gun/${id}/ray`,
  ]);
  const target = `execute positioned ~-0.4 ~-0.4 ~-0.4 as @e[dx=0,dy=0,dz=0,tag=!v3_shooter,type=!#${NS}:non_living,limit=1,sort=nearest] at @s`;
  if (g.kind === 'rocket') {
    fn(`v3/gun/${id}/hit`, [`function ${NS}:v3/gun/${id}/impact`]);
    fn(`v3/gun/${id}/impact`, [
      'particle minecraft:explosion_emitter ~ ~ ~ 0 0 0 0 1 force',
      'particle minecraft:flame ~ ~ ~ 1.2 1.2 1.2 0.08 40 force',
      'playsound minecraft:entity.generic.explode player @a ~ ~ ~ 2 0.8',
      `execute as @e[distance=..4.5,tag=!v3_shooter,type=!#${NS}:non_living] run damage @s ${g.dmg} minecraft:player_explosion by @e[tag=v3_shooter,limit=1]`,
    ]);
  } else {
    const onHit = g.kind === 'flame'
      ? ['data modify entity @s Fire set value 100s', `damage @s ${g.dmg} minecraft:player_attack by @e[tag=v3_shooter,limit=1]`, 'particle minecraft:flame ~ ~1 ~ 0.3 0.4 0.3 0.02 10']
      : g.kind === 'taser'
        ? [`damage @s ${g.dmg} minecraft:player_attack by @e[tag=v3_shooter,limit=1]`, 'effect give @s minecraft:slowness 3 5', 'effect give @s minecraft:weakness 3 1', 'particle minecraft:electric_spark ~ ~1 ~ 0.4 0.6 0.4 0.2 40', 'playsound minecraft:block.beacon.deactivate hostile @a ~ ~ ~ 1 2']
        : [`damage @s ${g.dmg} minecraft:player_attack by @e[tag=v3_shooter,limit=1]`, 'particle minecraft:damage_indicator ~ ~1 ~ 0.2 0.3 0.2 0.1 3'];
    if (g.rays.length > 1) {
      fn(`v3/gun/${id}/hit_entity`, ['scoreboard players add @s v3_hits 1', 'tag @s add v3_hit', ...onHit.filter((l) => !l.startsWith('damage '))]);
      fn(`v3/gun/${id}/apply_hits`, [
        `scoreboard players set #per v3_tmp ${g.dmg}`,
        'scoreboard players operation @s v3_hits *= #per v3_tmp',
        `execute store result storage ${NS}:v3 d int 1 run scoreboard players get @s v3_hits`,
        `function ${NS}:v3/gun/${id}/deal with storage ${NS}:v3`,
        'scoreboard players reset @s v3_hits',
        'tag @s remove v3_hit',
      ]);
      fn(`v3/gun/${id}/deal`, ['$damage @s $(d) minecraft:player_attack by @e[tag=v3_shooter,limit=1]']);
    } else {
      fn(`v3/gun/${id}/hit_entity`, onHit);
    }
    fn(`v3/gun/${id}/hit`, [`${target} run function ${NS}:v3/gun/${id}/hit_entity`, 'playsound minecraft:entity.arrow.hit_player player @a[tag=v3_shooter] ~ ~ ~ 0.6 1.4']);
    fn(`v3/gun/${id}/impact`, [g.kind === 'flame' ? 'particle minecraft:flame ~ ~ ~ 0.2 0.2 0.2 0.02 4' : 'particle minecraft:smoke ~ ~ ~ 0.05 0.05 0.05 0.01 3']);
  }
  if (g.mag) {
    fn(`v3/gun/${id}/reload`, [
      `scoreboard players set #need v3_tmp ${g.mag}`,
      'scoreboard players operation #need v3_tmp -= @s v3_mag',
      'execute if score #need v3_tmp matches ..0 run return run title @s actionbar {"text":"Magazine already full","color":"gray"}',
      `execute store result storage ${NS}:v3 need int 1 run scoreboard players get #need v3_tmp`,
      `function ${NS}:v3/gun/${id}/take with storage ${NS}:v3`,
    ]);
    fn(`v3/gun/${id}/take`, [
      `$execute store result score #got v3_tmp run clear @s *[minecraft:custom_data~{${NS}:"${g.ammo}"}] $(need)`,
      'execute if score #got v3_tmp matches ..0 run return run title @s actionbar {"text":"No Bullets to reload!","color":"red"}',
      'scoreboard players operation @s v3_mag += #got v3_tmp',
      'playsound minecraft:item.crossbow.loading_end player @a ~ ~ ~ 1 0.8',
      `title @s actionbar [{"text":"Reloaded  ","color":"green"},{"score":{"name":"@s","objective":"v3_mag"},"color":"white"},{"text":"/${g.mag}","color":"gray"}]`,
    ]);
  }
}
useLines.push(`execute if ${has('weapon.mainhand', 'grappling_hook')} run return run function ${NS}:v3/gadget/grapple_fire`);
fn('v3/use', useLines);

// ------------------------------------------------------------------ gadgets
fn('v3/gadget/jetpack', [
  'execute if score @s v3_jcd matches 1.. run return 0',
  `execute unless ${has('container.*', 'fuel')} run return run title @s actionbar {"text":"Jetpack needs a Fuel Canister!","color":"red"}`,
  `clear @s *[minecraft:custom_data~{${NS}:"fuel"}] 1`,
  'effect give @s minecraft:levitation 1 9 true',
  'effect give @s minecraft:slow_falling 7 0 true',
  'particle minecraft:flame ~ ~ ~ 0.25 0.1 0.25 0.03 40',
  'particle minecraft:large_smoke ~ ~ ~ 0.3 0.1 0.3 0.02 15',
  'playsound minecraft:entity.firework_rocket.launch player @a ~ ~ ~ 1 0.7',
  'scoreboard players set @s v3_jcd 15',
]);
fn('v3/gadget/grapple_fire', [
  'scoreboard players operation #cur v_pid = @s v_pid',
  'execute as @e[type=minecraft:marker,tag=v3_grap] if score @s v_pid = #cur v_pid run kill @s',
  'scoreboard players set #r v3_ray 0',
  'tag @s add v3_shooter',
  `execute anchored eyes positioned ^ ^ ^0.5 run function ${NS}:v3/gadget/grapple_ray`,
  'tag @s remove v3_shooter',
  'execute unless score @s v3_gt matches 1.. run title @s actionbar {"text":"Nothing to grab within 32 blocks","color":"gray"}',
]);
fn('v3/gadget/grapple_ray', [
  'scoreboard players add #r v3_ray 1',
  'particle minecraft:crit ~ ~ ~ 0 0 0 0 1',
  `execute unless block ~ ~ ~ #${NS}:passable run return run function ${NS}:v3/gadget/grapple_hit`,
  'execute if score #r v3_ray matches 64.. run return 0',
  `execute positioned ^ ^ ^0.5 run function ${NS}:v3/gadget/grapple_ray`,
]);
fn('v3/gadget/grapple_hit', [
  'execute positioned ^ ^ ^-0.7 run summon minecraft:marker ~ ~ ~ {Tags:["v3_grap","v3_gnew"]}',
  'scoreboard players operation @e[type=minecraft:marker,tag=v3_gnew] v_pid = @s v_pid',
  'tag @e[type=minecraft:marker,tag=v3_gnew] remove v3_gnew',
  'scoreboard players set @s v3_gt 30',
  'playsound minecraft:block.chain.place player @a ~ ~ ~ 1 1.2',
]);
fn('v3/gadget/grapple_pull', [
  'scoreboard players remove @s v3_gt 1',
  'scoreboard players operation #cur v_pid = @s v_pid',
  'execute as @e[type=minecraft:marker,tag=v3_grap] if score @s v_pid = #cur v_pid run tag @s add v3_gcur',
  'execute unless entity @e[type=minecraft:marker,tag=v3_gcur] run scoreboard players set @s v3_gt 0',
  'execute if entity @e[type=minecraft:marker,tag=v3_gcur,distance=..2.2] run scoreboard players set @s v3_gt 0',
  'execute if score @s v3_gt matches 1.. facing entity @e[type=minecraft:marker,tag=v3_gcur,limit=1] feet run tp @s ^ ^ ^1.3',
  'particle minecraft:crit ~ ~1 ~ 0.1 0.1 0.1 0 2',
  `execute if score @s v3_gt matches ..0 run function ${NS}:v3/gadget/grapple_end`,
  'tag @e[type=minecraft:marker,tag=v3_gcur] remove v3_gcur',
]);
fn('v3/gadget/grapple_end', ['kill @e[type=minecraft:marker,tag=v3_gcur]', 'effect give @s minecraft:slow_falling 2 0 true']);

// ------------------------------------------------------------------ scrolls
// World spawn of this server; update if the world spawn moves.
fn('v3/scroll/ghar_wapsi', [
  'particle minecraft:portal ~ ~1 ~ 0.5 1 0.5 0.5 80',
  'execute in minecraft:overworld run spreadplayers -783.5 -431.5 0 1 false @s',
  'execute at @s run particle minecraft:portal ~ ~1 ~ 0.5 1 0.5 0.5 80',
  'execute at @s run playsound minecraft:entity.enderman.teleport player @a ~ ~ ~ 1 1',
]);
const rain = [];
for (let i = 0; i < 28; i++) {
  const yaw = Math.round((i * 360) / 28 + (i % 3) * 7);
  const r = 3 + (i % 4) * 2.2;
  rain.push(`execute positioned ~ ~16 ~ rotated ${yaw} 0 run summon minecraft:arrow ^ ^ ^${r.toFixed(1)} {Motion:[0.0,-2.2,0.0],damage:6.0d,pickup:0b,Tags:["v3_rain"]}`);
}
fn('v3/scroll/baan_varsha', ['tag @s add v3_caster', ...rain, 'execute as @e[type=minecraft:arrow,tag=v3_rain] run data modify entity @s Owner set from entity @e[tag=v3_caster,limit=1] UUID', 'tag @s remove v3_caster', 'tag @e[type=minecraft:arrow,tag=v3_rain] remove v3_rain', 'playsound minecraft:entity.arrow.shoot player @a ~ ~ ~ 1 0.6']);
fn('v3/scroll/aarogya', [
  'effect give @a[distance=..12] minecraft:instant_health 1 1',
  'effect give @a[distance=..12] minecraft:regeneration 10 1',
  'particle minecraft:heart ~ ~1 ~ 4 1 4 0 30',
  'playsound minecraft:block.amethyst_block.chime player @a ~ ~ ~ 1 1.2',
]);
fn('v3/scroll/sahayak', [
  'summon minecraft:iron_golem ^ ^ ^2 {Tags:["v3_ally","v3_anew"],PlayerCreated:1b,DeathLootTable:"minecraft:empty",CustomName:{"text":"Sahayak","color":"gray","bold":true},CustomNameVisible:1b}',
  'scoreboard players set @e[tag=v3_anew] v3_life 90',
  'tag @e[tag=v3_anew] remove v3_anew',
  'particle minecraft:cloud ^ ^1 ^2 0.6 1 0.6 0.02 30',
  'playsound minecraft:entity.iron_golem.repair player @a ~ ~ ~ 1 1',
]);
fn('v3/scroll/sahayak_end', ['particle minecraft:poof ~ ~1 ~ 0.6 1 0.6 0.02 30', 'tp @s ~ -400 ~', 'kill @s']);

// ------------------------------------------------------------------ bosses
const BOSSES = {
  mahishasura: {
    tag: 'v3_mahisha', entity: 'ravager', item: 'mahisha_aahvan', hp: 600, color: 'red', title: 'Mahishasura', titleColor: 'dark_red',
    attrs: { scale: 1.7, attack_damage: 20, armor: 14, knockback_resistance: 1, follow_range: 48, movement_speed: 0.32 },
    drop: 'mahisha_shringa', extraLoot: [['minecraft:netherite_ingot', 1, 2], ['minecraft:diamond', 4, 8], ['minecraft:enchanted_golden_apple', 1, 1], ['minecraft:experience_bottle', 8, 16]],
    p2: [
      'effect give @s minecraft:strength infinite 1 true', 'effect give @s minecraft:speed infinite 0 true',
      `execute positioned ~3 ~ ~ run function ${NS}:mob/rakshas`, `execute positioned ~-3 ~ ~ run function ${NS}:mob/rakshas`, `execute positioned ~ ~ ~3 run function ${NS}:mob/rakshas`,
      'tellraw @a[distance=..64] {"text":"Mahishasura is enraged! His demons join the fight!","color":"dark_red","bold":true}',
      'playsound minecraft:entity.ravager.roar hostile @a[distance=..64] ~ ~ ~ 2 0.5',
    ],
    ability: [
      'particle minecraft:explosion ~ ~ ~ 3 0.2 3 0 10 force',
      'playsound minecraft:entity.ravager.stunned hostile @a ~ ~ ~ 2 0.5',
      `execute as @a[distance=..7,gamemode=!creative,gamemode=!spectator] run damage @s 10 minecraft:mob_attack by @e[tag=v3_mahisha,limit=1]`,
      'effect give @a[distance=..7,gamemode=!creative,gamemode=!spectator] minecraft:levitation 1 3',
    ],
    abilityEvery: [7, 4],
  },
  ravana: {
    tag: 'v3_ravana', entity: 'evoker', item: 'lanka_mukut', hp: 500, color: 'purple', title: 'Ravana', titleColor: 'dark_purple',
    attrs: { scale: 1.8, armor: 10, knockback_resistance: 0.8, follow_range: 48, movement_speed: 0.42 },
    drop: 'chandrahas_ratna', extraLoot: [['minecraft:totem_of_undying', 1, 1], ['minecraft:diamond', 6, 10], ['minecraft:netherite_ingot', 1, 2], ['minecraft:experience_bottle', 8, 16]],
    p2: [
      'effect give @s minecraft:resistance infinite 0 true',
      'tellraw @a[distance=..64] {"text":"Ravana unleashes his maya! Lightning falls from the sky!","color":"dark_purple","bold":true}',
      'playsound minecraft:entity.evoker.prepare_wololo hostile @a[distance=..64] ~ ~ ~ 2 0.5',
    ],
    ability: [
      'particle minecraft:witch ~ ~2 ~ 1 1 1 0.1 40 force',
      'playsound minecraft:entity.evoker.prepare_summon hostile @a ~ ~ ~ 2 0.6',
      `execute if entity @s[tag=v3_p2] at @a[distance=..14,gamemode=!creative,gamemode=!spectator,limit=2,sort=random] run summon minecraft:lightning_bolt ~ ~ ~`,
      `execute if entity @e[tag=v_mob,distance=..24] run return 0`,
      `execute positioned ~2 ~ ~2 run function ${NS}:mob/pishach`, `execute positioned ~-2 ~ ~-2 run function ${NS}:mob/naag`,
    ],
    abilityEvery: [6, 4],
  },
};
for (const [name, b] of Object.entries(BOSSES)) {
  const dir = `v3/boss/${name}`;
  fn(`v3/boss/${b.item}`, [
    `execute if entity @e[tag=${b.tag}] run return run function ${NS}:${dir}/refund`,
    `function ${NS}:${dir}/summon`,
  ]);
  fn(`${dir}/refund`, [`function ${NS}:give/${b.item}`, `tellraw @s {"text":"${b.title} is already in this world. Defeat him first!","color":"red"}`]);
  fn(`${dir}/summon`, [
    `execute rotated ~ 0 positioned ^ ^ ^6 run summon minecraft:${b.entity} ~ ~ ~ {Tags:["v3_boss","${b.tag}","v3_new"],PersistenceRequired:1b,DeathLootTable:"${NS}:entities/${name}",CustomName:{"text":"${b.title}","color":"${b.titleColor}","bold":true},CustomNameVisible:1b}`,
    `execute as @e[tag=v3_new] at @s run function ${NS}:${dir}/apply`,
    'tag @e[tag=v3_new] remove v3_new',
    `bossbar add ${NS}:${name} {"text":"${b.title}","color":"${b.titleColor}","bold":true}`,
    `bossbar set ${NS}:${name} color ${b.color}`,
    `bossbar set ${NS}:${name} style notched_10`,
    `bossbar set ${NS}:${name} max ${b.hp}`,
    `bossbar set ${NS}:${name} value ${b.hp}`,
    `bossbar set ${NS}:${name} players @a[distance=..64]`,
    `tellraw @a[distance=..64] {"text":"${b.title} has been summoned!","color":"${b.titleColor}","bold":true}`,
    'playsound minecraft:entity.wither.spawn hostile @a[distance=..64] ~ ~ ~ 1 0.6',
  ]);
  const apply = [
    ...Object.entries(b.attrs).map(([k, v]) => `attribute @s minecraft:${k} base set ${v}`),
    `attribute @s minecraft:max_health base set ${b.hp}`,
    `data modify entity @s Health set value ${b.hp}f`,
    'scoreboard players set @s v3_idle 0',
    'scoreboard players set @s v3_acd 0',
  ];
  if (name === 'ravana') {
    apply.push('item replace entity @s armor.head with minecraft:paper[minecraft:item_model="voidsmp:lanka_mukut"]');
    const heads = ['head_rakshas', 'head_daanav', 'head_pishach', 'head_chudail'];
    heads.forEach((h, i) => {
      const x = [-0.55, 0.55, -1.0, 1.0][i];
      const y = [0.05, 0.05, -0.15, -0.15][i];
      apply.push(`summon minecraft:item_display ~ ~ ~ {Tags:["v3_ravana_head","v3_hnew"],item:{id:"minecraft:paper",count:1,components:{"minecraft:item_model":"voidsmp:${h}"}},item_display:"head",transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[${x}f,${y}f,0f],scale:[0.75f,0.75f,0.75f]}}`);
    });
    apply.push('execute as @e[type=minecraft:item_display,tag=v3_hnew] run ride @s mount @e[tag=v3_new,limit=1]', 'tag @e[tag=v3_hnew] remove v3_hnew');
  }
  fn(`${dir}/apply`, apply);
  const [every, everyP2] = b.abilityEvery;
  fn(`${dir}/second`, [
    // LevelledMobs levels every mob; bosses keep their own tuned stats
    ...['max_health', 'attack_damage', 'armor', 'armor_toughness', 'knockback_resistance', 'follow_range', 'movement_speed']
      .map((a) => `attribute @s minecraft:${a} modifier remove minecraft:${a}`),
    `execute store result score @s v3_hp run data get entity @s Health`,
    `execute if score @s v3_hp matches ${b.hp + 1}.. run data modify entity @s Health set value ${b.hp}f`,
    `execute store result bossbar ${NS}:${name} value run data get entity @s Health`,
    `bossbar set ${NS}:${name} players @a[distance=..64]`,
    'execute if entity @a[distance=..80] run scoreboard players set @s v3_idle 0',
    'execute unless entity @a[distance=..80] run scoreboard players add @s v3_idle 1',
    `execute if score @s v3_idle matches 180.. run return run function ${NS}:${dir}/despawn`,
    'execute store result score @s v3_hp run data get entity @s Health',
    `execute if score @s v3_hp matches ..${b.hp / 2} unless entity @s[tag=v3_p2] run function ${NS}:${dir}/phase2`,
    'scoreboard players add @s v3_acd 1',
    `execute if entity @s[tag=!v3_p2] if score @s v3_acd matches ${every}.. if entity @a[distance=..16,gamemode=!creative,gamemode=!spectator] run function ${NS}:${dir}/ability`,
    `execute if entity @s[tag=v3_p2] if score @s v3_acd matches ${everyP2}.. if entity @a[distance=..16,gamemode=!creative,gamemode=!spectator] run function ${NS}:${dir}/ability`,
  ]);
  fn(`${dir}/phase2`, ['tag @s add v3_p2', ...b.p2]);
  fn(`${dir}/ability`, ['scoreboard players set @s v3_acd 0', ...b.ability]);
  fn(`${dir}/despawn`, [
    'data modify entity @s DeathLootTable set value "minecraft:empty"',
    'particle minecraft:large_smoke ~ ~1 ~ 1 1 1 0.05 60',
    'tp @s ~ -400 ~',
    'kill @s',
    `bossbar remove ${NS}:${name}`,
  ]);
  // loot: the unique drop always, plus a rich vanilla pool
  const dropStack = STACKS[b.drop];
  json(path.join(DD, 'loot_table', 'entities', name + '.json'), {
    type: 'minecraft:entity',
    pools: [
      { rolls: 1, entries: [{ type: 'minecraft:item', name: dropStack.id, modifier: [{ type: 'minecraft:set_components', components: dropStack.components }, { type: 'minecraft:set_count', count: { type: 'minecraft:uniform', min: 2, max: 3 } }] }] },
      ...b.extraLoot.map(([item, min, max]) => ({ rolls: 1, entries: [{ type: 'minecraft:item', name: item, modifier: [{ type: 'minecraft:set_count', count: { type: 'minecraft:uniform', min, max } }] }] })),
    ],
  });
}

// ------------------------------------------------------------------ hook into load/tick tags
const tagFile = (t) => path.join(DP, 'data/minecraft/tags/function', t + '.json');
for (const [t, f] of [['load', 'v3/load'], ['tick', 'v3/tick']]) {
  const cur = JSON.parse(fs.readFileSync(tagFile(t), 'utf8'));
  if (!cur.values.includes(`${NS}:${f}`)) cur.values.push(`${NS}:${f}`);
  json(tagFile(t), cur);
}

// ------------------------------------------------------------------ resource pack assets
function saveT(rel, entry) {
  const img = entry.frames.length > 1 ? T.strip(entry.frames) : entry.frames[0];
  write(path.join(RA, 'textures', rel + '.png'), T.encodePng(img));
  const meta = path.join(RA, 'textures', rel + '.png.mcmeta');
  if (entry.frames.length > 1) json(meta, { animation: { frametime: entry.frametime || 2 } });
  else fs.rmSync(meta, { force: true });
}
const itemDef = (id, model) => json(path.join(RA, 'items', id + '.json'), { model: { type: 'minecraft:model', model: model || `${NS}:item/${id}` } });
const modelGen = (id, parent) => json(path.join(RA, 'models/item', id + '.json'), { parent, textures: { layer0: `${NS}:item/${id}` } });
// armor icons and worn layers recoloured from vanilla
for (const [set, s] of Object.entries(SETS)) {
  for (const [piece] of PIECES) {
    const id = `${set}_${piece}`;
    write(path.join(RA, 'textures/item', id + '.png'), recolor(`assets/minecraft/textures/item/${s.base}_${piece}.png`, s.stops));
    modelGen(id, 'minecraft:item/generated');
    itemDef(id);
  }
  write(path.join(RA, 'textures/entity/equipment/humanoid', set + '.png'), recolor(`assets/minecraft/textures/entity/equipment/humanoid/${s.base}.png`, s.stops));
  write(path.join(RA, 'textures/entity/equipment/humanoid_leggings', set + '.png'), recolor(`assets/minecraft/textures/entity/equipment/humanoid_leggings/${s.base}.png`, s.stops));
  json(path.join(RA, 'equipment', set + '.json'), { layers: { humanoid: [{ texture: `${NS}:${set}` }], humanoid_leggings: [{ texture: `${NS}:${set}` }] } });
}
write(path.join(RA, 'textures/entity/equipment/humanoid/jetpack.png'), recolor('assets/minecraft/textures/entity/equipment/humanoid/iron.png', ['#111827', '#374151', '#9ca3af', '#f97316', '#fde68a']));
json(path.join(RA, 'equipment', 'jetpack.json'), { layers: { humanoid: [{ texture: `${NS}:jetpack` }] } });
// procedural icons
const HANDHELD = new Set([...Object.keys(GUNS), 'grappling_hook']);
for (const [id, entry] of Object.entries({ ...A.guns, ...A.icons })) {
  saveT(`item/${id}`, entry);
  modelGen(id, HANDHELD.has(id) ? 'minecraft:item/handheld' : 'minecraft:item/generated');
  itemDef(id);
}
// shields: a flat plate + handle model using the vanilla shield display transforms
const SHIELD_DISPLAY = JSON.parse(jarFile('assets/minecraft/models/item/shield.json')).display;
const SHIELD_BLOCK_DISPLAY = JSON.parse(jarFile('assets/minecraft/models/item/shield_blocking.json')).display;
for (const [id, img] of Object.entries(A.shields)) {
  write(path.join(RA, 'textures/item', id + '.png'), T.encodePng(img));
  const tex = `${NS}:item/${id}`;
  const face = (uv) => ({ uv, texture: '#face' });
  const elements = [
    { from: [-6, -11, 1], to: [6, 11, 2], faces: { north: face([0, 0, 16, 16]), south: face([0, 0, 16, 16]), east: face([0, 0, 1, 16]), west: face([15, 0, 16, 16]), up: face([0, 0, 16, 1]), down: face([0, 15, 16, 16]) } },
    { from: [-1, -3, -5], to: [1, 3, 1], faces: { north: face([7, 6, 9, 10]), south: face([7, 6, 9, 10]), east: face([7, 6, 9, 10]), west: face([7, 6, 9, 10]), up: face([7, 6, 9, 7]), down: face([7, 9, 9, 10]) } },
  ];
  json(path.join(RA, 'models/item', id + '.json'), { textures: { face: tex, particle: tex }, elements, display: SHIELD_DISPLAY });
  json(path.join(RA, 'models/item', id + '_blocking.json'), { parent: `${NS}:item/${id}`, display: SHIELD_BLOCK_DISPLAY });
  json(path.join(RA, 'items', id + '.json'), {
    model: { type: 'minecraft:condition', property: 'minecraft:using_item', on_false: { type: 'minecraft:model', model: `${NS}:item/${id}` }, on_true: { type: 'minecraft:model', model: `${NS}:item/${id}_blocking` } },
  });
}

// ------------------------------------------------------------------ validate
let n = 0;
for (const root of [path.join(DD), RP]) {
  (function walk(d) {
    for (const e of fs.readdirSync(d, { withFileTypes: true })) {
      const p = path.join(d, e.name);
      if (e.isDirectory()) walk(p);
      else if (/\.(json|mcmeta)$/.test(e.name)) { JSON.parse(fs.readFileSync(p, 'utf8')); n++; }
    }
  })(root);
}
console.log(`v3 items: ${ALL_IDS.length}, recipes: ${RECIPE_IDS.length}, json validated: ${n}`);
module.exports = { ALL_IDS };
