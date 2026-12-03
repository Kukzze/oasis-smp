// Adds Hindi voicelines to mob sound events. Each batch take (voice/<batch>.mp3) is cut into its lines using the
// segment list in voice/<batch>.segs.json, encoded to Ogg Vorbis in pack/assets/voidsmp/sounds/mob/, and every
// event in voice/mobs.json gets its vanilla sounds plus the voicelines, weighted so the vanilla sound still plays
// part of the time (the voice is not on every single ambient call). "only" events play their lines alone; those
// takes are premixed, with the vanilla sound already under the voice.
// Usage: node mobvoice.js
'use strict';
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');

const WORK = path.resolve(__dirname, '..');
const VOICE = path.join(WORK, 'voice');
const OUT_DIR = path.join(WORK, 'pack', 'assets', 'voidsmp', 'sounds', 'mob');
const SOUNDS_JSON = path.join(WORK, 'pack', 'assets', 'minecraft', 'sounds.json');
const plan = JSON.parse(fs.readFileSync(path.join(VOICE, 'mobs.json'), 'utf8'));
const vanilla = JSON.parse(fs.readFileSync(path.join(WORK, 'vanilla-sounds.json'), 'utf8'));

// Hostile events hear the voice half the time, everything else 40% of the time.
const HOSTILE = /zombie|skeleton|spider|enderman|drowned|husk|stray|parched|wither|phantom|warden|dragon|guardian|creaking|bogged|creeper|pillager|vindicator|evoker|ravager|piglin|blaze|hoglin|zoglin|vex|witch|silverfish|endermite|shulker/;

// The server plays some events at a fixed pitch (the creeper fuse at 0.5). Their voicelines get the inverse pitch
// so the words keep their natural speed.
function voiceEntry(event, id, props) {
  const codePitch = (plan.codePitch || {})[event];
  return { name: `voidsmp:mob/${id}`, ...props, ...(codePitch ? { pitch: 1 / codePitch } : {}) };
}

// Only lines that some event plays are cut; a line dropped from every event also loses its old cut.
const used = new Set([plan.events, plan.extend || {}, plan.only || {}].flatMap((m) => Object.values(m).flat()));

fs.mkdirSync(OUT_DIR, { recursive: true });
let cut = 0;
for (const [batch, { lines, premixed }] of Object.entries(plan.batches)) {
  const take = path.join(VOICE, `${batch}.mp3`);
  const { segs } = JSON.parse(fs.readFileSync(path.join(VOICE, `${batch}.segs.json`), 'utf8'));
  if (segs.length !== lines.length) throw new Error(`${batch}: ${segs.length} segments for ${lines.length} lines`);
  // premixed takes are already levelled; loudnorm would pump up the quiet vanilla tail after the voice
  const level = premixed ? '' : ',loudnorm=I=-16:TP=-1.5';
  lines.forEach(([id], i) => {
    const out = path.join(OUT_DIR, `${id}.ogg`);
    if (!used.has(id)) {
      fs.rmSync(out, { force: true });
      return;
    }
    const [a, b] = segs[i];
    const start = Math.max(0, a - 0.05);
    const dur = b - a + 0.15;
    const fadeOut = Math.max(0, dur - 0.08).toFixed(3);
    execFileSync('ffmpeg', ['-v', 'error', '-y', '-ss', start.toFixed(3), '-t', dur.toFixed(3), '-i', take,
      '-af', `afade=t=in:d=0.03,afade=t=out:st=${fadeOut}:d=0.08${level}`,
      '-ac', '1', '-ar', '44100', '-c:a', 'libvorbis', '-q:a', '5', out]);
    cut++;
  });
}

const sounds = JSON.parse(fs.readFileSync(SOUNDS_JSON, 'utf8'));
for (const [event, ids] of Object.entries(plan.events)) {
  const base = vanilla[event];
  const entries = base.sounds.map((s) => (typeof s === 'string' ? { name: s } : { ...s }));
  const total = entries.reduce((n, s) => n + (s.weight || 1), 0);
  const nVoice = ids.length;
  // share = nVoice*B / (nVoice*B + total*A)
  const [A, B] = HOSTILE.test(event) ? [nVoice, total] : [3 * nVoice, 2 * total];
  for (const s of entries) s.weight = (s.weight || 1) * A;
  // events with no vanilla sound (snow golem) get the voicelines only; weights must be positive integers
  for (const id of ids) entries.push(voiceEntry(event, id, { weight: Math.max(1, B), volume: 0.9 }));
  sounds[event] = { replace: true, sounds: entries, ...(base.subtitle ? { subtitle: base.subtitle } : {}) };
}
// "extend" events already have custom sounds (the villager voices); the new lines are added next to them.
// Earlier mob lines are dropped first so running this again does not duplicate them.
for (const [event, ids] of Object.entries(plan.extend || {})) {
  const current = sounds[event];
  if (!current) throw new Error(`extend: ${event} has no existing sounds`);
  const kept = current.sounds.filter((s) => !String(typeof s === 'string' ? s : s.name).startsWith('voidsmp:mob/'));
  current.sounds = [...kept, ...ids.map((id) => voiceEntry(event, id, { weight: 1, volume: 0.9 }))];
}
// "only" events play nothing but their lines, so every creeper fuse says its line over the vanilla hiss.
for (const [event, ids] of Object.entries(plan.only || {})) {
  if (plan.events[event]) throw new Error(`${event} is listed in both events and only`);
  const { subtitle } = vanilla[event];
  sounds[event] = { replace: true, sounds: ids.map((id) => voiceEntry(event, id, { volume: 1 })), ...(subtitle ? { subtitle } : {}) };
}
fs.writeFileSync(SOUNDS_JSON, JSON.stringify(sounds, null, 2));
const updated = [plan.events, plan.extend || {}, plan.only || {}].reduce((n, m) => n + Object.keys(m).length, 0);
console.log(`voicelines cut: ${cut}, events updated: ${updated}`);
