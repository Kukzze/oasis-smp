// Gamer's Oasis Arsenal v5: a wave of ~530 craftable items (elemental and legendary weapons, guns, staffs, bows,
// grenades, gadgets, armour, tools, charms, relics, foods and elixirs), built from v5data.js.
// Writes only v5-owned paths into custom/dp and custom/rp (function/v5, recipe/v5, advancement/v5, enchantment/v5,
// give/<v5 id>, assets/voidsmp/{items,models/item,textures/item}/v5, equipment v5_*), plus custom/v5-meta.json for
// the website. Every on-hit ability is a data-driven enchantment; every right-click item goes through one shared
// ray engine (function/v5/shot). Usage: node v5.js
'use strict';
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');
const PNG = require('../../rp-work/gen/png.js');
const A = require('./v5art.js');
const D = require('./v5data.js');

const ROOT = path.resolve(__dirname, '..');
const DP = path.join(ROOT, 'dp');
const RP = path.join(ROOT, 'rp');
const NS = 'voidsmp';
const DD = path.join(DP, 'data', NS);
const RA = path.join(RP, 'assets', NS);
const CLIENT = path.resolve(ROOT, '..', 'rp-work', 'client.jar');
const { I } = D;

function write(file, content) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, content);
}
const json = (file, obj) => write(file, JSON.stringify(obj, null, 2) + '\n');
const fn = (name, lines) => write(path.join(DD, 'function', name + '.mcfunction'), lines.flat(Infinity).filter((l) => l !== null && l !== undefined).join('\n') + '\n');
const text = (t, color, extra = {}) => ({ text: t, color, italic: false, ...extra });
const snbtVal = (v) => JSON.stringify(v);
const itemString = (base, comps) => `minecraft:${base}[${Object.entries(comps).map(([k, v]) => (k.startsWith('!') ? k : `${k}=${snbtVal(v)}`)).join(',')}]`;
const has = (slot, id) => `items entity @s ${slot} *[minecraft:custom_data~{${NS}:"${id}"}]`;
// flags are stored as true (1b). Items made before that fix carry 1 (give) or 1.0d (crafted), so checks accept all three.
const FLAG_FORMS = ['1b', '1', '1d'];
const flagForms = (slot, flag) => FLAG_FORMS.map((v) => `items entity @s ${slot} *[minecraft:custom_data~{${flag}:${v}}]`);
const unlessFlagged = (slot, flag) => flagForms(slot, flag).map((c) => 'unless ' + c).join(' ');
const TARGETS = `type=!#${NS}:non_living,type=!#${NS}:v5_friendly,tag=!v5_src`;
const SRC = '@a[tag=v5_src,limit=1]';
const roman = (n) => ['', 'I', 'II', 'III', 'IV', 'V', 'VI', 'VII'][n] || String(n);
const fmt = (n) => (Number.isInteger(n) ? String(n) : n.toFixed(2).replace(/0+$/, '').replace(/\.$/, ''));

// ------------------------------------------------------------------ clean owned outputs
const MANIFEST = path.join(ROOT, 'v5-manifest.json');
if (fs.existsSync(MANIFEST)) {
  for (const id of JSON.parse(fs.readFileSync(MANIFEST, 'utf8')).ids) fs.rmSync(path.join(DD, 'function', 'give', id + '.mcfunction'), { force: true });
}
for (const p of ['function/v5', 'recipe/v5', 'advancement/v5', 'enchantment/v5']) fs.rmSync(path.join(DD, p), { recursive: true, force: true });
for (const p of ['items/v5', 'models/item/v5', 'textures/item/v5']) fs.rmSync(path.join(RA, p), { recursive: true, force: true });
for (const f of fs.existsSync(path.join(RA, 'equipment')) ? fs.readdirSync(path.join(RA, 'equipment')) : []) if (f.startsWith('v5_')) fs.rmSync(path.join(RA, 'equipment', f));
for (const sub of ['humanoid', 'humanoid_leggings']) {
  const dir = path.join(RA, 'textures/entity/equipment', sub);
  for (const f of fs.existsSync(dir) ? fs.readdirSync(dir) : []) if (f.startsWith('v5_')) fs.rmSync(path.join(dir, f));
}

// ------------------------------------------------------------------ client jar access (vanilla textures, item ids)
const jar = (() => {
  const buf = fs.readFileSync(CLIENT);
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
    if (!e) throw new Error('missing in client jar: ' + name);
    const start = e.local + 30 + buf.readUInt16LE(e.local + 26) + buf.readUInt16LE(e.local + 28);
    const data = buf.subarray(start, start + e.csize);
    return e.method === 8 ? zlib.inflateRawSync(data) : Buffer.from(data);
  };
  read.has = (name) => map.has(name);
  return read;
})();
const hexRgb = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16));
function recolorImg(jarPath, stops) {
  const raw = jar(jarPath);
  const png = PNG.decode(raw);
  const S = stops.map(hexRgb);
  const { data } = png;
  // grayscale PNGs mark transparency with a tRNS key value that the decoder does not apply
  const trns = raw.indexOf('tRNS');
  if (raw[25] === 0 && trns > 0) {
    const key = raw.readUInt16BE(trns + 4) * (raw[24] === 16 ? 1 / 257 : 255 / ((1 << raw[24]) - 1));
    for (let i = 0; i < data.length; i += 4) if (Math.abs(data[i] - key) < 0.5) data[i + 3] = 0;
  }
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
  return { w: png.width, h: png.height, px: data };
}
const itemExists = (id) => jar.has(`assets/minecraft/items/${id.replace('minecraft:', '')}.json`);

// ------------------------------------------------------------------ registry
const ITEMS = {};
const META = {};
function add(id, def) {
  if (ITEMS[id]) throw new Error('duplicate v5 id ' + id);
  const comps = {
    'minecraft:item_model': `${NS}:v5/${id}`,
    'minecraft:custom_name': text(def.name, def.color, { bold: true }),
    'minecraft:lore': [
      ...(def.flavor ? [text(def.flavor, 'gray')] : []),
      ...(def.does || []).map((l) => text(l, 'yellow')),
      ...(def.info || []).map((l) => text(l, 'aqua')),
    ],
    'minecraft:custom_data': { [NS]: id, ...(def.data || {}) },
    'minecraft:rarity': def.rarity || 'epic',
    ...(def.comps || {}),
  };
  ITEMS[id] = { id, base: def.base, comps, recipe: def.recipe, count: def.count || 1, art: def.art, group: def.group };
  META[id] = { group: def.group, ability: def.does || [], flavor: def.flavor || '' };
}
const mod = (id, type, amount, slot, operation = 'add_value', n = '') => ({ type: `minecraft:${type}`, id: `${NS}:v5_${id}_${type}${n}`, amount, operation, slot });
const weaponMods = (id, dmg, speed, extra = {}) => [
  mod(id, 'attack_damage', dmg - 1, 'mainhand'),
  mod(id, 'attack_speed', speed - 4, 'mainhand'),
  ...Object.entries(extra).map(([k, v]) => mod(id, k, v, 'mainhand', k === 'movement_speed' ? 'add_multiplied_base' : 'add_value')),
];
const enchComp = (levels) => ({ 'minecraft:enchantments': levels });
const COA = (cd, group) => ({ 'minecraft:unbreakable': {}, ...(cd ? { 'minecraft:use_cooldown': { seconds: cd, cooldown_group: `${NS}:v5_${group}` } } : {}) });
const STACKABLE_STICK = (n) => ({ '!minecraft:max_damage': {}, '!minecraft:damage': {}, 'minecraft:max_stack_size': n });

// ------------------------------------------------------------------ ability enchantments
const ENCH = {};
const MELEE_REQ = { type: 'minecraft:damage_source_properties', predicate: { is_direct: true } };
const SHOT_REQ = { type: 'minecraft:damage_source_properties', predicate: { tags: [{ id: '#minecraft:is_projectile', expected: true }] } };
const lin = (base, per) => ({ type: 'minecraft:linear', base, per_level_above_first: per });
const chanceReq = (p) => ({ type: 'minecraft:random_chance', chance: typeof p === 'number' ? p : { type: 'minecraft:enchantment_level', amount: p } });
const both = (a, b) => ({ type: 'minecraft:all_of', terms: [a, b] });
const mobEffect = (effect, dur, amp) => ({ type: 'minecraft:apply_mob_effect', to_apply: `minecraft:${effect}`, min_duration: dur, max_duration: dur, min_amplifier: amp, max_amplifier: amp });
const runFn = (name) => ({ type: 'minecraft:run_function', function: `${NS}:v5/fx/m/${name}` });
// parts: [kind, ...]. Returns { post: [], damage: [], knockback: [] } entries without requirements.
function abilityEffects(parts) {
  const post = []; const damage = []; const knock = [];
  const P = (affected, effect, chance) => post.push({ affected, effect, chance });
  for (const p of parts) {
    const [k] = p;
    if (k === 'mob') P('victim', mobEffect(p[1], p[2], p[3]));
    else if (k === 'self') P('attacker', mobEffect(p[1], p[2], p[3]));
    else if (k === 'self_chance') P('attacker', mobEffect(p[2], p[3], p[4]), p[1]);
    else if (k === 'ignite') P('victim', { type: 'minecraft:ignite', duration: p[1] });
    else if (k === 'zap') P('victim', runFn('zap'), p[1]);
    else if (k === 'fn') P('victim', runFn(p[1]));
    else if (k === 'fn_chance') P('victim', runFn(p[1]), p[2]);
    else if (k === 'bonus') damage.push({ effect: { type: 'minecraft:add', value: p[1] } });
    else if (k === 'bonus_undead') damage.push({ effect: { type: 'minecraft:add', value: p[1] }, req: { type: 'minecraft:entity_properties', entity: 'this', predicate: { 'minecraft:entity_type': '#minecraft:sensitive_to_smite' } } });
    else if (k === 'bonus_glowing') damage.push({ effect: { type: 'minecraft:add', value: p[1] }, req: { type: 'minecraft:entity_properties', entity: 'this', predicate: { effects: { 'minecraft:glowing': {} } } } });
    else if (k === 'knockback') knock.push({ effect: { type: 'minecraft:add', value: p[1] } });
    else throw new Error('unknown ability part ' + k);
  }
  return { post, damage, knock };
}
function defineEnch(key, title, maxLevel, built, projectile = false) {
  const base = projectile ? SHOT_REQ : MELEE_REQ;
  const effects = {};
  if (built.post.length) {
    effects['minecraft:post_attack'] = built.post.map((e) => ({
      enchanted: 'attacker',
      affected: e.affected,
      effect: e.effect,
      requirements: e.chance !== undefined ? both(base, chanceReq(e.chance)) : base,
    }));
  }
  if (built.damage.length) effects['minecraft:damage'] = built.damage.map((e) => ({ effect: e.effect, requirements: e.req ? both(base, e.req) : base }));
  if (built.knock.length) effects['minecraft:knockback'] = built.knock.map((e) => ({ effect: e.effect, requirements: base }));
  ENCH[key] = {
    anvil_cost: 8,
    description: { text: title },
    effects,
    exclusive_set: `#${NS}:v5_abilities`,
    max_cost: { base: 1, per_level_above_first: 0 },
    max_level: maxLevel,
    min_cost: { base: 1, per_level_above_first: 0 },
    slots: ['mainhand'],
    supported_items: `#${NS}:v5_unenchantable`,
    weight: 1,
  };
  return `${NS}:v5/${key}`;
}
// elemental abilities scale with the enchantment level
const ELEMENT_ABILITY = {
  ember: () => ({ post: [{ affected: 'victim', effect: { type: 'minecraft:ignite', duration: lin(3, 2) } }], damage: [], knock: [] }),
  frost: () => ({ post: [{ affected: 'victim', effect: { type: 'minecraft:all_of', effects: [mobEffect('slowness', lin(2, 1), lin(0, 1)), mobEffect('mining_fatigue', 3, 0), runFn('frost')] } }], damage: [], knock: [] }),
  venom: () => ({ post: [{ affected: 'victim', effect: mobEffect('poison', lin(3, 1), lin(0, 0.5)) }], damage: [], knock: [] }),
  storm: () => ({ post: [{ affected: 'victim', effect: runFn('zap'), chance: lin(0.2, 0.1) }], damage: [], knock: [] }),
  shadow: () => ({ post: [{ affected: 'victim', effect: { type: 'minecraft:all_of', effects: [mobEffect('blindness', lin(1, 1), 0), mobEffect('weakness', lin(2, 1), 0)] } }], damage: [], knock: [] }),
  radiant: () => ({ post: [{ affected: 'victim', effect: mobEffect('glowing', 4, 0) }], damage: [{ effect: { type: 'minecraft:add', value: lin(2, 2) }, req: { type: 'minecraft:entity_properties', entity: 'this', predicate: { 'minecraft:entity_type': '#minecraft:sensitive_to_smite' } } }], knock: [] }),
  tide: () => ({ post: [{ affected: 'victim', effect: mobEffect('slowness', 2, 0) }], damage: [], knock: [{ effect: { type: 'minecraft:add', value: lin(1, 0.5) } }] }),
  gale: () => ({ post: [{ affected: 'victim', effect: mobEffect('levitation', 1, lin(1, 1)) }], damage: [], knock: [] }),
  quake: () => ({ post: [{ affected: 'victim', effect: runFn('quake'), chance: lin(0.15, 0.1) }], damage: [], knock: [] }),
  blood: () => ({ post: [{ affected: 'attacker', effect: mobEffect('regeneration', 2, lin(0, 0.5)), chance: lin(0.25, 0.1) }], damage: [], knock: [] }),
  void: () => ({ post: [{ affected: 'victim', effect: mobEffect('wither', lin(2, 1), 0) }], damage: [], knock: [] }),
  crystal: () => ({ post: [], damage: [{ effect: { type: 'minecraft:add', value: lin(1, 1) } }], knock: [] }),
};
const ELEMENT_TITLE = { ember: 'Ember Strike', frost: 'Frostbite', venom: 'Venom', storm: 'Chain Lightning', shadow: 'Umbral Curse', radiant: 'Dawnlight', tide: 'Undertow', gale: 'Updraft', quake: 'Shockwave', blood: 'Bloodthirst', void: 'Void Rot', crystal: 'Prism Edge' };
for (const el of Object.keys(D.ELEMENTS)) {
  defineEnch(el, ELEMENT_TITLE[el], 5, ELEMENT_ABILITY[el]());
  defineEnch(`${el}_shot`, ELEMENT_TITLE[el], 5, ELEMENT_ABILITY[el](), true);
}

// ------------------------------------------------------------------ elemental melee (11 archetypes x 12 elements)
const ANIM_FOR = { ember: 'flame', frost: 'shimmer', venom: 'pulse', storm: 'spark', shadow: 'pulse', radiant: 'shimmer', tide: 'shimmer', gale: 'shimmer', quake: 'pulse', blood: 'pulse', void: 'twinkle', crystal: 'twinkle' };
for (const [el, e] of Object.entries(D.ELEMENTS)) {
  for (const [arch, a] of Object.entries(D.ARCHETYPES)) {
    const id = `${el}_${arch}`;
    add(id, {
      base: a.base, name: `${e.adj} ${a.noun}`, color: e.color, group: 'Elemental weapons', rarity: 'rare',
      flavor: `An elemental ${a.noun.toLowerCase()} of ${el}`,
      does: [`On hit: ${e.does.toLowerCase().replace(/^./, (c) => c.toUpperCase())}`],
      comps: { 'minecraft:attribute_modifiers': weaponMods(id, a.dmg, a.speed, a.extra), ...enchComp({ [`${NS}:v5/${el}`]: a.lvl }), 'minecraft:unbreakable': {} },
      recipe: { pattern: a.pattern, key: { P: e.p, Q: e.q, B: a.B, A: D.SHARD, ...(a.X ? { X: a.X } : {}) } },
      art: { kind: 'melee', shape: arch, pal: e.pal, motif: e.motif, anim: ANIM_FOR[el], spear: a.base.endsWith('_spear'), model3d: a.model3d },
    });
  }
}

// ------------------------------------------------------------------ legendary melee
for (const L of D.LEGEND_MELEE) {
  const ench = defineEnch(`legend/${L.id}`, L.name, 1, abilityEffects(L.ab));
  add(L.id, {
    base: L.base, name: L.name, color: L.color, group: 'Legendary weapons', flavor: L.flavor, does: L.does,
    data: L.held ? { v5nv: true } : {},
    comps: { 'minecraft:attribute_modifiers': weaponMods(L.id, L.dmg, L.speed, L.extra), ...enchComp({ [ench]: 1, ...(L.ench || {}) }), 'minecraft:unbreakable': {} },
    recipe: L.recipe,
    art: { kind: 'melee', shape: L.art, pal: L.pal, anim: L.anim || 'shimmer', spear: L.base.endsWith('_spear'), model3d: L.model3d },
  });
}

// ------------------------------------------------------------------ bows
for (const [el, e] of Object.entries(D.ELEMENTS)) {
  const id = `${el}_bow`;
  add(id, {
    base: 'bow', name: `${e.adj} Longbow`, color: e.color, group: 'Bows', rarity: 'rare', flavor: `A bow strung with ${el}`,
    does: [`Arrows: ${e.does.toLowerCase()}`],
    comps: { ...enchComp({ 'minecraft:power': 4, [`${NS}:v5/${el}_shot`]: 2 }), 'minecraft:unbreakable': {} },
    recipe: { pattern: [' PA', 'QB ', ' P '], key: { P: e.p, Q: e.q, A: D.SHARD, B: I('bow') } },
    art: { kind: 'bow', pal: e.pal, motif: e.motif },
  });
}
for (const B of D.LEGEND_BOWS) {
  const ench = defineEnch(`legend/${B.id}`, B.name, 1, abilityEffects(B.ab), true);
  add(B.id, {
    base: 'bow', name: B.name, color: B.color, group: 'Bows', flavor: B.flavor, does: B.does,
    comps: { ...enchComp({ ...B.ench, [ench]: 1 }), 'minecraft:unbreakable': {} },
    recipe: B.recipe, art: { kind: 'bow', pal: B.pal, anim: B.anim },
  });
}

// ------------------------------------------------------------------ ray-fired items: staffs, wands, guns, grenades, gadgets
const USE_C = []; // carrot on a stick dispatch lines
const USE_W = []; // warped fungus on a stick dispatch lines
const ACTIONS = {}; // id -> function lines
// a shot through the shared engine. dmg/aoe are whole health points (2 = one heart).
function shot(s) {
  const o = {
    dmg: Math.max(0, Math.round(s.dmg || 0)), steps: Math.round((s.range || 32) * 2), pat: s.pat || 'p1', trail: s.trail || 'minecraft:crit',
    fx: s.fx || 'none', imp: s.imp || 'none', aoe: Math.round(s.aoe || 0), r: s.r || 3, pierce: s.pierce ? 1 : 0,
    sound: s.sound || 'minecraft:entity.firework_rocket.blast', pitch: s.pitch || 1,
  };
  return `function ${NS}:v5/shot/go {dmg:${o.dmg},steps:${o.steps},pat:"${o.pat}",trail:"${o.trail}",fx:"${o.fx}",imp:"${o.imp}",aoe:${o.aoe},r:${o.r},pierce:${o.pierce},sound:"${o.sound}",pitch:${o.pitch}}`;
}
const ammoLines = (ammo, perUse = 1) => [
  `execute unless ${has('container.*', ammo)} run return run title @s actionbar {"text":"No ${D.AMMO_NAME[ammo]}! Craft some first.","color":"red"}`,
  `clear @s *[minecraft:custom_data~{${NS}:"${ammo}"}] ${perUse}`,
];
const IMPACT_TEXT = { boom: 'explodes', meteor: 'explodes violently', zap: 'chains lightning', frost: 'freezes the area', flame: 'burns', poison: 'poisons the area', smoke: 'leaves blinding smoke', flash: 'blinds everyone nearby', gravity: 'pulls enemies in', heal: 'heals players', gust: 'throws enemies up', splash: 'slows the area', void: 'withers the area', shards: 'bursts into shards', souls: 'releases souls', net: 'roots enemies', reveal: 'reveals creatures', quake: 'shakes the ground' };
const FX_TEXT = { fire: 'burns', frost: 'freezes', poison: 'poisons', wither: 'withers', zap: 'chain lightning', blind: 'blinds', mark: 'marks (glowing)', slow: 'slows', launch: 'launches', stun: 'stuns', drain: 'heals you', pull: 'pulls the target in', heal: 'heals the target', stone: 'petrifies' };

// elemental staffs and wands
for (const [el, e] of Object.entries(D.ELEMENTS)) {
  for (const [kind, k] of [['staff', { dmg: 7, range: 36, cd: 2.5, noun: 'Staff', core: true }], ['wand', { dmg: 4, range: 24, cd: 1.2, noun: 'Wand' }]]) {
    const id = `${el}_${kind}`;
    const imp = kind === 'staff' ? e.imp : 'none';
    USE_W.push(`execute if ${has('weapon.mainhand', id)} run return run function ${NS}:v5/act/${id}`);
    ACTIONS[id] = [shot({ dmg: k.dmg, range: k.range, trail: e.trail, fx: e.fx, imp, sound: 'minecraft:entity.evoker.cast_spell', pitch: kind === 'staff' ? 1.2 : 1.6 })];
    add(id, {
      base: 'warped_fungus_on_a_stick', name: `${e.adj} ${k.noun}`, color: e.color, group: 'Staffs and wands', rarity: kind === 'staff' ? 'epic' : 'rare',
      flavor: `Channels the power of ${el}`,
      does: [`Right-click: a ${el} bolt for ${k.dmg} damage that ${FX_TEXT[e.fx] || 'hits hard'}`, ...(imp !== 'none' ? [`Impact ${IMPACT_TEXT[imp]}`] : []), `${k.cd}s cooldown, ${k.range} block range`],
      data: { v5w: true },
      comps: COA(k.cd, id),
      recipe: kind === 'staff'
        ? { pattern: ['QPQ', ' C ', ' S '], key: { P: e.p, Q: e.q, C: D.ARCANE_CORE, S: I('stick') } }
        : { pattern: ['  P', ' S ', 'Q  '], key: { P: e.p, Q: e.q, S: I('stick') } },
      art: { kind: kind === 'staff' ? 'staff' : 'wand', shape: e.staff, pal: e.pal, motif: e.motif, anim: ANIM_FOR[el] },
    });
  }
}
// legendary staffs
for (const S of D.LEGEND_STAFFS) {
  USE_W.push(`execute if ${has('weapon.mainhand', S.id)} run return run function ${NS}:v5/act/${S.id}`);
  ACTIONS[S.id] = S.shot ? [shot(S.shot)] : [`function ${NS}:v5/spell/${S.self}`];
  add(S.id, {
    base: 'warped_fungus_on_a_stick', name: S.name, color: S.color, group: 'Legendary staffs', flavor: S.flavor, does: S.does,
    data: { v5w: true }, comps: COA(S.cd, S.id), recipe: S.recipe,
    art: { kind: 'staff', shape: S.head, pal: S.pal, anim: S.anim || 'shimmer', model3d: S.model3d },
  });
}
// guns: every model in three marks
const PAT_PELLETS = { p1: 1, p2: 2, p3: 3, p5: 5, p6: 6, p9: 9, cone: 5 };
D.GUNS.forEach((g, gi) => {
  D.MARKS.forEach((m, mi) => {
    const id = `${g.id}_${m.suf}`;
    const dmg = Math.max(g.dmg ? 1 : 0, Math.round(g.dmg * m.mult));
    const aoe = Math.round((g.aoe || 0) * m.mult);
    const range = Math.round(g.range * m.range);
    const pel = PAT_PELLETS[g.pat];
    USE_C.push(`execute if ${has('weapon.mainhand', id)} run return run function ${NS}:v5/act/${id}`);
    const fire = [];
    if (g.fuel) {
      fire.push(`execute unless score @s v5_fl matches 1.. unless ${has('container.*', 'fuel')} run return run title @s actionbar {"text":"No Fuel Canisters!","color":"red"}`);
      fire.push(`execute unless score @s v5_fl matches 1.. run clear @s *[minecraft:custom_data~{${NS}:"fuel"}] 1`);
      fire.push(`execute unless score @s v5_fl matches 1.. run scoreboard players set @s v5_fl ${g.fuel}`);
      fire.push('scoreboard players remove @s v5_fl 1');
    } else fire.push(...ammoLines(g.ammo));
    fire.push(shot({ dmg, range, pat: g.pat, trail: g.trail, fx: g.fx, imp: g.imp, aoe, r: g.r, pierce: g.pierce, sound: g.sound, pitch: g.pitch }));
    ACTIONS[id] = fire;
    const stat = g.imp === 'boom' ? `${aoe} blast damage in a ${g.r}-block radius` : `${dmg} damage${pel > 1 ? ` x ${pel} pellets` : ''}`;
    const extras = [g.auto && 'hold to fire', g.zoom && 'sneak to zoom', g.pierce && 'pierces targets', g.heavy && 'heavy (slows you)', g.fx && FX_TEXT[g.fx], g.imp && g.imp !== 'boom' && IMPACT_TEXT[g.imp]].filter(Boolean);
    add(id, {
      base: 'carrot_on_a_stick', name: `${g.name} ${m.n}`, color: m.color, group: `Guns: ${g.cls === 'Energy' ? 'energy weapons' : g.cls.toLowerCase() + (g.cls === 'Heavy' ? ' weapons' : 's')}`,
      rarity: mi === 2 ? 'epic' : mi === 1 ? 'rare' : 'uncommon',
      flavor: `${g.cls === 'Energy' ? 'Energy weapon' : g.cls}. Right-click to fire (uses ${D.AMMO_NAME[g.fuel ? 'fuel' : g.ammo]})`,
      does: [`${stat}, ${range} block range, ${g.cd}s between shots`, ...(extras.length ? [extras.join(', ').replace(/^./, (c) => c.toUpperCase())] : [])],
      data: { v5c: true, ...(g.zoom ? { v5zoom: true } : {}), ...(g.heavy ? { v5heavy: true } : {}) },
      comps: COA(g.cd, id),
      recipe: { pattern: g.pattern, key: { M: m.M, ...(g.core === 'energy' ? { E: D.ENERGY_CORE } : { C: D.GUN_CORE }), ...g.key } },
      art: { kind: 'gun', spec: { metal: m.metal, wood: m.wood, accent: D.GUN_ACCENT[(gi + mi * 3) % D.GUN_ACCENT.length], ...g.art, ...(g.energy ? { energy: g.energy, halo: mi === 2 ? g.energy : undefined } : {}), ...(mi === 2 && !g.energy ? { halo: '#a855f7' } : {}) }, anim: g.energy || g.art.flash || g.auto ? 'flash' : null },
    });
  });
});
// ammo and grenades
for (const [id, a] of Object.entries(D.AMMO_NEW)) {
  add(id, { base: a.base, name: a.name, color: a.color, group: 'Ammo and parts', rarity: 'uncommon', flavor: a.lore, comps: { 'minecraft:max_stack_size': 64 }, recipe: { shapeless: a.recipe.shapeless }, count: a.count, art: { kind: 'icon', shape: a.icon, pal: a.pal, anim: a.anim } });
}
for (const g of D.GRENADES) {
  USE_C.push(`execute if ${has('weapon.mainhand', g.id)} run return run function ${NS}:v5/act/${g.id}`);
  ACTIONS[g.id] = [`clear @s *[minecraft:custom_data~{${NS}:"${g.id}"}] 1`, shot({ dmg: 0, range: 22, trail: 'minecraft:smoke', imp: g.imp, aoe: g.aoe, r: g.r, sound: 'minecraft:entity.snowball.throw', pitch: 0.6 })];
  add(g.id, {
    base: 'carrot_on_a_stick', name: g.name, color: g.color, group: 'Grenades and gadgets', rarity: 'uncommon', flavor: 'Right-click to throw (up to 22 blocks)', does: [g.does],
    data: { v5c: true }, comps: { ...STACKABLE_STICK(16), 'minecraft:use_cooldown': { seconds: 1, cooldown_group: `${NS}:v5_grenade` } },
    recipe: { shapeless: g.recipe.shapeless }, count: g.count, art: { kind: 'icon', shape: g.icon || 'grenade', pal: g.pal },
  });
}
for (const g of D.GADGETS) {
  USE_C.push(`execute if ${has('weapon.mainhand', g.id)} run return run function ${NS}:v5/act/${g.id}`);
  const act = [];
  if (g.fuel) act.push(...ammoLines('fuel'));
  if (g.ammo) act.push(...ammoLines(g.ammo));
  act.push(g.shot ? shot(g.shot) : `function ${NS}:v5/spell/${g.self}`);
  ACTIONS[g.id] = act;
  add(g.id, {
    base: 'carrot_on_a_stick', name: g.name, color: g.color, group: 'Grenades and gadgets', flavor: 'Gadget', does: [g.does],
    data: { v5c: true }, comps: COA(g.cd, g.id), recipe: g.recipe,
    art: g.art[0] === 'gun' ? { kind: 'gun', spec: g.gun } : { kind: g.art[0], shape: g.art[1], pal: g.pal, anim: g.anim },
  });
}

// ------------------------------------------------------------------ armour
const SET_FUNCS = {};
function armorSet(set, def) {
  for (const [piece, slot, armor] of D.PIECES) {
    const id = `${set}_${piece}`;
    const tough = def.mythic ? 3 : 2;
    const mods = [
      mod(id, 'armor', armor, slot),
      mod(id, 'armor_toughness', tough, slot),
      ...(def.mythic ? [mod(id, 'knockback_resistance', 0.1, slot)] : []),
      mod(id, def.attr[0], def.attr[1], slot, def.attr[2] || 'add_value', '_bonus'),
    ];
    add(id, {
      base: `${def.mythic ? 'netherite' : 'diamond'}_${piece}`, name: `${def.name} ${piece === 'chestplate' ? 'Chestplate' : piece[0].toUpperCase() + piece.slice(1)}`,
      color: def.color, group: def.mythic ? 'Mythic armour' : 'Elemental armour', rarity: def.mythic ? 'epic' : 'rare',
      flavor: `Part of the ${def.name} set`, does: [`Full set: ${def.bonusText}`],
      data: { [`${NS}_set`]: `v5_${set}` },
      comps: { 'minecraft:equippable': { slot, asset_id: `${NS}:v5_${set}`, equip_sound: `minecraft:item.armor.equip_${def.mythic ? 'netherite' : 'diamond'}` }, 'minecraft:attribute_modifiers': mods },
      recipe: def.recipe(piece),
      art: { kind: 'armor', look: def.look, piece, stops: def.stops, set },
    });
  }
  const lines = [];
  for (const [eff, amp] of def.bonus) lines.push(amp < 0 ? null : `effect give @s minecraft:${eff} ${eff === 'night_vision' ? 15 : 3} ${amp} true`);
  for (const c of def.clear || []) lines.push(`effect clear @s minecraft:${c}`);
  if (def.sneak) lines.push(`execute if predicate ${NS}:sneaking run effect give @s minecraft:${def.sneak[0]} 2 ${def.sneak[1]} true`);
  if (def.glide) lines.push(`execute if predicate ${NS}:sneaking if predicate ${NS}:v3/airborne run effect give @s minecraft:slow_falling 2 0 true`);
  if (def.every30) lines.push(`execute if score #s30 v5_sec matches 0 run effect give @s minecraft:${def.every30[0]} ${def.every30[2]} ${def.every30[1]} true`);
  SET_FUNCS[set] = lines;
}
const ARMOR_STOPS_FROM_PAL = (p) => ['#0a0a0f', p.D, p.M, p.L, '#ffffff'];
for (const [el, e] of Object.entries(D.ELEMENTS)) {
  const a = D.ARMOR_ELEMENTAL[el];
  armorSet(el, {
    name: e.adj, color: e.color, look: 'diamond', stops: ARMOR_STOPS_FROM_PAL(e.pal), attr: a.attr, bonus: a.bonus, bonusText: a.bonusText,
    clear: a.clear, sneak: a.sneak, glide: a.glide, every30: a.every30,
    recipe: (piece) => ({ pattern: [' A ', 'PBP', ' Q '], key: { A: D.SHARD, P: e.p, Q: e.q, B: I(`diamond_${piece}`) } }),
  });
}
for (const [set, m] of Object.entries(D.ARMOR_MYTHIC)) {
  armorSet(set, {
    ...m, mythic: true,
    recipe: (piece) => ({ pattern: ['MTM', ' B ', ' M '], key: { M: m.mat, T: D.TITAN, B: I(`netherite_${piece}`) } }),
  });
}

// ------------------------------------------------------------------ tools
const TOOL_STATS = {
  diamond: { pickaxe: [5, 1.2], axe: [9, 1.0], shovel: [5.5, 1.0], hoe: [1, 4.0] },
  netherite: { pickaxe: [6, 1.2], axe: [10, 1.0], shovel: [6.5, 1.0], hoe: [1, 4.0] },
};
for (const [theme, t] of Object.entries(D.TOOL_THEMES)) {
  for (const [kind, noun] of Object.entries(D.TOOL_KINDS)) {
    const id = `${theme}_${kind}`;
    const [dmg, spd] = TOOL_STATS[t.tier][kind];
    const ench = { ...t.ench };
    add(id, {
      base: `${t.tier}_${kind}`, name: `${t.adj} ${noun}`, color: t.color, group: 'Tools', rarity: 'rare', flavor: `A ${t.tier} ${noun.toLowerCase()} reforged`, does: [t.does],
      comps: {
        ...enchComp(ench),
        'minecraft:attribute_modifiers': [mod(id, 'attack_damage', dmg - 1, 'mainhand'), mod(id, 'attack_speed', spd - 4, 'mainhand'), ...t.attr.map(([k, v, op], i) => mod(id, k, v, 'mainhand', op, `_${i}`))],
      },
      recipe: { pattern: [' X ', 'YBY', ' X '], key: { X: t.mats[0], Y: t.mats[1], B: I(`${t.tier}_${kind}`) } },
      art: { kind: 'tool', shape: kind, pal: t.pal, motif: t.motif },
    });
  }
}
for (const p of D.PAXELS) {
  const id = `${p.tier}_paxel`;
  const rules = [
    { blocks: `#minecraft:incorrect_for_${p.tier}_tool`, correct_for_drops: false },
    ...['pickaxe', 'axe', 'shovel'].map((k) => ({ blocks: `#minecraft:mineable/${k}`, speed: p.speed, correct_for_drops: true })),
  ];
  add(id, {
    base: `${p.tier}_pickaxe`, name: p.name, color: p.color, group: 'Tools', rarity: 'uncommon', flavor: 'Pickaxe, axe and shovel in one', does: ['Mines stone, wood and dirt at full speed'],
    comps: { 'minecraft:tool': { rules, default_mining_speed: 1, damage_per_block: 1 }, 'minecraft:attribute_modifiers': [mod(id, 'attack_damage', p.dmg - 1, 'mainhand'), mod(id, 'attack_speed', 1.2 - 4, 'mainhand')] },
    recipe: { shapeless: [I(`${p.tier}_pickaxe`), I(`${p.tier}_axe`), I(`${p.tier}_shovel`), D.SHARD] },
    art: { kind: 'tool', shape: 'paxel', pal: p.pal },
  });
}

// ------------------------------------------------------------------ charms and relics
const ATTR_TEXT = (k, v, op) => {
  const name = k.replace(/_/g, ' ');
  const sign = v > 0 ? '+' : '';
  return op === 'add_multiplied_base' ? `${sign}${Math.round(v * 100)}% ${name}` : `${sign}${fmt(v)} ${name}`;
};
const CHARM_FX = [];
for (const c of D.CHARMS) {
  const lines = c.a.map(([k, v, op]) => ATTR_TEXT(k, v, op));
  if (c.fx) { lines.push(`${c.fx[0].replace(/_/g, ' ').replace(/^./, (s) => s.toUpperCase())}`); CHARM_FX.push(`execute as @a if ${has('weapon.offhand', c.id)} run effect give @s minecraft:${c.fx[0]} ${c.fx[0] === 'night_vision' ? 15 : 3} ${c.fx[1]} true`); }
  add(c.id, {
    base: 'paper', name: c.name, color: c.color, group: 'Charms and relics', rarity: 'rare', flavor: 'Hold it in your offhand', does: lines,
    comps: { 'minecraft:max_stack_size': 1, 'minecraft:attribute_modifiers': c.a.map(([k, v, op], i) => mod(c.id, k, v, 'offhand', op || 'add_value', `_${i}`)) },
    recipe: c.recipe, art: { kind: 'icon', shape: c.icon, pal: c.pal, anim: c.anim },
  });
}
for (const r of D.RELICS) {
  add(r.id, {
    base: 'totem_of_undying', name: r.name, color: r.color, group: 'Charms and relics', flavor: 'Hold it to cheat death once', does: [r.does],
    comps: { 'minecraft:death_protection': { death_effects: [{ type: 'minecraft:clear_all_effects' }, { type: 'minecraft:apply_effects', effects: r.effects.map(([e, amp, sec]) => ({ id: `minecraft:${e}`, amplifier: amp, duration: sec * 20 })) }] } },
    recipe: r.recipe, art: { kind: 'icon', shape: r.icon, pal: r.pal, anim: r.anim },
  });
}

// ------------------------------------------------------------------ foods, elixirs, medicine
const effList = (list) => list.map(([e, amp, sec]) => ({ id: `minecraft:${e}`, amplifier: amp, duration: Math.max(1, sec) * 20 }));
const effText = (list) => list.map(([e, amp, sec]) => `${e.replace(/_/g, ' ').replace(/^./, (s) => s.toUpperCase())}${amp ? ' ' + roman(amp + 1) : ''}${sec > 1 ? ` (${sec}s)` : ''}`).join(', ');
for (const f of D.FOODS) {
  const drink = !!f.drink;
  const remainder = f.shape === 'bowl' ? 'bowl' : (f.shape === 'glass' || f.shape === 'bottle') ? 'glass_bottle' : null;
  add(f.id, {
    base: 'paper', name: f.name, color: f.color, group: 'Food and drink', rarity: f.rarity || 'uncommon', flavor: f.flavor, does: [effText(f.eff)],
    comps: {
      'minecraft:max_stack_size': 16,
      'minecraft:food': { nutrition: f.nut, saturation: f.sat, can_always_eat: drink },
      'minecraft:consumable': { consume_seconds: drink ? 1.6 : 1.6, animation: drink ? 'drink' : 'eat', sound: drink ? 'minecraft:entity.generic.drink' : 'minecraft:entity.generic.eat', has_consume_particles: !drink, on_consume_effects: [{ type: 'minecraft:apply_effects', effects: effList(f.eff) }] },
      ...(remainder ? { 'minecraft:use_remainder': { id: `minecraft:${remainder}`, count: 1 } } : {}),
    },
    recipe: { shapeless: f.ing }, count: f.count, art: { kind: 'food', shape: f.shape, pal: f.pal },
  });
}
const BOTTLE_SHAPES = ['bottle', 'bottle', 'glass'];
D.ELIXIRS.forEach(([id, name, color, liquid, eff, ing], i) => {
  add(id, {
    base: 'paper', name, color, group: 'Elixirs and medicine', rarity: i >= 16 ? 'epic' : 'rare', flavor: 'An elixir. Drink it', does: [effText(eff)],
    comps: {
      'minecraft:max_stack_size': 8,
      'minecraft:consumable': { consume_seconds: 1.6, animation: 'drink', sound: 'minecraft:entity.generic.drink', has_consume_particles: false, on_consume_effects: [{ type: 'minecraft:apply_effects', effects: effList(eff) }] },
      'minecraft:use_remainder': { id: 'minecraft:glass_bottle', count: 1 },
      'minecraft:use_cooldown': { seconds: 10, cooldown_group: `${NS}:v5_elixirs` },
    },
    recipe: { shapeless: ing }, art: { kind: 'food', shape: BOTTLE_SHAPES[i % 3], pal: { M: liquid, L: '#ffffff', D: '#000000', A: '#ffffff', G: '#78350f' }, anim: 'pulse', seed: id },
  });
});
for (const [id, name, color, shape, c, eff, ing, count, cd, clears] of D.MEDS) {
  add(id, {
    base: 'paper', name, color, group: 'Elixirs and medicine', rarity: 'uncommon', flavor: 'Medicine', does: [[effText(eff), clears ? 'Cures poison, wither and other bad effects' : ''].filter(Boolean).join('. ')],
    comps: {
      'minecraft:max_stack_size': 16,
      'minecraft:consumable': { consume_seconds: 1.2, animation: 'block', sound: 'minecraft:item.armor.equip_leather', has_consume_particles: false, on_consume_effects: [...(eff.length ? [{ type: 'minecraft:apply_effects', effects: effList(eff) }] : []), ...(clears ? [{ type: 'minecraft:remove_effects', effects: clears }] : [])] },
      ...(cd ? { 'minecraft:use_cooldown': { seconds: cd, cooldown_group: `${NS}:v5_${id}` } } : {}),
    },
    recipe: { shapeless: ing }, count, art: { kind: 'food', shape, pal: { M: c, L: '#ffffff', D: '#1f2937', A: '#ef4444', E: '#ef4444', G: '#9ca3af' } },
  });
}
for (const [id, c] of Object.entries(D.CORES)) {
  add(id, { base: c.base, name: c.name, color: c.color, group: 'Ammo and parts', rarity: 'rare', flavor: c.lore, comps: { 'minecraft:max_stack_size': 64 }, recipe: c.recipe, count: c.count, art: { kind: 'icon', shape: c.icon, pal: c.pal, anim: c.anim } });
}

const IDS = Object.keys(ITEMS);

// ------------------------------------------------------------------ validation: ingredient ids and recipe conflicts
const ingredientsOf = (r) => (r.shapeless ? r.shapeless : Object.values(r.key));
for (const id of IDS) {
  for (const ing of ingredientsOf(ITEMS[id].recipe)) if (!ing.startsWith('#') && !itemExists(ing)) throw new Error(`${id}: unknown ingredient ${ing}`);
  if (!itemExists(ITEMS[id].base)) throw new Error(`${id}: unknown base ${ITEMS[id].base}`);
}
// canonical forms: shaped grids are trimmed; shapeless are sorted
function canon(r) {
  if (r.type === 'minecraft:crafting_shapeless' || r.shapeless) return 'L:' + (r.shapeless || r.ingredients).map((x) => (typeof x === 'string' ? x : JSON.stringify(x))).sort().join(',');
  if (!r.pattern) return null;
  const rows = r.pattern.map((row) => row.split('').map((ch) => (ch === ' ' ? '_' : (typeof r.key[ch] === 'string' ? r.key[ch] : JSON.stringify(r.key[ch])))));
  return 'S:' + rows.map((row) => row.join('|')).join('/');
}
function trimPattern(p) {
  let rows = p.slice();
  while (rows.length && !rows[0].trim()) rows.shift();
  while (rows.length && !rows[rows.length - 1].trim()) rows.pop();
  const w = Math.max(...rows.map((r) => r.length));
  rows = rows.map((r) => r.padEnd(w));
  let l = 0; while (rows.every((r) => r[l] === ' ')) l++;
  let rr = w - 1; while (rows.every((r) => r[rr] === ' ')) rr--;
  return rows.map((r) => r.slice(l, rr + 1));
}
const mirror = (p) => p.map((row) => row.split('').reverse().join(''));
const SEEN = new Map();
const VANILLA = path.join(process.env.V5_VANILLA || path.resolve(__dirname, '..', '..', 'cache', 'vanilla-recipes'));
function register(name, r) {
  const variants = r.pattern ? [canon({ ...r, pattern: trimPattern(r.pattern) }), canon({ ...r, pattern: mirror(trimPattern(r.pattern)) })] : [canon(r)];
  for (const v of variants) {
    if (!v) continue;
    if (SEEN.has(v) && SEEN.get(v) !== name) throw new Error(`recipe conflict: ${name} and ${SEEN.get(v)}`);
  }
  if (variants[0]) SEEN.set(variants[0], name);
}
// existing data pack recipes and vanilla recipes (vanilla dir is optional)
function scanRecipes(dir, label) {
  if (!fs.existsSync(dir)) return 0;
  let n = 0;
  (function walk(d) {
    for (const e of fs.readdirSync(d, { withFileTypes: true })) {
      const p = path.join(d, e.name);
      if (e.isDirectory()) { walk(p); continue; }
      const r = JSON.parse(fs.readFileSync(p, 'utf8'));
      if (r.type !== 'minecraft:crafting_shaped' && r.type !== 'minecraft:crafting_shapeless') continue;
      const norm = (x) => (Array.isArray(x) ? x.slice().sort().join('+') : x);
      const v = r.type === 'minecraft:crafting_shaped' ? canon({ pattern: trimPattern(r.pattern), key: Object.fromEntries(Object.entries(r.key).map(([k, x]) => [k, norm(x)])) }) : canon({ shapeless: r.ingredients.map(norm) });
      SEEN.set(v, `${label}:${path.relative(dir, p)}`);
      n++;
    }
  })(dir);
  return n;
}
const vanillaCount = scanRecipes(VANILLA, 'vanilla');
scanRecipes(path.join(DD, 'recipe'), 'voidsmp');
for (const id of IDS) register(id, ITEMS[id].recipe);

// ------------------------------------------------------------------ data pack: enchantments, tags, give, recipes
for (const [key, e] of Object.entries(ENCH)) json(path.join(DD, 'enchantment', 'v5', key + '.json'), e);
json(path.join(DD, 'tags/enchantment/v5_abilities.json'), { values: Object.keys(ENCH).map((k) => `${NS}:v5/${k}`) });
json(path.join(DD, 'tags/item/v5_unenchantable.json'), { values: [] });
json(path.join(DD, 'tags/entity_type/v5_friendly.json'), {
  values: [...['villager', 'wandering_trader', 'iron_golem', 'snow_golem', 'cat', 'wolf', 'parrot', 'horse', 'donkey', 'mule', 'llama', 'trader_llama', 'camel', 'allay', 'axolotl', 'ocelot', 'armadillo', 'sniffer'].map((t) => `minecraft:${t}`),
    ...['happy_ghast', 'copper_golem', 'camel_husk'].map((t) => ({ id: `minecraft:${t}`, required: false }))],
});
for (const id of IDS) {
  const it = ITEMS[id];
  fn(`give/${id}`, [`give @s ${itemString(it.base, it.comps)} 1`]);
}
const GROUPS = [...new Set(IDS.map((id) => ITEMS[id].group))];
const slug = (g) => g.toLowerCase().replace(/[^a-z0-9]+/g, '_').replace(/^_|_$/g, '');
for (const g of GROUPS) fn(`give/v5/${slug(g)}`, IDS.filter((id) => ITEMS[id].group === g).map((id) => `function ${NS}:give/${id}`));
fn('give/v5/all', GROUPS.map((g) => `function ${NS}:give/v5/${slug(g)}`));

const resultOf = (it) => ({ id: `minecraft:${it.base}`, count: it.count, components: it.comps });
for (const id of IDS) {
  const it = ITEMS[id];
  const r = it.recipe;
  const category = /Food|Elixir/.test(it.group) ? 'misc' : 'equipment';
  json(path.join(DD, 'recipe', 'v5', id + '.json'), r.shapeless
    ? { type: 'minecraft:crafting_shapeless', category, group: `${NS}_v5_${slug(it.group)}`, result: resultOf(it), ingredients: r.shapeless }
    : { type: 'minecraft:crafting_shaped', category, group: `${NS}_v5_${slug(it.group)}`, result: resultOf(it), pattern: r.pattern, key: r.key });
}
json(path.join(DD, 'advancement', 'v5', 'unlock_recipes.json'), {
  criteria: { online: { trigger: 'minecraft:tick' } },
  rewards: { recipes: IDS.map((id) => `${NS}:v5/${id}`) },
});

// ------------------------------------------------------------------ functions: load, tick, second, dispatch
fn('v5/load', [
  'scoreboard objectives add v5_use minecraft.used:minecraft.carrot_on_a_stick',
  'scoreboard objectives add v5_usew minecraft.used:minecraft.warped_fungus_on_a_stick',
  ...['v5', 'v5_hits', 'v5_fl', 'v5_life', 'v5_sec'].map((o) => `scoreboard objectives add ${o} dummy`),
  `schedule function ${NS}:v5/second 20t replace`,
]);
fn('v5/tick', [
  'tag @a[tag=v5_src] remove v5_src',
  `execute as @a[scores={v5_use=1..}] at @s run function ${NS}:v5/use`,
  'scoreboard players reset @a[scores={v5_use=1..}] v5_use',
  `execute as @a[scores={v5_usew=1..}] at @s run function ${NS}:v5/usew`,
  'scoreboard players reset @a[scores={v5_usew=1..}] v5_usew',
  ...flagForms('weapon.mainhand', 'v5zoom').map((c) => `execute as @a[predicate=${NS}:sneaking] if ${c} run effect give @s minecraft:slowness 1 5 true`),
]);
fn('v5/use', [`execute ${unlessFlagged('weapon.mainhand', 'v5c')} run return 0`, ...USE_C]);
fn('v5/usew', [`execute ${unlessFlagged('weapon.mainhand', 'v5w')} run return 0`, ...USE_W]);
for (const [id, lines] of Object.entries(ACTIONS)) fn(`v5/act/${id}`, lines);
const FULL = (set) => D.PIECES.map(([, slot]) => `if items entity @s armor.${slot} *[minecraft:custom_data~{${NS}_set:"v5_${set}"}]`).join(' ');
for (const [set, lines] of Object.entries(SET_FUNCS)) fn(`v5/set/${set}`, lines);
fn('v5/second', [
  `schedule function ${NS}:v5/second 20t replace`,
  'scoreboard players add #s30 v5_sec 1',
  'execute if score #s30 v5_sec matches 30.. run scoreboard players set #s30 v5_sec 0',
  ...Object.keys(SET_FUNCS).map((set) => `execute as @a ${FULL(set)} at @s run function ${NS}:v5/set/${set}`),
  ...CHARM_FX,
  ...flagForms('weapon.mainhand', 'v5heavy').map((c) => `execute as @a if ${c} run effect give @s minecraft:slowness 2 1 true`),
  ...flagForms('weapon.mainhand', 'v5nv').map((c) => `execute as @a if ${c} run effect give @s minecraft:night_vision 15 0 true`),
  // allied wolves from the Wolf-Call Horn expire
  'scoreboard players remove @e[type=minecraft:wolf,tag=v5_ally] v5_life 1',
  `execute as @e[type=minecraft:wolf,tag=v5_ally,scores={v5_life=..0}] at @s run function ${NS}:v5/spell/wolf_end`,
]);

// ------------------------------------------------------------------ the shot engine
const PATTERNS = {
  p1: [[0, 0]],
  p2: [[1, 0.5], [-1, -0.5]],
  p3: [[0, 0], [0.9, 0.5], [-0.9, -0.5]],
  p5: [[0, 0], [3.5, 0], [-3.5, 0], [0, 3], [0, -3]],
  p6: [[0, 0], [3, 1.5], [-3, 1.5], [3, -1.5], [-3, -1.5], [0, -3]],
  p9: [[0, 0], [4, 0], [-4, 0], [0, 3.5], [0, -3.5], [3, 3], [-3, 3], [3, -3], [-3, -3]],
  cone: [[0, 0], [7, 0], [-7, 0], [0, 6], [0, -6]],
};
for (const [p, rays] of Object.entries(PATTERNS)) {
  fn(`v5/shot/pat/${p}`, rays.map(([y, x]) => [
    'scoreboard players set #r v5 0',
    `execute anchored eyes positioned ^ ^ ^ rotated ~${y} ~${x} positioned ^ ^ ^0.6 run function ${NS}:v5/shot/ray`,
  ]));
}
fn('v5/shot/go', [
  `$data modify storage ${NS}:v5 shot set value {dmg:$(dmg),trail:"$(trail)",fx:"$(fx)",imp:"$(imp)",aoe:$(aoe),r:$(r)}`,
  '$scoreboard players set #steps v5 $(steps)',
  '$scoreboard players set #pierce v5 $(pierce)',
  'tag @s add v5_src',
  '$playsound $(sound) player @a ~ ~ ~ 1 $(pitch)',
  `$function ${NS}:v5/shot/pat/$(pat)`,
  `execute as @e[tag=v5_hit] at @s run function ${NS}:v5/shot/apply with storage ${NS}:v5 shot`,
  'tag @e[tag=v5_pierced] remove v5_pierced',
  'tag @e[tag=v5_zapped] remove v5_zapped',
  'tag @s remove v5_src',
]);
fn('v5/shot/ray', [
  'scoreboard players add #r v5 1',
  `function ${NS}:v5/shot/trail with storage ${NS}:v5 shot`,
  `execute unless block ~ ~ ~ #${NS}:passable run return run function ${NS}:v5/shot/impact with storage ${NS}:v5 shot`,
  `execute positioned ~-0.4 ~-0.4 ~-0.4 if entity @e[dx=0,dy=0,dz=0,tag=!v5_src,tag=!v5_pierced,type=!#${NS}:non_living] positioned ~0.4 ~0.4 ~0.4 run return run function ${NS}:v5/shot/hit`,
  `execute if score #r v5 >= #steps v5 run return run function ${NS}:v5/shot/impact with storage ${NS}:v5 shot`,
  `execute positioned ^ ^ ^0.5 run function ${NS}:v5/shot/ray`,
]);
fn('v5/shot/trail', ['$particle $(trail) ~ ~ ~ 0 0 0 0 1 force @a[distance=..96]']);
fn('v5/shot/hit', [
  `execute positioned ~-0.4 ~-0.4 ~-0.4 as @e[dx=0,dy=0,dz=0,tag=!v5_src,tag=!v5_pierced,type=!#${NS}:non_living,limit=1,sort=nearest] run function ${NS}:v5/shot/mark`,
  'playsound minecraft:entity.arrow.hit_player player @a[tag=v5_src] ~ ~ ~ 0.5 1.4',
  `execute if score #pierce v5 matches 1.. if score #r v5 < #steps v5 positioned ^ ^ ^0.5 run return run function ${NS}:v5/shot/ray`,
  `function ${NS}:v5/shot/impact with storage ${NS}:v5 shot`,
]);
fn('v5/shot/mark', ['scoreboard players add @s v5_hits 1', 'tag @s add v5_hit', 'execute if score #pierce v5 matches 1.. run tag @s add v5_pierced']);
fn('v5/shot/impact', [`$function ${NS}:v5/fx/imp/$(imp) with storage ${NS}:v5 shot`]);
fn('v5/shot/apply', [
  '$scoreboard players set #d v5 $(dmg)',
  'scoreboard players operation #d v5 *= @s v5_hits',
  `execute if score #d v5 matches 1.. store result storage ${NS}:v5 dd.v int 1 run scoreboard players get #d v5`,
  `execute if score #d v5 matches 1.. run function ${NS}:v5/shot/deal with storage ${NS}:v5 dd`,
  `$function ${NS}:v5/fx/hit/$(fx)`,
  'scoreboard players reset @s v5_hits',
  'tag @s remove v5_hit',
]);
fn('v5/shot/deal', [`$damage @s $(v) minecraft:player_attack by ${SRC}`]);

// ---- on-hit effects (run as the entity that was hit)
const HIT = {
  none: [],
  fire: ['data modify entity @s[type=!minecraft:player] Fire set value 100s', 'particle minecraft:flame ~ ~1 ~ 0.3 0.5 0.3 0.02 10'],
  frost: ['effect give @s minecraft:slowness 3 2', 'effect give @s minecraft:mining_fatigue 3 0', 'data modify entity @s[type=!minecraft:player] TicksFrozen set value 200', 'particle minecraft:snowflake ~ ~1 ~ 0.4 0.6 0.4 0.02 20'],
  poison: ['effect give @s minecraft:poison 4 1', 'particle minecraft:item_slime ~ ~1 ~ 0.3 0.5 0.3 0 10'],
  wither: ['effect give @s minecraft:wither 4 1', 'particle minecraft:soul ~ ~1 ~ 0.3 0.5 0.3 0.02 8'],
  zap: [`function ${NS}:v5/fx/zap`],
  blind: ['effect give @s minecraft:blindness 3 0', 'effect give @s minecraft:weakness 3 0', 'particle minecraft:squid_ink ~ ~1.5 ~ 0.2 0.2 0.2 0.02 10'],
  mark: ['effect give @s minecraft:glowing 8 0'],
  slow: ['effect give @s minecraft:slowness 3 1', 'particle minecraft:bubble_pop ~ ~1 ~ 0.4 0.5 0.4 0.02 15'],
  launch: ['effect give @s minecraft:levitation 1 3', 'particle minecraft:cloud ~ ~0.5 ~ 0.4 0.2 0.4 0.05 15'],
  stun: ['effect give @s minecraft:slowness 2 4', 'effect give @s minecraft:weakness 2 1', 'particle minecraft:electric_spark ~ ~1 ~ 0.4 0.6 0.4 0.2 20'],
  drain: [`effect give ${SRC} minecraft:regeneration 2 1`, 'particle minecraft:damage_indicator ~ ~1 ~ 0.3 0.4 0.3 0.1 5'],
  pull: [`execute at @s facing entity ${SRC} feet run tp @s ^ ^ ^2`, 'particle minecraft:reverse_portal ~ ~1 ~ 0.3 0.5 0.3 0.05 20'],
  heal: ['effect give @s minecraft:instant_health 1 0', 'effect give @s minecraft:regeneration 4 1', 'particle minecraft:heart ~ ~1.8 ~ 0.3 0.3 0.3 0 5'],
  stone: ['effect give @s minecraft:slowness 5 5', 'effect give @s minecraft:weakness 5 1', 'effect give @s minecraft:mining_fatigue 5 2', 'particle minecraft:white_ash ~ ~1 ~ 0.4 0.8 0.4 0 60', 'playsound minecraft:block.stone.break player @a ~ ~ ~ 1 0.6'],
};
for (const [k, lines] of Object.entries(HIT)) fn(`v5/fx/hit/${k}`, lines.length ? lines : ['return 0']);
const AOE = (r, extra = '') => `@e[distance=..${r},${TARGETS}${extra}]`;
const DMG = (amount, type = 'player_attack') => `damage @s ${amount} minecraft:${type} by ${SRC}`;
const IMP = {
  none: ['particle minecraft:smoke ~ ~ ~ 0.05 0.05 0.05 0.01 3'],
  flame: ['particle minecraft:flame ~ ~ ~ 0.6 0.6 0.6 0.04 25', `execute as ${AOE(2.5, ',type=!minecraft:player')} run data modify entity @s Fire set value 80s`],
  frost: ['particle minecraft:snowflake ~ ~ ~ 2 1 2 0.05 60', 'playsound minecraft:block.glass.break player @a ~ ~ ~ 1 1.2', `execute as ${AOE(4.5)} run effect give @s minecraft:slowness 4 2`, `execute as ${AOE(4.5, ',type=!minecraft:player')} run data modify entity @s TicksFrozen set value 200`],
  poison: ['particle minecraft:item_slime ~ ~ ~ 2 1 2 0 50', 'particle minecraft:entity_effect{color:[0.3,0.8,0.1,1.0]} ~ ~ ~ 2 1 2 1 60', `execute as ${AOE(4)} run effect give @s minecraft:poison 5 1`],
  zap: ['particle minecraft:end_rod ~ ~3 ~ 0.05 3 0.05 0 40 force', 'particle minecraft:electric_spark ~ ~ ~ 1.5 1 1.5 0.3 60 force', 'playsound minecraft:entity.lightning_bolt.impact player @a ~ ~ ~ 1.2 1.2', `execute as @e[distance=..3,${TARGETS},tag=!v5_zapped,limit=4,sort=nearest] at @s run function ${NS}:v5/fx/zap_arc`],
  smoke: ['particle minecraft:campfire_cosy_smoke ~ ~0.5 ~ 2.5 1.5 2.5 0.01 120', `execute as @e[distance=..5,type=!#${NS}:non_living] run effect give @s minecraft:blindness 4 0`],
  flash: ['particle minecraft:end_rod ~ ~ ~ 0.5 0.5 0.5 0.4 80 force', 'playsound minecraft:entity.firework_rocket.twinkle player @a ~ ~ ~ 2 1.6', `execute as @e[distance=..6,type=!#${NS}:non_living] run effect give @s minecraft:blindness 3 0`, `execute as @e[distance=..6,type=!#${NS}:non_living] run effect give @s minecraft:nausea 5 0`],
  heal: ['particle minecraft:heart ~ ~ ~ 2 1 2 0 25', 'playsound minecraft:block.amethyst_block.chime player @a ~ ~ ~ 1 1.4', 'execute as @a[distance=..4.5] run effect give @s minecraft:instant_health 1 1', 'execute as @a[distance=..4.5] run effect give @s minecraft:regeneration 6 1'],
  gravity: ['summon minecraft:marker ~ ~ ~ {Tags:["v5_well"]}', 'particle minecraft:reverse_portal ~ ~ ~ 2 2 2 0.2 120', 'playsound minecraft:block.respawn_anchor.deplete player @a ~ ~ ~ 1 0.6', `execute as ${AOE(7)} at @s facing entity @n[type=minecraft:marker,tag=v5_well] feet run tp @s ^ ^ ^2`, `execute as ${AOE(7)} run effect give @s minecraft:slowness 2 2`, 'kill @e[type=minecraft:marker,tag=v5_well]'],
  blink: [`execute positioned ^ ^ ^-1 align xyz positioned ~0.5 ~ ~0.5 run function ${NS}:v5/fx/blink_try`],
  boom: ['particle minecraft:explosion_emitter ~ ~ ~ 0 0 0 0 1 force', 'particle minecraft:flame ~ ~ ~ 1.2 1.2 1.2 0.08 30 force', 'playsound minecraft:entity.generic.explode player @a ~ ~ ~ 2 0.9', `$execute as @e[distance=..$(r),${TARGETS}] run ${DMG('$(aoe)', 'player_explosion')}`],
  meteor: ['particle minecraft:explosion_emitter ~ ~ ~ 1 1 1 0 3 force', 'particle minecraft:lava ~ ~ ~ 2 1 2 0 40 force', 'particle minecraft:soul_fire_flame ~ ~ ~ 2 2 2 0.1 80 force', 'playsound minecraft:entity.generic.explode player @a ~ ~ ~ 3 0.6', `$execute as @e[distance=..$(r),${TARGETS}] run ${DMG('$(aoe)', 'player_explosion')}`],
  quake: ['particle minecraft:explosion ~ ~ ~ 1.5 0.2 1.5 0 6 force', 'playsound minecraft:entity.generic.explode player @a ~ ~ ~ 1 1.3', `execute as ${AOE(3.5)} run ${DMG(4)}`, `execute as ${AOE(3.5)} run effect give @s minecraft:slowness 2 2`],
  splash: ['particle minecraft:splash ~ ~ ~ 2 0.5 2 0 80', 'particle minecraft:bubble_pop ~ ~ ~ 2 1 2 0.05 40', `execute as ${AOE(4)} run effect give @s minecraft:slowness 3 1`],
  gust: ['particle minecraft:gust ~ ~ ~ 1 0.5 1 0 4', 'playsound minecraft:entity.breeze.wind_burst player @a ~ ~ ~ 1 1', `execute as ${AOE(4.5)} run effect give @s minecraft:levitation 1 4`],
  void: ['particle minecraft:portal ~ ~ ~ 1.5 1.5 1.5 0.5 80', `execute as ${AOE(3.5)} run effect give @s minecraft:wither 3 0`],
  shards: ['particle minecraft:wax_off ~ ~ ~ 1.5 1.5 1.5 0.5 40', 'playsound minecraft:block.amethyst_block.break player @a ~ ~ ~ 1 1.2', `execute as ${AOE(2.5)} run ${DMG(3)}`],
  souls: ['particle minecraft:soul ~ ~ ~ 1.5 1 1.5 0.05 30', 'particle minecraft:sculk_soul ~ ~ ~ 1.5 1 1.5 0.05 20', `execute as ${AOE(3)} run effect give @s minecraft:wither 3 0`],
  net: ['particle minecraft:cloud ~ ~ ~ 2.5 0.4 2.5 0 60', 'playsound minecraft:entity.breeze.shoot player @a ~ ~ ~ 1 0.8', `execute as ${AOE(4.5)} run effect give @s minecraft:slowness 5 5`, `execute as ${AOE(4.5)} run effect give @s minecraft:glowing 5 0`],
  reveal: ['particle minecraft:firework ~ ~2 ~ 0.5 2 0.5 0.1 60 force', 'playsound minecraft:entity.firework_rocket.twinkle_far player @a ~ ~ ~ 3 1', 'execute as @e[distance=..16,type=!#voidsmp:non_living,tag=!v5_src] run effect give @s minecraft:glowing 12 0'],
};
for (const [k, lines] of Object.entries(IMP)) fn(`v5/fx/imp/${k}`, lines);
fn('v5/fx/blink_try', [
  `execute positioned ~ ~-1 ~ if block ~ ~ ~ #${NS}:passable if block ~ ~1 ~ #${NS}:passable run return run function ${NS}:v5/fx/blink_go`,
  `execute if block ~ ~ ~ #${NS}:passable if block ~ ~1 ~ #${NS}:passable run return run function ${NS}:v5/fx/blink_go`,
  `execute positioned ~ ~-2 ~ if block ~ ~ ~ #${NS}:passable if block ~ ~1 ~ #${NS}:passable run return run function ${NS}:v5/fx/blink_go`,
  `title ${SRC} actionbar {"text":"No room to teleport there","color":"gray"}`,
]);
fn('v5/fx/blink_go', [
  `execute at ${SRC} run particle minecraft:reverse_portal ~ ~1 ~ 0.3 0.8 0.3 0.05 40`,
  `tp ${SRC} ~ ~ ~`,
  'particle minecraft:portal ~ ~1 ~ 0.3 0.8 0.3 0.5 40',
  `effect give ${SRC} minecraft:slow_falling 1 0 true`,
]);
// chain lightning: the struck entity arcs to up to three more targets
fn('v5/fx/zap', [
  'tag @s add v5_zapped',
  'particle minecraft:end_rod ~ ~2.5 ~ 0.05 1.6 0.05 0 25 force',
  'particle minecraft:electric_spark ~ ~1 ~ 0.4 0.8 0.4 0.3 40 force',
  'playsound minecraft:entity.lightning_bolt.impact player @a ~ ~ ~ 1 1.4',
  `execute as @e[distance=0.1..6,${TARGETS},tag=!v5_zapped,limit=3,sort=nearest] at @s run function ${NS}:v5/fx/zap_arc`,
]);
fn('v5/fx/zap_arc', [
  'tag @s add v5_zapped',
  `execute if entity ${SRC} run ${DMG(4, 'lightning_bolt')}`,
  'particle minecraft:electric_spark ~ ~1 ~ 0.3 0.8 0.3 0.4 30 force',
  'particle minecraft:end_rod ~ ~1.5 ~ 0.05 1 0.05 0 12 force',
]);
// melee ability wrappers (run by enchantments as the victim). The lock stops any recursion.
const MELEE_FX = {
  zap: [`function ${NS}:v5/fx/zap`],
  quake: [`function ${NS}:v5/fx/imp/quake`],
  frost: ['particle minecraft:snowflake ~ ~1 ~ 0.4 0.6 0.4 0.02 15', 'data modify entity @s[type=!minecraft:player] TicksFrozen set value 160'],
  flameburst: ['particle minecraft:flame ~ ~1 ~ 1.5 0.8 1.5 0.05 40', `execute as @e[distance=0.1..4,${TARGETS},type=!minecraft:player] run data modify entity @s Fire set value 80s`],
  wave: ['particle minecraft:splash ~ ~ ~ 2 0.5 2 0 80', 'particle minecraft:bubble_pop ~ ~1 ~ 2 0.5 2 0.05 40', 'playsound minecraft:entity.player.splash.high_speed player @a ~ ~ ~ 1 0.8', `execute as @e[distance=0.1..4,${TARGETS}] run ${DMG(3)}`, `execute as @e[distance=..4,${TARGETS}] run effect give @s minecraft:levitation 1 1`],
  pull: [`execute at @s facing entity ${SRC} feet run tp @s ^ ^ ^1.5`, 'particle minecraft:bubble ~ ~1 ~ 0.3 0.5 0.3 0.05 15'],
  souls: ['particle minecraft:soul ~ ~1 ~ 0.6 0.8 0.6 0.05 20', 'particle minecraft:sculk_soul ~ ~1 ~ 0.6 0.8 0.6 0.05 10', `execute as @e[distance=0.1..3,${TARGETS}] run effect give @s minecraft:wither 3 0`],
};
for (const [k, lines] of Object.entries(MELEE_FX)) {
  fn(`v5/fx/m/${k}`, [
    'execute if score #lock v5 matches 1 run return 0',
    'scoreboard players set #lock v5 1',
    'execute on attacker run tag @s add v5_src',
    `function ${NS}:v5/fx/m/${k}_run`,
    'tag @a[tag=v5_src] remove v5_src',
    'tag @e[tag=v5_zapped] remove v5_zapped',
    'scoreboard players set #lock v5 0',
  ]);
  fn(`v5/fx/m/${k}_run`, lines);
}
// self-centred spells (run as and at the caster)
const SPELL = {
  sandstorm: ['tag @s add v5_src', 'particle minecraft:white_ash ~ ~1 ~ 3 1.5 3 0.05 300', 'particle minecraft:cloud ~ ~1 ~ 3 1 3 0.05 60', 'playsound minecraft:entity.breeze.wind_burst player @a ~ ~ ~ 1 0.6', `execute as @e[distance=..6,${TARGETS}] run ${DMG(4)}`, `execute as @e[distance=..6,${TARGETS}] run effect give @s minecraft:blindness 4 0`, 'tag @s remove v5_src'],
  galeburst: ['tag @s add v5_src', 'particle minecraft:gust ~ ~1 ~ 2.5 0.5 2.5 0 8', 'playsound minecraft:entity.breeze.wind_burst player @a ~ ~ ~ 1.2 1', `execute as @e[distance=..6,${TARGETS}] run ${DMG(2)}`, `execute as @e[distance=..6,${TARGETS}] run effect give @s minecraft:levitation 1 5`, 'effect give @s minecraft:slow_falling 4 0 true', 'tag @s remove v5_src'],
  healaura: ['tag @s add v5_src', 'particle minecraft:end_rod ~ ~1 ~ 3 1 3 0.05 80', 'particle minecraft:heart ~ ~1 ~ 3 1 3 0 20', 'playsound minecraft:block.beacon.power_select player @a ~ ~ ~ 1 1.5', 'execute as @a[distance=..8] run effect give @s minecraft:instant_health 1 1', 'execute as @a[distance=..8] run effect give @s minecraft:regeneration 6 1', `execute as @e[distance=..8,type=#minecraft:undead] run ${DMG(8, 'magic')}`, 'tag @s remove v5_src'],
  skyleap: ['particle minecraft:cloud ~ ~ ~ 0.6 0.2 0.6 0.1 30', 'playsound minecraft:entity.breeze.jump player @a ~ ~ ~ 1 1', 'effect give @s minecraft:levitation 1 12 true', 'effect give @s minecraft:slow_falling 10 0 true'],
  wolves: [...[0, 1, 2].map(() => 'summon minecraft:wolf ~ ~ ~ {Tags:["v5_ally","v5_new"],DeathLootTable:"minecraft:empty",CustomName:{"text":"Spirit Wolf","color":"gray"}}'), 'execute as @e[type=minecraft:wolf,tag=v5_new] run data modify entity @s Owner set from entity @p UUID', 'scoreboard players set @e[type=minecraft:wolf,tag=v5_new] v5_life 60', 'tag @e[type=minecraft:wolf,tag=v5_new] remove v5_new', 'particle minecraft:poof ~ ~1 ~ 1 0.5 1 0.02 30', 'playsound minecraft:entity.wolf.howl player @a ~ ~ ~ 1.5 1'],
  wolf_end: ['particle minecraft:poof ~ ~0.5 ~ 0.4 0.4 0.4 0.02 20', 'tp @s ~ -400 ~', 'kill @s'],
  wardrum: ['particle minecraft:note ~ ~2 ~ 2 0.5 2 1 20', 'playsound minecraft:block.note_block.basedrum player @a ~ ~ ~ 2 0.6', 'execute as @a[distance=..10] run effect give @s minecraft:strength 20 0', 'execute as @a[distance=..10] run effect give @s minecraft:speed 20 0'],
  aegis: ['particle minecraft:enchanted_hit ~ ~1 ~ 0.6 0.8 0.6 0.1 40', 'playsound minecraft:item.shield.block player @a ~ ~ ~ 1 0.8', 'effect give @s minecraft:absorption 8 1', 'effect give @s minecraft:resistance 8 0'],
  tracker: ['playsound minecraft:block.beacon.activate player @s ~ ~ ~ 1 2', 'execute as @e[distance=..32,type=!#voidsmp:non_living,type=!minecraft:player] run effect give @s minecraft:glowing 10 0'],
  stormlantern: ['tag @s add v5_src', 'particle minecraft:electric_spark ~ ~1 ~ 3 1 3 0.3 100 force', 'playsound minecraft:entity.lightning_bolt.thunder player @a ~ ~ ~ 0.6 1.6', `execute as @e[distance=..6,${TARGETS},limit=8,sort=nearest] at @s run function ${NS}:v5/fx/zap_arc`, 'tag @e[tag=v5_zapped] remove v5_zapped', 'tag @s remove v5_src'],
  rocketjump: ['particle minecraft:flame ~ ~ ~ 0.3 0.1 0.3 0.05 30', 'particle minecraft:large_smoke ~ ~ ~ 0.3 0.1 0.3 0.02 15', 'playsound minecraft:entity.firework_rocket.launch player @a ~ ~ ~ 1 0.7', 'effect give @s minecraft:levitation 1 18 true', 'effect give @s minecraft:slow_falling 8 0 true'],
};
for (const [k, lines] of Object.entries(SPELL)) fn(`v5/spell/${k}`, lines);
const tagFile = (t) => path.join(DP, 'data/minecraft/tags/function', t + '.json');
for (const [t, f] of [['load', 'v5/load'], ['tick', 'v5/tick']]) {
  const cur = JSON.parse(fs.readFileSync(tagFile(t), 'utf8'));
  if (!cur.values.includes(`${NS}:${f}`)) cur.values.push(`${NS}:${f}`);
  json(tagFile(t), cur);
}

// ------------------------------------------------------------------ resource pack: textures, animations, models
const { get, put, canvas } = A;
function frames(base, kind, seed) {
  const n = { shimmer: 10, pulse: 8, spark: 6, flame: 4, twinkle: 8, flash: 2 }[kind];
  if (!n) return null;
  const out = [];
  const W = base.w;
  const rng = (i) => { const s = Math.sin(i * 12.9898 + seed * 78.233) * 43758.5453; return s - Math.floor(s); };
  for (let f = 0; f < n; f++) {
    const img = canvas(W, base.h);
    for (let y = 0; y < base.h; y++) {
      for (let x = 0; x < W; x++) {
        const c = get(base, x, y);
        if (!c[3]) continue;
        let o = c.slice();
        const lum = (c[0] + c[1] + c[2]) / 3;
        const body = c[3] === 255 && lum > 40;
        if (kind === 'shimmer' && body) {
          const band = ((x - y + W * 2) % (W * 2)) - (f / n) * W * 2;
          if (Math.abs(band) < W / 8) o = o.map((v, i) => (i < 3 ? Math.round(v + (255 - v) * 0.5) : v));
        } else if (kind === 'pulse') {
          const t = (Math.sin((f / n) * Math.PI * 2) + 1) / 2;
          if (c[3] < 255) o[3] = Math.round(c[3] * (0.35 + 0.65 * t));
          else if (body) o = o.map((v, i) => (i < 3 ? Math.round(v + (255 - v) * 0.18 * t) : v));
        } else if (kind === 'spark' && body && rng(x * 31 + y * 7 + f * 131) > 0.93) o = [255, 255, 200, 255];
        else if (kind === 'flame' && body) {
          const warm = c[0] > c[2] + 40;
          if (warm) o = o.map((v, i) => (i < 3 ? Math.max(0, Math.min(255, Math.round(v * (0.85 + 0.3 * rng(x * 13 + y * 17 + f * 59))))) : v));
        } else if (kind === 'twinkle' && body) {
          const k = Math.floor(rng(f * 7 + 3) * W * base.h);
          const k2 = Math.floor(rng(f * 11 + 5) * W * base.h);
          if (y * W + x === k || y * W + x === k2) o = [255, 255, 255, 255];
        }
        put(img, x, y, o);
      }
    }
    // flash: second frame gets a bright muzzle glint at the top-right
    if (kind === 'flash' && f === 1) {
      for (let y = 0; y < Math.round(base.h / 5); y++) for (let x = W - Math.round(W / 5); x < W; x++) if (Math.hypot(x - (W - 2), y - 1.5) < W / 9) put(img, x, y, [255, 226, 122, 255]);
    }
    out.push(img);
  }
  return out;
}
const FRAMETIME = { shimmer: 2, pulse: 3, spark: 3, flame: 3, twinkle: 3, flash: 6 };
function strip(list) {
  const w = list[0].w; const h = list[0].h;
  const s = canvas(w, h * list.length);
  list.forEach((f, i) => { for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) put(s, x, y + i * h, get(f, x, y)); });
  return s;
}
function saveTexture(rel, img, anim, seed) {
  const fr = anim ? frames(img, anim, seed) : null;
  write(path.join(RA, 'textures/item', rel + '.png'), A.encodePng(fr ? strip(fr) : img));
  if (fr) json(path.join(RA, 'textures/item', rel + '.png.mcmeta'), { animation: { frametime: FRAMETIME[anim], interpolate: anim === 'pulse' } });
}
const flipX = (img) => { const o = canvas(img.w, img.h); for (let y = 0; y < img.h; y++) for (let x = 0; x < img.w; x++) put(o, img.w - 1 - x, y, get(img, x, y)); return o; };
const tex = (id) => `${NS}:item/v5/${id}`;
const modelRef = (id) => `${NS}:item/v5/${id}`;
const modelFile = (id, obj) => json(path.join(RA, 'models/item/v5', id + '.json'), obj);
const itemDef = (id, model) => json(path.join(RA, 'items/v5', id + '.json'), { model });
const plain = (m) => ({ type: 'minecraft:model', model: m });
const guiSelect = (gui, hand) => ({ type: 'minecraft:select', property: 'minecraft:display_context', cases: [{ when: ['gui', 'ground', 'fixed', 'on_shelf'], model: gui }], fallback: hand });

// 3D models built from cuboids: a bladed ring, a disc and a long staff with rings
const SWATCH = (pal) => {
  // a 16x16 swatch texture: each 4x4 cell is one palette colour, used by the 3D models
  const P = {};
  for (const [k, v] of Object.entries(pal)) if (typeof v === 'string') P[k] = A.hex(v);
  const keys = ['M', 'L', 'D', 'A', 'E', 'G', 'H', 'M', 'L', 'M', 'D', 'E', 'G', 'A', 'L', 'M'];
  const img = canvas(16, 16);
  keys.forEach((k, i) => { const c = P[k] || P.M; for (let y = 0; y < 4; y++) for (let x = 0; x < 4; x++) put(img, (i % 4) * 4 + x, Math.floor(i / 4) * 4 + y, c); });
  return img;
};
const CELL = { M: [0, 0], L: [4, 0], D: [8, 0], A: [12, 0], E: [0, 4], G: [4, 4], H: [8, 4] };
const faces = (cell) => {
  const [u, v] = CELL[cell];
  const f = { uv: [u + 0.5, v + 0.5, u + 3.5, v + 3.5], texture: '#s' };
  return { north: f, south: f, east: f, west: f, up: f, down: f };
};
function ringElements(cx, cy, cz, R, thick, depth, cell, spikes) {
  const els = [];
  for (let i = 0; i < 16; i++) {
    const th = (i * 22.5 * Math.PI) / 180;
    const x = cx + R * Math.cos(th); const y = cy + R * Math.sin(th);
    let tang = (i * 22.5 + 90) % 180; // tangent direction 0..180
    let along = 'x';
    if (tang > 45 && tang < 135) { along = 'y'; tang -= 90; } else if (tang >= 135) tang -= 180;
    const len = (2 * Math.PI * R) / 16 + 0.5;
    const hx = along === 'x' ? len / 2 : thick / 2;
    const hy = along === 'y' ? len / 2 : thick / 2;
    els.push({ from: [x - hx, y - hy, cz - depth / 2], to: [x + hx, y + hy, cz + depth / 2], rotation: { angle: tang, axis: 'z', origin: [x, y, cz] }, faces: faces(cell) });
    if (spikes && i % 2 === 0) {
      const sx = cx + (R + 1.6) * Math.cos(th); const sy = cy + (R + 1.6) * Math.sin(th);
      els.push({ from: [sx - 0.6, sy - 0.6, cz - depth / 4], to: [sx + 0.6, sy + 0.6, cz + depth / 4], rotation: { angle: 45, axis: 'z', origin: [sx, sy, cz] }, faces: faces('L') });
    }
  }
  return els;
}
const RING_DISPLAY = {
  thirdperson_righthand: { rotation: [0, 90, 0], translation: [0, 3, 1], scale: [0.6, 0.6, 0.6] },
  thirdperson_lefthand: { rotation: [0, -90, 0], translation: [0, 3, 1], scale: [0.6, 0.6, 0.6] },
  firstperson_righthand: { rotation: [0, -80, 10], translation: [1, 3, 0], scale: [0.55, 0.55, 0.55] },
  firstperson_lefthand: { rotation: [0, 80, -10], translation: [1, 3, 0], scale: [0.55, 0.55, 0.55] },
  head: { translation: [0, 10, 0] },
};
const STAFF_DISPLAY = {
  thirdperson_righthand: { rotation: [0, 90, 0], translation: [0, 4, 0.5], scale: [0.85, 0.85, 0.85] },
  thirdperson_lefthand: { rotation: [0, -90, 0], translation: [0, 4, 0.5], scale: [0.85, 0.85, 0.85] },
  firstperson_righthand: { rotation: [0, -90, 25], translation: [1.13, 3.2, 1.13], scale: [0.68, 0.68, 0.68] },
  firstperson_lefthand: { rotation: [0, 90, -25], translation: [1.13, 3.2, 1.13], scale: [0.68, 0.68, 0.68] },
};
function model3d(kind) {
  if (kind === 'ring') {
    return { elements: [...ringElements(8, 8, 8, 5.5, 1.4, 1.2, 'M', true), { from: [7.3, 3, 7.4], to: [8.7, 13, 8.6], faces: faces('H') }, { from: [7, 7, 7], to: [9, 9, 9], faces: faces('E') }], display: RING_DISPLAY };
  }
  if (kind === 'disc') {
    // a sun disc on top of a staff
    const els = [{ from: [7.4, -6, 7.4], to: [8.6, 10, 8.6], faces: faces('H') }];
    els.push(...ringElements(8, 15, 8, 5, 1.6, 1.4, 'G', true));
    for (const [w, h] of [[7, 3], [3, 7], [5.5, 5.5]]) els.push({ from: [8 - w / 2, 15 - h / 2, 7.7], to: [8 + w / 2, 15 + h / 2, 8.3], faces: faces('L') });
    els.push({ from: [6.5, 13.5, 7.2], to: [9.5, 16.5, 8.8], faces: faces('E') });
    return { elements: els, display: STAFF_DISPLAY };
  }
  if (kind === 'staffring') {
    // a long red staff with gold bands
    const els = [{ from: [7.3, -16, 7.3], to: [8.7, 30, 8.7], faces: faces('M') }];
    for (const y of [-16, 7, 27]) els.push({ from: [7, y, 7], to: [9, y + 3, 9], faces: faces('A') });
    return { elements: els, display: STAFF_DISPLAY };
  }
  throw new Error('unknown 3d model ' + kind);
}
// the vanilla bow models carry the display transforms; our pulling models reuse them
const BOW_ITEM = JSON.parse(jar('assets/minecraft/items/bow.json')).model;
let seedN = 0;
for (const id of IDS) {
  const art = ITEMS[id].art;
  const seed = ++seedN;
  if (art.kind === 'armor') {
    const piece = art.piece;
    const look = art.look;
    saveTexture(`v5/${id}`, recolorImg(`assets/minecraft/textures/item/${look === 'golden' ? 'golden' : look}_${piece}.png`, art.stops));
    modelFile(id, { parent: 'minecraft:item/generated', textures: { layer0: tex(id) } });
    itemDef(id, plain(modelRef(id)));
    continue;
  }
  if (art.kind === 'bow') {
    const imgs = [0, 1, 2, 3].map((f) => A.render('bow', 'bow', art.pal, { frame: f, seed: id, motif: art.motif }));
    saveTexture(`v5/${id}`, imgs[0], art.anim, seed);
    for (let f = 1; f <= 3; f++) saveTexture(`v5/${id}_pulling_${f - 1}`, imgs[f], art.anim, seed);
    modelFile(id, { parent: 'minecraft:item/bow', textures: { layer0: tex(id) } });
    for (let f = 0; f < 3; f++) modelFile(`${id}_pulling_${f}`, { parent: 'minecraft:item/bow', textures: { layer0: tex(`${id}_pulling_${f}`) } });
    const def = JSON.parse(JSON.stringify(BOW_ITEM).replace(/minecraft:item\/bow_pulling_(\d)/g, `${NS}:item/v5/${id}_pulling_$1`).replace(/"minecraft:item\/bow"/g, `"${NS}:item/v5/${id}"`));
    itemDef(id, def);
    continue;
  }
  let img;
  if (art.kind === 'gun') img = A.gun(art.spec, 0);
  else img = A.render(art.kind, art.shape, art.pal, { motif: art.motif, seed: art.seed || id });
  saveTexture(`v5/${id}`, img, art.anim, seed);
  const parent = art.kind === 'staff' || art.kind === 'wand' ? 'minecraft:item/handheld_rod' : ['melee', 'tool', 'gun'].includes(art.kind) ? 'minecraft:item/handheld' : 'minecraft:item/generated';
  modelFile(id, { parent, textures: { layer0: tex(id) } });
  if (art.model3d) {
    write(path.join(RA, 'textures/item/v5', `${id}_3d.png`), A.encodePng(SWATCH(art.pal)));
    modelFile(`${id}_3d`, { textures: { s: tex(`${id}_3d`), particle: tex(id) }, ...model3d(art.model3d) });
    itemDef(id, guiSelect(plain(modelRef(id)), plain(modelRef(`${id}_3d`))));
  } else if (art.spear) {
    saveTexture(`v5/${id}_in_hand`, flipX(img), art.anim, seed);
    modelFile(`${id}_in_hand`, { parent: 'minecraft:item/spear_in_hand', textures: { layer0: tex(`${id}_in_hand`) } });
    itemDef(id, guiSelect(plain(modelRef(id)), plain(modelRef(`${id}_in_hand`))));
  } else itemDef(id, plain(modelRef(id)));
}
// worn armour layers
const LAYER_BASE = { diamond: 'diamond', netherite: 'netherite', golden: 'gold', iron: 'iron', chainmail: 'chainmail', leather: 'leather' };
const setsDone = new Set();
for (const id of IDS) {
  const art = ITEMS[id].art;
  if (art.kind !== 'armor' || setsDone.has(art.set)) continue;
  setsDone.add(art.set);
  const b = LAYER_BASE[art.look];
  write(path.join(RA, `textures/entity/equipment/humanoid/v5_${art.set}.png`), A.encodePng(recolorImg(`assets/minecraft/textures/entity/equipment/humanoid/${b}.png`, art.stops)));
  write(path.join(RA, `textures/entity/equipment/humanoid_leggings/v5_${art.set}.png`), A.encodePng(recolorImg(`assets/minecraft/textures/entity/equipment/humanoid_leggings/${b}.png`, art.stops)));
  json(path.join(RA, 'equipment', `v5_${art.set}.json`), { layers: { humanoid: [{ texture: `${NS}:v5_${art.set}` }], humanoid_leggings: [{ texture: `${NS}:v5_${art.set}` }] } });
}

// ------------------------------------------------------------------ manifest, site metadata, validation
json(MANIFEST, { ids: IDS });
json(path.join(ROOT, 'v5-meta.json'), META);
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
const byGroup = {};
for (const id of IDS) byGroup[ITEMS[id].group] = (byGroup[ITEMS[id].group] || 0) + 1;
console.log(`v5: ${IDS.length} items, ${Object.keys(ENCH).length} ability enchantments, vanilla recipes checked: ${vanillaCount}, json validated: ${n}`);
console.log(byGroup);
module.exports = { IDS };
