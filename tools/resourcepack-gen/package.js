// Builds the final Oasis SMP resource pack zip: mob voices (rp-work/pack), mob textures (rp-work/mobs, from indian.js
// and monsters.js) and the custom item assets (smp/custom/rp, if present). Validates every JSON file and prints
// the SHA-1.
// Usage: node package.js <out.zip>
'use strict';
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { execFileSync } = require('child_process');

const WORK = path.resolve(__dirname, '..');
const STAGE = path.join(WORK, 'stage');
const SOURCES = [path.join(WORK, 'pack'), path.join(WORK, 'mobs'), path.resolve(WORK, '..', 'custom', 'rp')];
// Mob textures from the retired recolour generator; the textures now come from mobs/.
const RETIRED = path.join(WORK, 'pack', 'assets', 'minecraft', 'textures', 'entity');
const OUT = path.resolve(process.argv[2] || path.join(WORK, 'VoidSMP-Pack.zip'));

fs.rmSync(STAGE, { recursive: true, force: true });
fs.mkdirSync(STAGE, { recursive: true });

function copyTree(src, dest) {
  for (const name of fs.readdirSync(src)) {
    if (name === 'pack.mcmeta') continue;
    const s = path.join(src, name);
    const d = path.join(dest, name);
    if (s === RETIRED) continue;
    if (fs.statSync(s).isDirectory()) {
      fs.mkdirSync(d, { recursive: true });
      copyTree(s, d);
    } else if (fs.existsSync(d) && name.endsWith('.json') && /lang|sounds\.json/.test(d)) {
      // merge lang files and sounds.json key by key instead of overwriting
      const merged = { ...JSON.parse(fs.readFileSync(d, 'utf8')), ...JSON.parse(fs.readFileSync(s, 'utf8')) };
      fs.writeFileSync(d, JSON.stringify(merged, null, 2));
    } else {
      fs.copyFileSync(s, d);
    }
  }
}
const used = SOURCES.filter((s) => fs.existsSync(s));
used.forEach((s) => copyTree(s, STAGE));

fs.writeFileSync(path.join(STAGE, 'pack.mcmeta'), JSON.stringify({
  pack: {
    description: { text: "Gamer's Oasis SMP - new monster looks, desi villagers, mob voices and custom items", color: 'gold' },
    min_format: 97,
    max_format: 99,
  },
}, null, 2));

let files = 0;
let bad = 0;
(function check(dir) {
  for (const name of fs.readdirSync(dir)) {
    const p = path.join(dir, name);
    if (fs.statSync(p).isDirectory()) { check(p); continue; }
    files++;
    if (name.endsWith('.json') || name.endsWith('.mcmeta')) {
      let json;
      try { json = JSON.parse(fs.readFileSync(p, 'utf8')); } catch (e) { bad++; console.error('INVALID JSON', path.relative(STAGE, p), e.message); continue; }
      if (name === 'sounds.json') {
        // the client rejects the whole file if a single weight is not a positive integer
        for (const [event, def] of Object.entries(json)) {
          for (const s of def.sounds || []) {
            if (typeof s === 'object' && s.weight !== undefined && !(Number.isInteger(s.weight) && s.weight > 0)) {
              bad++;
              console.error('INVALID SOUND WEIGHT', event, JSON.stringify(s));
            }
          }
        }
      }
    }
  }
})(STAGE);

fs.rmSync(OUT, { force: true });
execFileSync('jar', ['--create', '--no-manifest', '--file', OUT, '-C', STAGE, '.']);
const sha1 = crypto.createHash('sha1').update(fs.readFileSync(OUT)).digest('hex');
console.log(`sources: ${used.map((s) => path.relative(WORK, s)).join(', ')}`);
console.log(`files: ${files}, invalid json: ${bad}, size: ${(fs.statSync(OUT).size / 1024).toFixed(0)} KB`);
console.log(`sha1: ${sha1}`);
