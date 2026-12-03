'use strict';

const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { execFileSync } = require('node:child_process');
const png = require('./png');

const work = path.resolve(__dirname, '..');
const output = process.argv[2];
if (!output) throw new Error('Supply an empty output directory for the pack and Geyser mappings.');
const out = path.resolve(output);
fs.mkdirSync(out, { recursive: true });
if (fs.readdirSync(out).length) throw new Error('Output directory must be empty.');
const temp = fs.mkdtempSync(path.join(os.tmpdir(), 'oasis-bedrock-'));
const pack = path.join(temp, 'bedrock');
const assets = path.join(temp, 'assets');
const custom = path.join(assets, 'voidsmp');
const give = path.resolve(work, '../world/datapacks/voidsmp_arsenal/data/voidsmp/function/give');
fs.mkdirSync(pack);
execFileSync('jar', ['xf', path.join(work, 'VoidSMP-Pack.zip')], { cwd: temp, stdio: 'inherit' });

function write(file, data) {
  const target = path.join(pack, file);
  fs.mkdirSync(path.dirname(target), { recursive: true });
  fs.writeFileSync(target, data);
}
function json(file, data) {
  write(file, JSON.stringify(data, null, 2));
}
json('manifest.json', {
  format_version: 2,
  header: { name: "Gamer's Oasis SMP", description: 'Oasis item icons, monsters and creeper voice.',
    uuid: '3a12cc5c-515c-40ea-9138-c94ff83d6b0a', version: [9, 0, 0], min_engine_version: [1, 21, 0] },
  modules: [{ type: 'resources', uuid: '713bd11a-6528-41ea-9759-d39286aa1be0', version: [9, 0, 0] }]
});
const items = {};
const textures = {};
const skipped = [];
for (const file of fs.readdirSync(path.join(custom, 'items'))) {
  const id = path.basename(file, '.json');
  const command = id.startsWith('head_') ? path.join(give, '../mob', id.slice(5), 'apply.mcfunction') : path.join(give, id + '.mcfunction');
  const match = fs.existsSync(command) && fs.readFileSync(command, 'utf8')
    .match(/(?:give @s|item replace entity @s armor\.head with) (minecraft:[a-z0-9_]+)\[[^\n]*?minecraft:item_model="(voidsmp:[a-z0-9_]+)"/);
  const icon = id.startsWith('head_') ? 'block/' + id + '_face' : 'item/' + id;
  const source = path.join(custom, 'textures', icon + '.png');
  if (!match || match[2] !== 'voidsmp:' + id || !fs.existsSync(source)) {
    skipped.push(id);
    continue;
  }
  const image = png.decode(fs.readFileSync(source));
  if (image.height > image.width && fs.existsSync(source + '.mcmeta')) {
    image.height = image.width;
    image.data = image.data.subarray(0, image.width * image.height * 4);
  }
  const key = 'oasis_' + id;
  const texture = 'textures/items/oasis/' + id;
  write(texture + '.png', png.encode(image));
  textures[key] = { textures: texture };
  (items[match[1]] ??= []).push({ type: 'definition', model: match[2],
    bedrock_identifier: match[2], bedrock_options: { icon: key } });
}
json('textures/item_texture.json', { resource_pack_name: 'oasis', texture_name: 'atlas.items', texture_data: textures });
for (const texture of ['creeper/creeper', 'skeleton/skeleton', 'skeleton/wither_skeleton', 'spider/spider', 'spider/cave_spider', 'zombie/zombie']) {
  const file = 'textures/entity/' + texture + '.png';
  write(file, fs.readFileSync(path.join(assets, 'minecraft', file)));
}
const fuse = JSON.parse(fs.readFileSync(path.join(assets, 'minecraft/sounds.json'), 'utf8'))['entity.creeper.primed'].sounds[0];
const sound = fuse.name.replace(/^voidsmp:/, '');
write('sounds/oasis/fuse.ogg', fs.readFileSync(path.join(custom, 'sounds', sound + '.ogg')));
json('sounds/sound_definitions.json', { format_version: '1.14.0', sound_definitions: {
  'oasis.creeper.fuse': { category: 'hostile', sounds: ['sounds/oasis/fuse'] }
}});
json('sounds.json', { entity_sounds: { entities: { creeper: { events: {
  fuse: { sound: 'oasis.creeper.fuse', pitch: 0.5 * (fuse.pitch ?? 1), volume: fuse.volume ?? 1 }
}}}}});
execFileSync('jar', ['--create', '--no-manifest', '--file', path.join(out, 'Oasis.mcpack'), '-C', pack, '.'], { stdio: 'inherit' });
fs.writeFileSync(path.join(out, 'oasis-items.json'), JSON.stringify({ format_version: 2, items }, null, 2));
console.log('Mapped icons:', Object.keys(textures).length, 'Unmapped models:', skipped.join(', '));
