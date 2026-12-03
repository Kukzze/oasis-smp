// Procedural pixel art for Oasis SMP v3: guns, ammo, gadgets, foods, accessories, scrolls, boss items, shields.
// Armor icons and worn layers are recoloured from the official 26.3 textures (see v3.js).
'use strict';
const T = require('./textures.js');

const { hex, canvas, get, put, mix, paint, diag, outline, glow, noise } = T.helpers;

// ---------- shape helpers ----------
const inPoly = (x, y, pts) => {
  let inside = false;
  for (let i = 0, j = pts.length - 1; i < pts.length; j = i++) {
    const [xi, yi] = pts[i];
    const [xj, yj] = pts[j];
    if ((yi > y) !== (yj > y) && x < ((xj - xi) * (y - yi)) / (yj - yi) + xi) inside = !inside;
  }
  return inside;
};
// light comes from the top-left: shade by position inside a bounding box
const shade = (base, x, y, x0, y0, x1, y1) => {
  const t = ((x - x0) / Math.max(1, x1 - x0) + (y - y0) / Math.max(1, y1 - y0)) / 2;
  return t < 0.3 ? mix(base, hex('#ffffff'), 0.35) : t > 0.75 ? mix(base, hex('#000000'), 0.35) : base;
};
function finish(img, line = '#0c0c10', halo) {
  outline(img, hex(line));
  if (halo) glow(img, hex(halo), 1);
  return img;
}

// ---------- guns (diagonal, muzzle toward the top-right) ----------
function gun(spec, frame = 0) {
  const img = canvas(32, 32);
  const metal = hex(spec.metal);
  const metalL = mix(metal, hex('#ffffff'), 0.35);
  const metalD = mix(metal, hex('#000000'), 0.4);
  const wood = hex(spec.wood || '#6b3f1d');
  const woodD = mix(wood, hex('#000000'), 0.35);
  const accent = hex(spec.accent || '#f2c14e');
  paint(img, diag((a, p) => {
    // muzzle flash on the second frame of animated guns
    if (spec.flash && frame === 1 && a > spec.barrelEnd && a < spec.barrelEnd + 4 && Math.abs(p) < 2.5 - (a - spec.barrelEnd) * 0.5) return hex('#ffe27a');
    // barrel(s)
    for (const off of spec.barrels || [0]) {
      if (a >= spec.bodyEnd - 1 && a < spec.barrelEnd && Math.abs(p - off) < spec.barrelW) {
        if (a > spec.barrelEnd - 1.2) return metalD;
        return p - off < 0 ? metalL : metal;
      }
    }
    // scope on the top side
    if (spec.scope && a >= spec.scope[0] && a < spec.scope[1] && p > -spec.bodyW - 3.2 && p < -spec.bodyW + 0.2) {
      if (a < spec.scope[0] + 1 || a > spec.scope[1] - 1) return hex('#7df9ff');
      return p < -spec.bodyW - 2 ? metalL : metalD;
    }
    // tank (flamethrower) under the body
    if (spec.tank && Math.hypot(a - spec.tank[0], p - spec.tank[1]) < spec.tank[2]) {
      return Math.hypot(a - spec.tank[0] + 1, p - spec.tank[1] + 1) < spec.tank[2] * 0.45 ? mix(accent, hex('#ffffff'), 0.4) : accent;
    }
    // body / receiver
    if (a >= spec.bodyStart && a < spec.bodyEnd && Math.abs(p) < spec.bodyW) {
      if (spec.stripe && Math.abs(a - spec.stripe) < 0.8) return accent;
      return p < -spec.bodyW + 1 ? metalL : p > spec.bodyW - 1 ? metalD : metal;
    }
    // magazine hanging below the body
    if (spec.mag && a >= spec.mag[0] && a < spec.mag[1] && p >= spec.bodyW - 0.5 && p < spec.bodyW + spec.mag[2]) {
      return (Math.floor(p) % 2 === 0) ? metalD : hex(spec.magColor || spec.metal);
    }
    // grip
    if (spec.grip && a >= spec.grip[0] && a < spec.grip[1] && p >= spec.bodyW - 0.5 && p < spec.bodyW + spec.grip[2]) {
      return (a - spec.grip[0]) < 1 ? woodD : wood;
    }
    // stock
    if (spec.stock && a >= spec.stock[0] && a < spec.bodyStart && Math.abs(p - 1) < spec.stock[1]) {
      return p > 1.5 ? woodD : wood;
    }
    // taser prongs
    if (spec.prongs && a >= spec.barrelEnd && a < spec.barrelEnd + 2 && (Math.abs(p - 1.2) < 0.5 || Math.abs(p + 1.2) < 0.5)) return accent;
    return null;
  }));
  return finish(img, '#0a0a0c', spec.halo);
}
const GUNS = {
  desi_katta: { metal: '#6b7280', wood: '#7c4a21', accent: '#f59e0b', bodyStart: 9, bodyEnd: 20, bodyW: 2.4, barrelEnd: 31, barrelW: 1.1, grip: [9, 14, 6], stripe: 17 },
  ak47: { metal: '#3f3f46', wood: '#9a5b2a', accent: '#d97706', bodyStart: 9, bodyEnd: 27, bodyW: 2.2, barrelEnd: 41, barrelW: 0.9, stock: [1, 2.6], grip: [16, 19, 5], mag: [20, 24.5, 7], magColor: '#52525b', flash: true },
  shotgun: { metal: '#52525b', wood: '#5c3317', accent: '#ef4444', bodyStart: 10, bodyEnd: 23, bodyW: 2.3, barrelEnd: 40, barrelW: 1.3, barrels: [-0.8, 1.6], stock: [2, 2.8], grip: [13, 16, 4], stripe: 21 },
  sniper: { metal: '#1f2937', wood: '#365314', accent: '#22d3ee', bodyStart: 8, bodyEnd: 26, bodyW: 2, barrelEnd: 43, barrelW: 0.8, stock: [0, 2.6], grip: [13, 16, 5], scope: [13, 25], mag: [19, 22, 4] },
  rocket_launcher: { metal: '#3f6212', wood: '#3f3f46', accent: '#ef4444', bodyStart: 6, bodyEnd: 30, bodyW: 3.4, barrelEnd: 36, barrelW: 3.4, grip: [14, 17, 6], stripe: 28, halo: '#f97316' },
  minigun: { metal: '#71717a', wood: '#27272a', accent: '#facc15', bodyStart: 6, bodyEnd: 20, bodyW: 3.6, barrelEnd: 40, barrelW: 0.7, barrels: [-2, -0.7, 0.7, 2], grip: [10, 14, 5], stripe: 18, flash: true },
  flamethrower: { metal: '#7f1d1d', wood: '#292524', accent: '#fb923c', bodyStart: 8, bodyEnd: 26, bodyW: 2, barrelEnd: 38, barrelW: 1.2, grip: [12, 15, 5], tank: [18, 5.5, 3.6], halo: '#fb923c', flash: true },
  taser: { metal: '#facc15', wood: '#18181b', accent: '#38bdf8', bodyStart: 9, bodyEnd: 22, bodyW: 2.6, barrelEnd: 27, barrelW: 1.8, grip: [10, 14, 6], prongs: true, halo: '#38bdf8' },
};

// ---------- small item icons (32x32, upright) ----------
function bullet() {
  const img = canvas(32, 32);
  for (const [cx, off] of [[11, 2], [17, 0], [23, 3]]) {
    paint(img, (x, y) => {
      if (Math.abs(x - cx) > 2.6) return null;
      const top = 7 + off;
      if (y < top || y > 27) return null;
      if (y < top + 6) return Math.abs(x - cx) < 2.6 - Math.max(0, (top + 3 - y) * 0.7) ? shade(hex('#d97706'), x, y, cx - 3, top, cx + 3, top + 6) : null;
      return y > 25 ? hex('#78350f') : shade(hex('#facc15'), x, y, cx - 3, top, cx + 3, 27);
    });
  }
  return finish(img, '#2a1600');
}
function shell() {
  const img = canvas(32, 32);
  for (const [cx, off] of [[12, 0], [21, 3]]) {
    paint(img, (x, y) => {
      if (Math.abs(x - cx) > 3.6 || y < 6 + off || y > 27) return null;
      if (y > 21) return shade(hex('#facc15'), x, y, cx - 4, 21, cx + 4, 27);
      return Math.abs(y - 13 - off) < 0.6 ? hex('#fecaca') : shade(hex('#dc2626'), x, y, cx - 4, 6, cx + 4, 21);
    });
  }
  return finish(img, '#1a0505');
}
function rocket() {
  const img = canvas(32, 32);
  paint(img, diag((a, p) => {
    if (a > 4 && a < 30 && Math.abs(p) < 2.6) return Math.abs(a - 12) < 1 ? hex('#facc15') : p < -1 ? hex('#a3e635') : hex('#4d7c0f');
    if (a >= 30 && a < 37 && Math.abs(p) < 2.6 - (a - 30) * 0.38) return hex('#ef4444');
    if (a > 2 && a < 9 && Math.abs(p) > 2.4 && Math.abs(p) < 5 - (a - 2) * 0.35) return hex('#71717a');
    if (a > 0 && a < 4 && Math.abs(p) < 1.6) return hex('#fb923c');
    return null;
  }));
  return finish(img, '#0f1a05', '#fb923c');
}
function fuel() {
  const img = canvas(32, 32);
  paint(img, (x, y) => {
    if (x > 7 && x < 25 && y > 8 && y < 28) {
      if (Math.abs(x - 16) < 6 && Math.abs(y - 18) < 0.8) return hex('#fde68a');
      return shade(hex('#dc2626'), x, y, 7, 8, 25, 28);
    }
    if (x > 18 && x < 24 && y > 4 && y <= 8) return hex('#3f3f46');
    if (x > 9 && x < 16 && y > 5 && y <= 8 && (x < 11 || x > 14 || y < 7)) return hex('#991b1b');
    return null;
  });
  return finish(img, '#1a0303');
}
function jetpack(frame) {
  const img = canvas(32, 32);
  paint(img, (x, y) => {
    for (const cx of [11, 21]) {
      if (Math.abs(x - cx) < 4 && y > 5 && y < 22) {
        if (y < 8) return hex('#ef4444');
        return shade(hex('#94a3b8'), x, y, cx - 4, 6, cx + 4, 22);
      }
      if (Math.abs(x - cx) < 2.5 && y >= 22 && y < 24) return hex('#3f3f46');
      const flame = 24 + (frame % 2 ? 6 : 4);
      if (y >= 24 && y < flame && Math.abs(x - cx) < 2.6 - (y - 24) * 0.4) return y < 26 ? hex('#fde047') : hex('#f97316');
    }
    if (x > 14 && x < 18 && y > 9 && y < 18) return hex('#475569');
    return null;
  });
  return finish(img, '#0b0f14', '#f97316');
}
function grapple() {
  const img = canvas(32, 32);
  paint(img, (x, y) => {
    // rope coil at the bottom, hook claws at the top
    if (Math.hypot(x - 11, y - 22) < 6.5 && Math.hypot(x - 11, y - 22) > 3.5) return (Math.floor(Math.atan2(y - 22, x - 11) * 4) % 2) ? hex('#d6b26e') : hex('#a1803f');
    if (Math.abs((x - 14) - (22 - y) * 0.55) < 0.9 && y > 6 && y < 19) return hex('#a1803f');
    if (Math.abs(x - 21) < 1.2 && y > 3 && y < 12) return hex('#cbd5e1');
    for (const s of [-1, 1]) {
      const r = Math.hypot(x - (21 + s * 3.2), y - 7);
      if (r > 2.2 && r < 3.6 && y < 8 && (s > 0 ? x > 21 : x < 21)) return hex('#94a3b8');
    }
    return null;
  });
  return finish(img, '#111111');
}
function magnet() {
  const img = canvas(32, 32);
  paint(img, (x, y) => {
    const r = Math.hypot(x - 16, y - 14);
    if (y <= 14 && r > 5 && r < 11) return shade(hex('#dc2626'), x, y, 5, 3, 27, 14);
    if (y > 14 && y < 26 && ((x > 5 && x < 11) || (x > 21 && x < 27))) return y > 21 ? hex('#e2e8f0') : shade(hex('#dc2626'), x, y, 5, 14, 27, 26);
    return null;
  });
  return finish(img, '#1a0303', '#93c5fd');
}
function bandage() {
  const img = canvas(32, 32);
  paint(img, (x, y) => {
    const r = Math.hypot(x - 14, y - 17);
    if (r < 9) return r < 3 ? hex('#a8a29e') : (Math.floor(r) % 2 ? hex('#f5f5f4') : hex('#e7e5e4'));
    if (x >= 20 && x < 29 && y > 21 && y < 27) return hex('#fafaf9');
    if (Math.abs(x - 14) < 1 && Math.abs(y - 17) < 4 || Math.abs(y - 17) < 1 && Math.abs(x - 14) < 4) return hex('#dc2626');
    return null;
  });
  return finish(img, '#3f3a36');
}
function medkit() {
  const img = canvas(32, 32);
  paint(img, (x, y) => {
    if (x > 11 && x < 21 && y > 5 && y <= 8 && !(x > 13 && x < 19 && y > 6)) return hex('#52525b');
    if (x > 4 && x < 28 && y > 8 && y < 27) {
      if ((Math.abs(x - 16) < 2.2 && Math.abs(y - 17.5) < 6.5) || (Math.abs(y - 17.5) < 2.2 && Math.abs(x - 16) < 6.5)) return hex('#dc2626');
      return shade(hex('#f8fafc'), x, y, 4, 8, 28, 27);
    }
    return null;
  });
  return finish(img, '#1f2937');
}
// foods
function ladoo() {
  const img = canvas(32, 32);
  for (const [cx, cy, r] of [[11, 20, 7], [21, 20, 7], [16, 11, 7]]) {
    paint(img, (x, y) => {
      const d = Math.hypot(x - cx, y - cy);
      if (d > r) return null;
      if (noise(Math.floor(x), Math.floor(y), 3) > 0.82) return hex('#fef3c7');
      return mix(hex('#fbbf24'), hex('#c2410c'), (x - cx + y - cy) / (2 * r) + 0.4);
    });
  }
  return finish(img, '#431407');
}
function samosa() {
  const img = canvas(32, 32);
  const tri = [[16, 4], [28, 27], [4, 27]];
  paint(img, (x, y) => {
    if (!inPoly(x, y, tri)) return null;
    if (noise(Math.floor(x), Math.floor(y), 7) > 0.88) return hex('#7c2d12');
    if (Math.abs(x - 16) < 0.7 && y > 8) return hex('#b45309');
    return mix(hex('#fcd34d'), hex('#b45309'), (y - 4) / 26 + (x - 16) / 40);
  });
  return finish(img, '#3b1d04');
}
function chai(frame) {
  const img = canvas(32, 32);
  paint(img, (x, y) => {
    // clay kulhad cup with chai inside and rising steam
    if (y > 12 && y < 28 && Math.abs(x - 16) < 9 - (y - 12) * 0.2) {
      if (y < 14.5) return hex('#d6a26c');
      return shade(hex('#b45309'), x, y, 7, 12, 25, 28);
    }
    const sx = 16 + Math.sin((y + frame * 3) * 0.7) * 2.2;
    if (y > 2 && y < 11 && Math.abs(x - sx) < 0.9 && (y + frame) % 4 !== 0) return hex('#e5e7eb', 180);
    return null;
  });
  return finish(img, '#3b1804');
}
function jalebi() {
  const img = canvas(32, 32);
  paint(img, (x, y) => {
    const dx = x - 16;
    const dy = y - 16;
    const r = Math.hypot(dx, dy);
    const ang = Math.atan2(dy, dx) + Math.PI;
    const target = 2 + (ang / (2 * Math.PI)) * 3.6;
    for (let k = 0; k < 4; k++) {
      if (Math.abs(r - (target + k * 3.6)) < 1.2 && r < 13.5) return k % 2 ? hex('#f97316') : hex('#fb923c');
    }
    return null;
  });
  return finish(img, '#431407', '#fde68a');
}
function flask(liquid, glowColor, frame = 0) {
  const img = canvas(32, 32);
  const L = hex(liquid);
  paint(img, (x, y) => {
    if (Math.abs(x - 16) < 2.6 && y > 3 && y < 10) return y < 6 ? hex('#92400e') : hex('#e0f2fe', 200);
    const r = Math.hypot(x - 16, y - 19);
    if (r < 9) {
      const surface = 15 + Math.sin(x * 0.8 + frame) * 0.8;
      if (y < surface) return hex('#e0f2fe', 140);
      const sparkle = noise(Math.floor(x), Math.floor(y), frame) > 0.9;
      return sparkle ? hex('#ffffff') : mix(L, hex('#000000'), (y - 15) / 22);
    }
    return null;
  });
  return finish(img, '#0b1020', glowColor);
}
// accessories
function mala() {
  const img = canvas(32, 32);
  for (let k = 0; k < 18; k++) {
    const t = (k / 18) * Math.PI * 2;
    const cx = 16 + Math.cos(t) * 10;
    const cy = 15 + Math.sin(t) * 10;
    paint(img, (x, y) => (Math.hypot(x - cx, y - cy) < 2 ? (Math.hypot(x - cx + 0.6, y - cy + 0.6) < 0.8 ? hex('#d6a26c') : hex('#7c2d12')) : null));
  }
  paint(img, (x, y) => (Math.hypot(x - 16, y - 27.5) < 2.6 ? hex('#facc15') : (Math.abs(x - 16) < 1 && y > 27 && y < 31 ? hex('#dc2626') : null)));
  return finish(img, '#1c0a03');
}
function gem(colors, setColor, frame = 0) {
  const img = canvas(32, 32);
  const C = colors.map((c) => hex(c));
  paint(img, (x, y) => {
    const dx = x - 16;
    const dy = y - 16;
    const d = Math.abs(dx) + Math.abs(dy) * 1.15;
    if (d > 14) return null;
    if (d > 12) return hex(setColor);
    const facet = (Math.floor((Math.atan2(dy, dx) + Math.PI) / (Math.PI / 3)) + 6) % C.length;
    const shine = Math.abs(dx - dy - (frame * 6 - 12)) < 1.6 ? 0.7 : 0;
    return mix(C[facet], hex('#ffffff'), Math.max(shine, Math.max(0, 1 - d / 5) * 0.6));
  });
  return finish(img, '#120a02', colors[0]);
}
function naagMani(frame) {
  const img = gem(['#22c55e', '#16a34a', '#4ade80', '#15803d', '#86efac', '#14532d'], '#a16207', frame);
  // a serpent coiling around the jewel
  paint(img, (x, y) => {
    const r = Math.hypot(x - 16, y - 16);
    const ang = Math.atan2(y - 16, x - 16);
    if (Math.abs(r - 14.5) < 1 && Math.sin(ang * 3) > -0.2) return hex('#14532d');
    if (Math.hypot(x - 28, y - 13) < 1.6) return hex('#166534');
    return null;
  });
  return img;
}
function scroll(seal, symbol) {
  const img = canvas(32, 32);
  const S = hex(seal);
  paint(img, (x, y) => {
    if (y > 6 && y < 26 && x > 7 && x < 25) {
      if (Math.abs(y - (9 + Math.floor((x - 8) / 4) * 0)) < 0 ) return null;
      return mix(hex('#fef3c7'), hex('#d6b26e'), (y - 6) / 26 + noise(Math.floor(x), Math.floor(y), 2) * 0.15);
    }
    if ((y >= 4 && y <= 7 || y >= 25 && y <= 28) && x > 5 && x < 27) return shade(hex('#b45309'), x, y, 5, 4, 27, 28);
    return null;
  });
  // a symbol drawn in ink and a wax seal
  paint(img, (x, y) => {
    if (symbol === 'house' && ((y > 14 && y < 20 && x > 12 && x < 20) || (y <= 14 && y > 10 && Math.abs(x - 16) < 15 - y + 1))) return hex('#44403c');
    if (symbol === 'arrows' && [11, 16, 21].some((c) => Math.abs(x - c) < 0.7 && y > 10 && y < 20) || symbol === 'arrows' && [11, 16, 21].some((c) => y >= 19 && y < 21 && Math.abs(x - c) < 21 - y)) return hex('#44403c');
    if (symbol === 'heart' && (Math.hypot(x - 14, y - 13) < 2.4 || Math.hypot(x - 18, y - 13) < 2.4 || inPoly(x, y, [[11.6, 14], [20.4, 14], [16, 19.5]]))) return hex('#dc2626');
    if (symbol === 'golem' && ((Math.abs(x - 16) < 2.5 && y > 9 && y < 13) || (Math.abs(x - 16) < 4 && y >= 13 && y < 19))) return hex('#57534e');
    if (Math.hypot(x - 23, y - 23) < 3) return Math.hypot(x - 22.4, y - 22.4) < 1.2 ? mix(S, hex('#ffffff'), 0.4) : S;
    return null;
  });
  return finish(img, '#291704');
}
function horn(light, dark, tip) {
  const img = canvas(32, 32);
  paint(img, (x, y) => {
    // a curved horn sweeping from the bottom-left base to the top-right tip
    const t = (x - 4) / 24;
    if (t < 0 || t > 1) return null;
    const cy = 26 - 20 * Math.sin(t * Math.PI * 0.55) - 2 * t;
    const w = 4.6 * (1 - t) + 0.6;
    if (Math.abs(y - cy) > w) return null;
    if (t > 0.82) return hex(tip);
    if (Math.floor(t * 12) % 3 === 0) return hex(dark);
    return mix(hex(light), hex(dark), (y - cy + w) / (2 * w) * 0.8);
  });
  return finish(img, '#140a05');
}
function crown(frame) {
  const img = canvas(32, 32);
  paint(img, (x, y) => {
    if (y > 18 && y < 27 && x > 4 && x < 28) {
      if (Math.abs(y - 22.5) < 1.6 && x % 6 === 4) return hex('#dc2626');
      return shade(hex('#facc15'), x, y, 4, 18, 28, 27);
    }
    for (const [cx, h] of [[6, 9], [11, 6], [16, 3], [21, 6], [26, 9]]) {
      if (y <= 18 && y > h && Math.abs(x - cx) < (y - h) * 0.32 + 0.6) return shade(hex('#eab308'), x, y, cx - 3, h, cx + 3, 18);
      if (Math.hypot(x - cx, y - h) < 1.4) return frame % 2 ? hex('#fca5a5') : hex('#ef4444');
    }
    return null;
  });
  return finish(img, '#291a02', '#f87171');
}
// shield face, drawn at 24x44 so the 12x22 plate keeps its proportions
function shieldFace(kind) {
  const img = canvas(24, 44);
  paint(img, (x, y) => {
    const edge = x < 2 || x > 22 || y < 2 || y > 42;
    if (edge) return kind === 'sudarshan' ? hex('#b45309') : hex('#14532d');
    const cx = x - 12;
    const cy = y - 21;
    if (kind === 'sudarshan') {
      const r = Math.hypot(cx, cy);
      const ang = Math.atan2(cy, cx);
      if (r < 3) return hex('#fef08a');
      if (r < 8.5 && Math.cos(ang * 12) > 0.2) return hex('#f59e0b');
      if (r < 9.5 && r > 8.5) return hex('#facc15');
      if (r < 10.5 && Math.cos(ang * 12) > 0.75) return hex('#fde68a');
      return mix(hex('#1e3a8a'), hex('#0b1437'), (y / 44));
    }
    // naag: a coiled serpent on dark green scales
    const s = Math.sin(cy * 0.45) * 5;
    if (Math.abs(cx - s) < 2.4 && y > 8 && y < 38) return Math.abs(cx - s) < 1 ? hex('#bef264') : hex('#65a30d');
    if (y >= 5 && y <= 9 && Math.abs(cx - Math.sin(-16 * 0.45) * 5) < 3.5) return hex('#84cc16');
    return (x + y) % 4 === 0 ? hex('#166534') : hex('#14532d');
  });
  return img;
}

module.exports = {
  T,
  guns: Object.fromEntries(Object.entries(GUNS).map(([id, spec]) => [id, spec.flash ? { frames: [gun(spec, 0), gun(spec, 1)], frametime: 6 } : { frames: [gun(spec, 0)] }])),
  icons: {
    bullet: { frames: [bullet()] },
    shell: { frames: [shell()] },
    rocket: { frames: [rocket()] },
    fuel: { frames: [fuel()] },
    jetpack: { frames: [0, 1].map(jetpack), frametime: 4 },
    grappling_hook: { frames: [grapple()] },
    magnet: { frames: [magnet()] },
    bandage: { frames: [bandage()] },
    medkit: { frames: [medkit()] },
    ladoo: { frames: [ladoo()] },
    samosa: { frames: [samosa()] },
    chai: { frames: [0, 1, 2, 3].map(chai), frametime: 5 },
    jalebi: { frames: [jalebi()] },
    amrit: { frames: [0, 1, 2, 3].map((f) => flask('#facc15', '#fde047', f)), frametime: 4 },
    soma: { frames: [0, 1, 2, 3].map((f) => flask('#7c3aed', '#c084fc', f)), frametime: 4 },
    rudraksha_mala: { frames: [mala()] },
    kaustubh_mani: { frames: [0, 1, 2, 3].map((f) => gem(['#60a5fa', '#2563eb', '#a78bfa', '#1d4ed8', '#c4b5fd', '#1e3a8a'], '#eab308', f)), frametime: 4 },
    naag_mani: { frames: [0, 1, 2, 3].map(naagMani), frametime: 4 },
    scroll_ghar_wapsi: { frames: [scroll('#2563eb', 'house')] },
    scroll_baan_varsha: { frames: [scroll('#dc2626', 'arrows')] },
    scroll_aarogya: { frames: [scroll('#16a34a', 'heart')] },
    scroll_sahayak: { frames: [scroll('#78716c', 'golem')] },
    mahisha_aahvan: { frames: [horn('#3f3f46', '#18181b', '#dc2626')] },
    lanka_mukut: { frames: [0, 1].map(crown), frametime: 10 },
    mahisha_shringa: { frames: [horn('#f5f0dc', '#b91c1c', '#7f1d1d')] },
    chandrahas_ratna: { frames: [0, 1, 2, 3].map((f) => gem(['#ef4444', '#b91c1c', '#f87171', '#7f1d1d', '#fecaca', '#991b1b'], '#d4d4d8', f)), frametime: 4 },
  },
  shields: { sudarshan_dhaal: shieldFace('sudarshan'), naag_dhaal: shieldFace('naag') },
  get, put,
};
