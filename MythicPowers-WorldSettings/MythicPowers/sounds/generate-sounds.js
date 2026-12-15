#!/usr/bin/env node
/*
 * MythicPowers' own sounds (1.41.0).
 *
 * Every sound the plugin plays is made here from nothing: oscillators, noise, filters and echoes, worked out sample by
 * sample. Nothing is recorded and nothing comes from Minecraft. The GitHub build runs this file before it builds the jar
 * (see HOW-TO-BUILD.txt):
 *
 *     node MythicPowers/sounds/generate-sounds.js
 *
 * It needs oggenc (sudo apt-get install vorbis-tools) and writes into src/main/resources/sounds/:
 *     MythicPowers-sounds.zip   the resource pack the plugin sends to players
 *     sounds.txt                the sounds in the pack, one per line (the plugin reads it)
 *     pack.properties           where the pack will be on the GitHub Releases page (the plugin can send players there)
 *
 * Each sound is named after the Minecraft sound whose job it does in the plugin: "block.beacon.activate" is the sound of
 * a power coming on, so the plugin plays mythicpowers:block.beacon.activate where it used to play Minecraft's.
 * The same seeds always give the same sounds, so every build makes exactly the same pack.
 *
 * To hear them without building anything, open preview.html (next to this file) in a browser.
 * "node generate-sounds.js --check" makes every sound and prints its length and loudness, without oggenc.
 */
'use strict';

const SR = 44100;
const TAU = Math.PI * 2;

// ------------------------------------------------------------------ randomness (seeded: every build sounds the same)

let R = Math.random;

function seeded(seed) {
  let a = seed >>> 0;
  return () => {
    a = (a + 0x6D2B79F5) >>> 0;
    let t = a;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

function hashOf(text) {
  let h = 2166136261;
  for (let i = 0; i < text.length; i++) {
    h ^= text.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  return h >>> 0;
}

const rr = (a, b) => a + (b - a) * R();
const ri = (a, b) => Math.floor(rr(a, b + 1));
const pick = list => list[Math.floor(R() * list.length)];

// ------------------------------------------------------------------ basics

/** Seconds to samples. */
const S = sec => Math.round(sec * SR);
/** A length in samples, at least 1. */
const N = sec => Math.max(1, S(sec));
/** A number or a function of time, as a function of time. */
const fn = v => (typeof v === 'function' ? v : () => v);

/** The frequency of a note like "F#4" (A4 = 440 Hz). */
function note(name) {
  const m = /^([A-G])(#|b)?(-?\d)$/.exec(name);
  if (!m) throw new Error('bad note ' + name);
  const base = { C: -9, D: -7, E: -5, F: -4, G: -2, A: 0, B: 2 }[m[1]];
  const acc = m[2] === '#' ? 1 : m[2] === 'b' ? -1 : 0;
  return 440 * Math.pow(2, (base + acc + (Number(m[3]) - 4) * 12) / 12);
}

/**
 * A level that moves between points: [[seconds, level, curve], ...]. curve shapes the way to that point:
 * above 1 it starts slowly, below 1 it starts fast.
 */
function env(points) {
  return t => {
    if (t <= points[0][0]) return points[0][1];
    for (let i = 1; i < points.length; i++) {
      const p = points[i];
      if (t <= p[0]) {
        const q = points[i - 1];
        const u = p[0] > q[0] ? (t - q[0]) / (p[0] - q[0]) : 1;
        const k = p[2] || 1;
        return q[1] + (p[1] - q[1]) * (k === 1 ? u : Math.pow(u, k));
      }
    }
    return points[points.length - 1][1];
  };
}

/** Up to full in attack seconds, then down by itself: it falls to 37% every tau seconds. */
const hit = (attack, tau) => t => (t < attack ? t / attack : Math.exp(-(t - attack) / tau));

/** From nothing up to full at peak (a part of dur, 0 to 1) and back to nothing at the end. */
const swell = (dur, peak = 0.5, up = 2, down = 1.5) => t => {
  const u = Math.min(1, Math.max(0, t / dur));
  return u < peak ? Math.pow(u / peak, up) : Math.pow(Math.max(0, (1 - u) / (1 - peak)), down);
};

/** A frequency sliding from a to b in secs seconds (evenly in pitch), then staying at b. */
const glide = (a, b, secs, k = 1) => t => a * Math.pow(b / a, Math.pow(Math.min(1, Math.max(0, t / secs)), k));

function gain(x, level) {
  const L = fn(level), y = new Float32Array(x.length);
  for (let i = 0; i < x.length; i++) y[i] = x[i] * L(i / SR);
  return y;
}

/** Puts sounds together: each layer is [samples, start in seconds, level]. */
function mix(...layers) {
  let n = 1;
  for (const [x, at = 0] of layers) n = Math.max(n, S(at) + x.length);
  const out = new Float32Array(n);
  for (const [x, at = 0, g = 1] of layers) {
    const o = S(at);
    for (let i = 0; i < x.length; i++) out[o + i] += x[i] * g;
  }
  return out;
}

function peakOf(x) {
  let p = 0;
  for (let i = 0; i < x.length; i++) {
    const a = Math.abs(x[i]);
    if (a > p) p = a;
  }
  return p;
}

/** The same sound with its loudest moment at peak. */
function nz(x, peak = 1) {
  const p = peakOf(x);
  if (p < 1e-12) return x;
  const g = peak / p, y = new Float32Array(x.length);
  for (let i = 0; i < x.length; i++) y[i] = x[i] * g;
  return y;
}

/** Warm overdrive: loud parts are rounded off. */
function drive(x, amount) {
  const y = nz(x), d = Math.tanh(amount);
  for (let i = 0; i < y.length; i++) y[i] = Math.tanh(y[i] * amount) / d;
  return y;
}

function reverse(x) {
  return Float32Array.from(x).reverse();
}

/** The level going up and down rate times a second (the rate may change over time); depth 0 to 1. */
function tremolo(x, rate, depth = 0.5) {
  const Rt = fn(rate), out = new Float32Array(x.length);
  let ph = 0;
  for (let i = 0; i < x.length; i++) {
    ph += Rt(i / SR) / SR;
    out[i] = x[i] * (1 - depth * 0.5 * (1 - Math.cos(TAU * ph)));
  }
  return out;
}

// ------------------------------------------------------------------ sources

function blep(t, dt) {
  if (t < dt) {
    t /= dt;
    return t + t - t * t - 1;
  }
  if (t > 1 - dt) {
    t = (t - 1) / dt;
    return t * t + t + t + 1;
  }
  return 0;
}

/**
 * A tone: shape is sine, tri, saw, square or pulse (opts.duty); freq and level are numbers or functions of time.
 * opts.vib = [rate, depth] wobbles the pitch; opts.phase starts it part of the way round (0 to 1).
 */
function osc(dur, freq, level = 1, shape = 'sine', opts = {}) {
  const n = N(dur), out = new Float32Array(n), F = fn(freq), L = fn(level);
  const vib = opts.vib || [0, 0], duty = opts.duty || 0.5;
  let ph = opts.phase || 0;
  for (let i = 0; i < n; i++) {
    const t = i / SR;
    let f = F(t);
    if (vib[1]) f *= 1 + vib[1] * Math.sin(TAU * vib[0] * t);
    const dt = Math.min(0.45, Math.abs(f) / SR);
    let v;
    switch (shape) {
      case 'sine': v = Math.sin(TAU * ph); break;
      case 'tri': v = 1 - 4 * Math.abs(ph - 0.5); break;
      case 'saw': v = 2 * ph - 1 - blep(ph, dt); break;
      case 'square': v = (ph < 0.5 ? 1 : -1) + blep(ph, dt) - blep((ph + 0.5) % 1, dt); break;
      case 'pulse': v = (ph < duty ? 1 : -1) + blep(ph, dt) - blep((ph + 1 - duty) % 1, dt); break;
      default: throw new Error('unknown shape ' + shape);
    }
    out[i] = v * L(t);
    ph += dt;
    if (ph >= 1) ph -= Math.floor(ph);
  }
  return out;
}

/** Noise: white (hiss), pink (rush) or brown (rumble), all about as loud. */
function noise(dur, color = 'white', level = 1) {
  const n = N(dur), out = new Float32Array(n), L = fn(level);
  let b0 = 0, b1 = 0, b2 = 0, b3 = 0, b4 = 0, b5 = 0, b6 = 0, br = 0;
  for (let i = 0; i < n; i++) {
    const w = R() * 2 - 1;
    let v;
    if (color === 'pink') {
      b0 = 0.99886 * b0 + w * 0.0555179;
      b1 = 0.99332 * b1 + w * 0.0750759;
      b2 = 0.969 * b2 + w * 0.153852;
      b3 = 0.8665 * b3 + w * 0.3104856;
      b4 = 0.55 * b4 + w * 0.5329522;
      b5 = -0.7616 * b5 - w * 0.016898;
      v = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362) * 0.25;
      b6 = w * 0.115926;
    } else if (color === 'brown') {
      br = (br + 0.02 * w) / 1.02;
      v = br * 5.5;
    } else {
      v = w;
    }
    out[i] = v * L(i / SR);
  }
  return out;
}

/** Values between -1 and 1 that wander smoothly to a new place rate times a second (for wobble and jitter). */
function wander(dur, rate) {
  const n = N(dur), out = new Float32Array(n), step = Math.max(2, Math.round(SR / rate));
  let a = R() * 2 - 1, b = R() * 2 - 1;
  for (let i = 0; i < n; i++) {
    const k = i % step;
    if (k === 0 && i > 0) {
      a = b;
      b = R() * 2 - 1;
    }
    const s = (1 - Math.cos(Math.PI * k / step)) / 2;
    out[i] = a + (b - a) * s;
  }
  return out;
}

// ------------------------------------------------------------------ filters and space

/**
 * A filter that keeps the lows (lp), a band (bp, at full level in the middle), the highs (hp) or cuts a notch.
 * cutoff and q may change over time.
 */
function filter(x, type, cutoff, q = 0.707) {
  const out = new Float32Array(x.length), F = fn(cutoff), Q = fn(q);
  let s1 = 0, s2 = 0, k = 1, a1 = 0, a2 = 0, a3 = 0;
  for (let i = 0; i < x.length; i++) {
    if ((i & 15) === 0) {
      const t = i / SR;
      const f = Math.min(Math.max(F(t), 5), SR * 0.45);
      const g = Math.tan(Math.PI * f / SR);
      k = 1 / Math.max(Q(t), 0.05);
      a1 = 1 / (1 + g * (g + k));
      a2 = g * a1;
      a3 = g * a2;
    }
    const v0 = x[i], v3 = v0 - s2;
    const v1 = a1 * s1 + a2 * v3, v2 = s2 + a2 * s1 + a3 * v3;
    s1 = 2 * v1 - s1;
    s2 = 2 * v2 - s2;
    out[i] = type === 'lp' ? v2 : type === 'bp' ? k * v1 : type === 'hp' ? v0 - k * v1 - v2 : v0 - k * v1;
  }
  return out;
}

const lp = (x, f, q) => filter(x, 'lp', f, q);
const hp = (x, f, q) => filter(x, 'hp', f, q);
const bp = (x, f, q) => filter(x, 'bp', f, q);

const COMBS = [1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617];
const PASSES = [556, 441, 341, 225];

/** A room around the sound (a plain "Freeverb"). wet is how much room; tail is how long the room may ring on. */
function reverb(x, { room = 0.8, damp = 0.35, wet = 0.25, tail = 1.2, pre = 0.012 } = {}) {
  const n = x.length + N(tail), out = new Float32Array(n);
  const combs = COMBS.map(len => ({ buf: new Float32Array(len), p: 0, z: 0 }));
  const passes = PASSES.map(len => ({ buf: new Float32Array(len), p: 0 }));
  const fb = 0.7 + 0.28 * room, d = Math.min(0.95, damp), preN = S(pre);
  for (let i = 0; i < n; i++) {
    const j = i - preN;
    const input = (j >= 0 && j < x.length ? x[j] : 0) * 0.03;
    let acc = 0;
    for (let c = 0; c < 8; c++) {
      const cb = combs[c];
      const y = cb.buf[cb.p];
      cb.z = y * (1 - d) + cb.z * d;
      cb.buf[cb.p] = input + cb.z * fb;
      if (++cb.p === cb.buf.length) cb.p = 0;
      acc += y;
    }
    for (let a = 0; a < 4; a++) {
      const ap = passes[a];
      const b = ap.buf[ap.p];
      ap.buf[ap.p] = acc + b * 0.5;
      if (++ap.p === ap.buf.length) ap.p = 0;
      acc = b - acc;
    }
    out[i] = (i < x.length ? x[i] : 0) + acc * wet * 3;
  }
  return out;
}

/** Echoes every time seconds, each one quieter (feedback) and a little darker. */
function echo(x, time, feedback = 0.35, wet = 0.5, tail = 1) {
  const n = x.length + N(tail), out = new Float32Array(n), d = Math.max(1, S(time)), line = new Float32Array(d);
  let p = 0, z = 0;
  for (let i = 0; i < n; i++) {
    const dry = i < x.length ? x[i] : 0;
    const del = line[p];
    z = del * 0.7 + z * 0.3;
    line[p] = dry + z * feedback;
    if (++p === d) p = 0;
    out[i] = dry + del * wet;
  }
  return out;
}

/** A swirling, metallic "jet" sound (a flanger): the sound mixed with a copy that drifts a few milliseconds behind. */
function flange(x, { base = 0.003, depth = 0.002, rate = 0.8, feedback = 0.5, wet = 0.7 } = {}) {
  const n = x.length, out = new Float32Array(n), size = S(base + depth) + 8, line = new Float32Array(size);
  let w = 0;
  for (let i = 0; i < n; i++) {
    const delay = (base + depth * Math.sin(TAU * rate * i / SR)) * SR;
    let rp = w - delay;
    while (rp < 0) rp += size;
    const j = Math.floor(rp), f = rp - j;
    const y = line[j % size] * (1 - f) + line[(j + 1) % size] * f;
    line[w] = x[i] + y * feedback;
    w = (w + 1) % size;
    out[i] = x[i] + y * wet;
  }
  return out;
}

// ------------------------------------------------------------------ building blocks

/**
 * Something struck that rings: sine partials [ratio to f, level, seconds to fall to 37%, beat], where beat (Hz) adds a
 * twin a little higher so the partial shimmers.
 */
function partials(dur, f, list, attack = 0.001) {
  const n = N(dur), out = new Float32Array(n);
  for (const [ratio, level, tau, beat = 0] of list) {
    const fr = f * ratio;
    if (fr <= 0 || fr >= SR * 0.45) continue;
    const w = TAU * fr / SR, wb = TAU * (fr + beat) / SR, ph = R() * TAU;
    for (let i = 0; i < n; i++) {
      const t = i / SR, e = Math.exp(-t / tau);
      if (e < 2e-4) break;
      const a = (t < attack ? t / attack : 1) * e * level;
      out[i] += a * (beat ? 0.5 * (Math.sin(w * i + ph) + Math.sin(wb * i + ph)) : Math.sin(w * i + ph));
    }
  }
  return out;
}

/** Two-operator FM: a tone at freq, bent by another at freq * ratio, as much as index says. */
function fm(dur, freq, ratio, index, level = 1) {
  const n = N(dur), out = new Float32Array(n), F = fn(freq), I = fn(index), L = fn(level);
  let pc = 0, pm = 0;
  for (let i = 0; i < n; i++) {
    const t = i / SR, f = F(t);
    pm += f * ratio / SR;
    pm -= Math.floor(pm);
    pc += f / SR;
    pc -= Math.floor(pc);
    out[i] = Math.sin(TAU * pc + Math.sin(TAU * pm) * I(t)) * L(t);
  }
  return out;
}

/** One quick "ting" (freq may change over time). */
function ping(freq, tau, level = 1, attack = 0.0005) {
  const F = fn(freq), n = N(tau * 7 + 0.002), out = new Float32Array(n);
  let ph = R();
  for (let i = 0; i < n; i++) {
    const t = i / SR;
    out[i] = Math.sin(TAU * ph) * level * (t < attack ? t / attack : Math.exp(-(t - attack) / tau));
    ph += F(t) / SR;
  }
  return out;
}

/** count little sounds from make(), spread over dur (skew above 1 puts more of them near the start). */
function scatter(dur, count, make, skew = 1) {
  const layers = [];
  for (let k = 0; k < count; k++) layers.push([make(k), dur * Math.pow(R(), skew)]);
  return mix(...layers);
}

const sparkle = (dur, count, lo = 2500, hi = 8000, tau = 0.06, skew = 1) =>
  nz(scatter(dur, count, () => ping(lo * Math.pow(hi / lo, R()), tau * rr(0.5, 1.5), rr(0.3, 1)), skew));

const bubbles = (dur, count, lo = 300, hi = 1400, skew = 1) =>
  nz(scatter(dur, count, () => {
    const f = lo * Math.pow(hi / lo, R()), len = rr(0.012, 0.04);
    return ping(t => f * (1 + 1.2 * t / len), len / 3, rr(0.3, 1));
  }, skew));

/** Little clicks, rate a second (may change over time), kept between lo and hi Hz. */
function crackle(dur, rate, lo = 1500, hi = 7000, level = 1) {
  const out = new Float32Array(N(dur)), Rt = fn(rate), L = fn(level);
  let t = 0;
  for (;;) {
    t += -Math.log(1 - R() * 0.999) / Math.max(1, Rt(t));
    if (t >= dur) break;
    const o = S(t), len = ri(6, 40), a = rr(0.2, 1) * L(t) * (R() < 0.15 ? 1.8 : 1);
    for (let i = 0; i < len && o + i < out.length; i++) out[o + i] += a * (R() * 2 - 1) * Math.exp(-i / (len * 0.3));
  }
  return nz(lp(hp(out, lo), hi));
}

/** Air rushing past: noise in a band that slides from one pitch to another (or follows a function of time). */
function whoosh(dur, from, to, { q = 1.6, peak = 0.45, color = 'pink' } = {}) {
  const f = typeof from === 'function' ? from : t => from * Math.pow(to / from, Math.min(1, t / dur));
  return nz(gain(bp(noise(dur, color), f, q), swell(dur, peak, 1.6, 1.4)));
}

/** A short noise hit that dies away. */
const burst = (dur, color, tau, attack = 0.001) => noise(dur, color, hit(attack, tau));

/** A low thump: a tone falling from f0 to f1. */
const thump = (dur, f0, f1, tau, sweep = 0.05) => osc(dur, t => f1 + (f0 - f1) * Math.exp(-t / sweep), hit(0.002, tau));

/** A struck metal plate, bell or bar: inharmonic partials that each ring a little shorter than the one below. */
const PLATE = [1, 2.32, 4.25, 6.63, 9.38];
const LEVELS = [1, 0.7, 0.5, 0.35, 0.25, 0.2, 0.15];
const metal = (dur, f, ratios, tau) =>
  partials(dur, f, ratios.map((r, i) => [r * (1 + rr(-0.004, 0.004)), LEVELS[i] || 0.15, tau / (1 + i * 0.5), rr(0.5, 3)]));

/** Clicks at rate a second (may change) through a narrow band: wood or rope creaking. */
function creak(dur, rate, f = 650, q = 6) {
  const n = N(dur), out = new Float32Array(n), Rt = fn(rate);
  for (let t = 0; t < dur;) {
    out[Math.min(n - 1, S(t))] += rr(0.5, 1);
    t += rr(0.85, 1.15) / Math.max(5, Rt(t));
  }
  return nz(bp(out, f, q));
}

/** Electricity: a buzzing tone and hiss that keep cutting out, sliding from one pitch to another. */
function zap(dur, from, to, { q = 2.5, chops = 70 } = {}) {
  const n = N(dur), j = wander(dur, 300);
  const F = t => from * Math.pow(to / from, Math.min(1, t / dur));
  const saw = osc(dur, t => F(t) * (1 + 0.2 * j[Math.min(n - 1, Math.round(t * SR))]), 1, 'saw');
  const hiss = noise(dur, 'white');
  const x = new Float32Array(n);
  let on = 1;
  for (let i = 0; i < n; i++) {
    if (R() < chops / SR) on = R() < 0.65 ? 1 : 0.2;
    x[i] = (saw[i] * 0.8 + hiss[i] * 0.4) * on;
  }
  return nz(bp(x, t => F(t) * 3, q));
}

/** Vowels by their three formants (the resonances of a throat). */
const VOWELS = {
  a: [730, 1090, 2440], o: [570, 840, 2410], u: [300, 870, 2240], e: [530, 1840, 2480], i: [270, 2290, 3010],
};
const vowelMorph = (from, to, dur, k = 1) => t => {
  const u = Math.pow(Math.min(1, Math.max(0, t / dur)), k);
  return VOWELS[from].map((f, i) => f + (VOWELS[to][i] - f) * u);
};

/** Shapes a buzz into a vowel (a name from VOWELS or a function of time); scale below 1 makes a bigger throat. */
function formants(x, vowel, scale = 1) {
  const V = typeof vowel === 'function' ? vowel : () => VOWELS[vowel], SC = fn(scale);
  const qs = [7, 9, 11], levels = [1, 0.55, 0.28], out = new Float32Array(x.length);
  for (let k = 0; k < 3; k++) {
    const y = bp(x, t => V(t)[k] * SC(t), qs[k]);
    for (let i = 0; i < x.length; i++) out[i] += y[i] * levels[k];
  }
  return out;
}

/**
 * A creature's voice: a buzzing throat at pitch f0 shaped into a vowel, with growl (a fast flutter, per second), rasp,
 * breath and overdrive. Every one is made here; none is a real animal.
 */
function creature(dur, { f0, vowel = 'a', scale = 1, growl = 0, growlDepth = 0.6, jitter = 0.04, breath = 0.25,
  rasp = 0.3, drive: overdrive = 2 }) {
  const n = N(dur), F0 = fn(f0), jit = wander(dur, 14);
  const at = t => 1 + jitter * jit[Math.min(n - 1, Math.round(t * SR))];
  const throat = osc(dur, t => F0(t) * at(t), 1, 'saw');
  const chest = osc(dur, t => F0(t) * 0.5 * at(t), 1, 'sine');
  const air = noise(dur, 'pink');
  const src = new Float32Array(n);
  for (let i = 0; i < n; i++) {
    src[i] = throat[i] + chest[i] * 0.35 + air[i] * breath + air[i] * Math.max(0, throat[i]) * rasp * 2;
  }
  if (growl) {
    const G = fn(growl);
    let ph = 0;
    for (let i = 0; i < n; i++) {
      ph += G(i / SR) / SR;
      src[i] *= 1 - growlDepth * 0.5 * (1 + Math.sin(TAU * ph));
    }
  }
  const y = mix([formants(src, vowel, scale), 0, 1], [lp(src, 380), 0, 0.35]);
  return drive(y, overdrive);
}

/** Many voices singing a vowel together on these notes (each note sung by three slightly different voices). */
function choir(dur, freqs, { vowel = 'a', scale = 1, attack = 0.5, release = 1, breath = 0.08, vib = 0.005 } = {}) {
  const n = N(dur), src = new Float32Array(n);
  for (const f of freqs) {
    for (const det of [-0.007, 0, 0.006]) {
      const s = osc(dur, f * (1 + det), 1, 'saw', { vib: [rr(4.2, 5.8), vib], phase: R() });
      for (let i = 0; i < n; i++) src[i] += s[i];
    }
  }
  const air = noise(dur, 'pink');
  for (let i = 0; i < n; i++) src[i] += air[i] * breath * freqs.length;
  return nz(gain(formants(src, vowel, scale), t => Math.min(1, t / attack) * Math.min(1, Math.max(0, (dur - t) / release))));
}

/** A low, warm hum (two saws a hair apart and a sub tone) through a filter that may open or close over time. */
function hum(dur, freq, cutoff, q = 2) {
  const F = fn(freq);
  return nz(lp(mix(
    [osc(dur, F, 1, 'saw'), 0, 0.5],
    [osc(dur, t => F(t) * 1.006, 1, 'saw', { phase: 0.3 }), 0, 0.4],
    [osc(dur, t => F(t) * 0.5, 1, 'sine'), 0, 0.5],
  ), cutoff, q));
}

/** A brass-like note: bright as it starts, then mellower. */
function brass(dur, f, level = 1) {
  const x = mix(
    [osc(dur, f, 1, 'saw', { vib: [5.2, 0.003], phase: R() }), 0, 0.55],
    [osc(dur, f * 1.004, 1, 'saw', { phase: R() }), 0, 0.45],
    [osc(dur, f * 0.5, 1, 'sine'), 0, 0.25]);
  const y = lp(x, t => f * (1.2 + 4.5 * Math.min(1, t / 0.05) * (0.45 + 0.55 * Math.exp(-t / 0.35))), 1.1);
  return gain(y, t => level * Math.min(1, t / 0.03) * Math.min(1, Math.max(0, (dur - t) / 0.12)));
}

function explosion(dur, { size = 1, bright = 1, debris = 1 } = {}) {
  const crack = nz(hp(burst(0.08, 'white', 0.012), 600));
  const body = nz(lp(noise(dur, 'white', hit(0.003, 0.3 * size)), t => 140 + 5200 * bright * Math.exp(-t / (0.08 * size)), 0.8));
  const rumble = nz(lp(noise(dur, 'brown', hit(0.015, 0.55 * size)), 230, 0.7));
  const sub = thump(dur, 95, 30, 0.45 * size, 0.1);
  const bits = crackle(dur * 0.8, t => 110 * debris * Math.exp(-t / 0.4), 700, 5000, t => Math.exp(-t / 0.5));
  const x = mix([crack, 0, 0.5], [body, 0, 1], [rumble, 0, 0.9], [sub, 0, 0.8], [bits, 0.03, 0.25]);
  return reverb(drive(x, 2.2), { room: 0.85, damp: 0.5, wet: 0.2, tail: 1.0 });
}

function thunder(dur, { crack = 1, roll = 1 } = {}) {
  const c = nz(hp(burst(0.25, 'white', 0.05), 1200));
  const bumps = [];
  for (let k = 0, count = ri(4, 6); k < count; k++) bumps.push([rr(0.05, dur * 0.55), rr(0.15, 0.5), rr(0.4, 1)]);
  const E = t => {
    let s = 0.2 * Math.exp(-t / (dur * 0.35));
    for (const [at, tau, a] of bumps) if (t >= at) s += a * Math.exp(-(t - at) / tau) * Math.min(1, (t - at) / 0.04);
    return s;
  };
  const rumble = nz(lp(noise(dur, 'brown', E), t => 180 + 500 * Math.exp(-t / 0.5), 0.7));
  const mid = nz(lp(noise(dur, 'pink', E), 900));
  const x = mix([c, 0, 0.6 * crack], [rumble, 0, 1 * roll], [mid, 0, 0.35]);
  return reverb(drive(x, 1.8), { room: 0.9, damp: 0.6, wet: 0.3, tail: 1.5 });
}

function lightningCrack(dur) {
  return reverb(drive(mix(
    [nz(hp(burst(0.18, 'white', 0.03), 1800)), 0, 1],
    [gain(zap(0.12, 2500, 1800, { q: 1.2, chops: 300 }), hit(0.001, 0.04)), 0, 0.6],
    [crackle(dur * 0.7, t => 300 * Math.exp(-t / 0.25), 2000, 9000, t => Math.exp(-t / 0.3)), 0.02, 0.5],
    [thump(0.6, 95, 38, 0.2, 0.04), 0, 0.7],
  ), 2), { room: 0.8, wet: 0.22, tail: 0.8 });
}

function heartbeat() {
  const beat = (f, level) => mix([thump(0.32, f * 1.7, f, 0.075, 0.02), 0, level], [nz(lp(burst(0.1, 'brown', 0.03), 180)), 0, 0.4 * level]);
  return lp(mix([beat(50, 1), 0], [beat(44, 0.72), 0.19]), 260);
}

function splash(dur, size = 1) {
  return reverb(mix(
    [nz(bp(noise(dur, 'white', hit(0.004, 0.18 * size)), t => 2200 - 1400 * Math.min(1, t / 0.3), 0.7)), 0, 1],
    [nz(lp(noise(dur, 'brown', hit(0.003, 0.08 * size)), 500)), 0, 0.6 * size],
    [bubbles(dur * 0.8, Math.round(26 * size), 350, 1600, 1.4), 0.04, 0.45],
    [nz(hp(noise(dur * 0.6, 'white', hit(0.005, 0.1)), 5000)), 0.02, 0.25],
  ), { room: 0.5, wet: 0.15, tail: 0.4 });
}

// ================================================================== the sounds

/** Every sound: its name (the Minecraft sound whose job it does), settings and how to make it. */
const SOUNDS = {};

/**
 * opts: variants (how many takes; the game picks one at random each time), peak (how loud its loudest moment is,
 * up to 1), stream (long sounds the game plays while loading).
 */
function def(key, opts, make) {
  SOUNDS[key] = { opts, make };
}

// ------------------------------------------------ notes: they keep Minecraft's tuning, so the plugin's tunes stay in key

def('block.note_block.bass', { peak: 0.9 }, () => {
  const f = note('F#2');
  return drive(mix(
    [osc(1.0, f, hit(0.004, 0.3)), 0, 1],
    [osc(1.0, f * 2, hit(0.003, 0.12)), 0, 0.4],
    [osc(1.0, f * 3, hit(0.002, 0.05)), 0, 0.15],
    [fm(0.1, f * 4, 1, env([[0, 3], [0.05, 0]]), hit(0.001, 0.02)), 0, 0.2],
  ), 1.5);
});

def('block.note_block.bell', { peak: 0.8 }, () => {
  const f = note('F#6');
  const body = partials(2.0, f, [[1, 1, 0.9], [2.01, 0.3, 0.45], [3.0, 0.22, 0.3, 1.5], [4.16, 0.12, 0.15], [5.43, 0.07, 0.08]]);
  const strike = fm(0.08, f, 3.5, env([[0, 3], [0.05, 0]]), hit(0.0005, 0.015));
  return reverb(mix([body, 0, 1], [strike, 0, 0.25]), { room: 0.6, wet: 0.16, tail: 0.6 });
});

def('block.note_block.chime', { peak: 0.8 }, () => {
  const f = note('F#6');
  const body = partials(2.4, f, [[1, 1, 1.3, 0.8], [2.756, 0.32, 0.4], [5.404, 0.16, 0.16], [8.933, 0.06, 0.07]]);
  const air = nz(hp(burst(0.05, 'white', 0.006), 6000));
  return reverb(mix([body, 0, 1], [air, 0, 0.08]), { room: 0.75, wet: 0.22, tail: 1 });
});

def('block.note_block.pling', { peak: 0.85 }, () => {
  const f = note('F#4');
  const tine = fm(1.4, f, 1, env([[0, 2.4], [0.3, 0.5, 0.5], [1.4, 0.15]]), hit(0.002, 0.42));
  const ting = osc(0.3, f * 7, hit(0.0008, 0.035));
  const sub = osc(1.4, f, hit(0.004, 0.6));
  return reverb(mix([tine, 0, 0.75], [ting, 0, 0.1], [sub, 0, 0.35]), { room: 0.5, wet: 0.12, tail: 0.5 });
});

def('block.note_block.bit', { peak: 0.6 }, () => {
  const f = note('F#4');
  return lp(osc(0.45, t => (t < 0.015 ? f * 2 : f), hit(0.002, 0.14), 'pulse', { duty: 0.25 }), 7000);
});

def('block.note_block.hat', { variants: 2, peak: 0.6 }, () => {
  const d = 0.1;
  const ring = mix(...[205.3, 304.4, 369.6, 522.7, 540, 800].map(f => [osc(d, f * 2.2, 1, 'square', { phase: R() }), 0, 0.17]));
  const x = mix([ring, 0, 0.7], [noise(d), 0, 0.45]);
  return gain(hp(bp(x, 6500, 0.9), 3500), hit(0.0005, 0.018));
});

def('block.note_block.basedrum', { peak: 0.9 }, () => drive(mix(
  [thump(0.45, 160, 48, 0.15, 0.03), 0, 1],
  [nz(hp(burst(0.02, 'white', 0.003), 1800)), 0, 0.25],
), 1.8));

// ------------------------------------------------ menus

def('ui.button.click', { peak: 0.55 }, () => mix(
  [nz(bp(burst(0.03, 'white', 0.003), 3000, 1.3)), 0, 0.9],
  [osc(0.05, t => 1900 - 9000 * t, hit(0.0005, 0.01)), 0, 0.35],
  [nz(bp(burst(0.03, 'white', 0.002), 4500, 1.6)), 0.042, 0.4],
));

def('ui.toast.challenge_complete', { peak: 0.85 }, () => {
  const st = s => note('D4') * Math.pow(2, s / 12);
  const layers = [[0, 0.0, 0.16], [7, 0.14, 0.16], [12, 0.28, 0.16], [16, 0.42, 0.3]].map(([s, at, d]) => [brass(d, st(s)), at, 0.8]);
  for (const s of [0, 4, 7, 12, 16]) layers.push([brass(1.7, st(s), 0.55), 0.62, 1]);
  layers.push([sparkle(1.4, 22, 2500, 7500, 0.08), 0.62, 0.3]);
  layers.push([partials(1.8, st(24), [[1, 1, 0.8], [2.0, 0.3, 0.4], [3.0, 0.15, 0.2]]), 0.62, 0.35]);
  return reverb(mix(...layers), { room: 0.8, wet: 0.25, tail: 1.2 });
});

// ------------------------------------------------ rewards and magic

def('entity.player.levelup', { peak: 0.8 }, () => {
  const layers = ['D6', 'F#6', 'A6', 'D7'].map((n, k) =>
    [fm(0.9, note(n), 2, env([[0, 1.6], [0.2, 0.2]]), hit(0.002, 0.25)), k * 0.055, 0.7 - k * 0.08]);
  layers.push([sparkle(1.0, 10, 3000, 8000, 0.07, 1.4), 0.15, 0.3]);
  layers.push([whoosh(0.35, 1200, 6000, { q: 1.2, peak: 0.8 }), 0, 0.2]);
  return reverb(mix(...layers), { room: 0.7, wet: 0.2, tail: 0.8 });
});

def('entity.experience_orb.pickup', { peak: 0.6 }, () => {
  const f = note('C7');
  return mix([osc(0.25, t => f * (1 + 0.04 * Math.min(1, t / 0.03)), hit(0.001, 0.05)), 0, 1], [osc(0.25, f * 2.5, hit(0.001, 0.02)), 0, 0.25]);
});

def('entity.illusioner.cast_spell', { peak: 0.8 }, () => {
  const rise = nz(gain(bp(noise(0.55, 'pink'), t => 400 * Math.pow(12, t / 0.55), 2.2), swell(0.55, 0.85, 2.2, 1)));
  const chord = ['E6', 'B6', 'G#6'].map((n, k) =>
    [partials(1.2, note(n), [[1, 1, 0.5], [2.756, 0.3, 0.15], [5.404, 0.1, 0.06]]), 0.42 + k * 0.03, 0.45]);
  return reverb(mix([rise, 0, 0.7], ...chord, [sparkle(0.9, 16, 3000, 9000, 0.05, 1.3), 0.42, 0.35]),
    { room: 0.8, wet: 0.3, tail: 1 });
});

def('entity.evoker.cast_spell', { peak: 0.8 }, () => {
  const d = 1.1;
  const voice = gain(creature(d, { f0: glide(110, 165, 0.9), vowel: vowelMorph('o', 'a', 0.8), scale: 0.9, jitter: 0.01,
    breath: 0.4, rasp: 0.1, drive: 1.3 }), swell(d, 0.6, 1.5, 1.5));
  const air = nz(gain(bp(noise(d, 'pink'), glide(600, 3000, 1.0), 3), swell(d, 0.7, 2, 1)));
  return reverb(mix([voice, 0, 0.7], [air, 0, 0.45], [sparkle(0.6, 8, 2000, 5000, 0.08), 0.5, 0.25]),
    { room: 0.8, wet: 0.3, tail: 0.8 });
});

def('entity.evoker.prepare_attack', { peak: 0.8 }, () => {
  const d = 1.4;
  const tones = [0, 0.03, 0.061].map(det => [osc(d, t => 220 * Math.pow(2, 1.2 * t / d) * (1 + det), 1, 'saw'), 0, 0.35]);
  const x = tremolo(lp(mix(...tones), glide(500, 5000, d), 2), t => 6 + 14 * t / d, 0.7);
  return reverb(gain(x, swell(d, 0.85, 1.5, 0.6)), { room: 0.6, wet: 0.2, tail: 0.6 });
});

def('entity.illusioner.mirror_move', { peak: 0.75 }, () => {
  const d = 0.8;
  const tones = mix(...[1046.5, 1318.5, 1568, 2093].map((f, k) => [osc(d, f * (1 + 0.004 * k)), 0, 0.25]));
  const shimmer = gain(tremolo(tones, 22, 0.8), swell(d, 0.2, 1, 2));
  return reverb(flange(mix([shimmer, 0, 0.5], [whoosh(d, 3500, 900, { q: 1.4, peak: 0.25 }), 0, 0.7]), { rate: 1.5 }),
    { room: 0.7, wet: 0.25, tail: 0.6 });
});

def('block.enchantment_table.use', { peak: 0.7 }, () => {
  const d = 1.5;
  const glow = gain(mix(...['A5', 'E6', 'C#7'].map(n => [osc(d, note(n), 1, 'sine', { vib: [4, 0.003] }), 0, 0.25])), swell(d, 0.3, 1.5, 1.5));
  return reverb(mix([glow, 0, 0.5], [sparkle(d * 0.85, 28, 2200, 7000, 0.07), 0, 0.6]), { room: 0.8, wet: 0.3, tail: 0.8 });
});

def('entity.vex.charge', { peak: 0.7 }, () => {
  const d = 0.9;
  const whine = osc(d, glide(900, 1600, d * 0.8), swell(d, 0.6, 1.2, 1.5), 'sine', { vib: [7, 0.02] });
  const twin = osc(d, glide(1800, 3200, d * 0.8), swell(d, 0.6, 1.2, 1.5), 'sine', { vib: [7.3, 0.02] });
  const breath = nz(gain(bp(noise(d, 'pink'), glide(1500, 3500, d), 2), swell(d, 0.6, 1.5, 1.5)));
  return reverb(mix([whine, 0, 0.6], [twin, 0, 0.15], [breath, 0, 0.5]), { room: 0.6, wet: 0.25, tail: 0.5 });
});

def('item.totem.use', { peak: 0.9 }, () => {
  const d = 2.6;
  const suck = nz(reverse(reverb(mix(...['C5', 'E5', 'G5'].map(n => [partials(0.12, note(n), [[1, 1, 0.05], [2, 0.3, 0.03]]), 0, 0.5])),
    { room: 0.8, wet: 1, tail: 0.18 })));
  const at = suck.length / SR - 0.03;
  const bells = mix(...['C6', 'E6', 'G6', 'C7'].map((n, k) =>
    [partials(2.0, note(n), [[1, 1, 0.9, 1], [2.756, 0.25, 0.25], [5.404, 0.08, 0.1]]), k * 0.04, 0.5]));
  const voices = choir(d - at, [note('C4'), note('E4'), note('G4'), note('C5')], { vowel: 'a', attack: 0.1, release: 1.2 });
  return reverb(mix([suck, 0, 0.5], [bells, at, 0.7], [voices, at, 0.4], [sparkle(1.6, 26, 2500, 9000, 0.08, 1.3), at, 0.4],
    [whoosh(0.8, 500, 5000, { q: 1, peak: 0.3 }), at, 0.35]), { room: 0.85, wet: 0.3, tail: 1.2 });
});

// ------------------------------------------------ power: coming on, going off, chosen

def('block.beacon.activate', { peak: 0.8 }, () => {
  const d = 2.2;
  const body = gain(hum(d, glide(98, 196, 1.6, 0.8), glide(250, 3200, 1.6), 3), env([[0, 0], [0.12, 1], [1.7, 0.8], [d, 0]]));
  const shineLevel = env([[0, 0], [0.8, 0.4], [1.6, 1], [d, 0]]);
  const shine = osc(d, glide(392, 784, 1.6, 0.8), t => shineLevel(t) * (0.6 + 0.4 * Math.sin(TAU * 9 * t)));
  return reverb(mix([body, 0, 1], [shine, 0, 0.25], [sparkle(0.8, 10, 3000, 8000, 0.08), 1.3, 0.25]),
    { room: 0.75, wet: 0.22, tail: 0.8 });
});

def('block.beacon.deactivate', { peak: 0.8 }, () => {
  const d = 1.9;
  const body = gain(hum(d, glide(196, 70, 1.6, 1.2), glide(3000, 180, 1.7), 3), env([[0, 0], [0.03, 1], [1.2, 0.6], [d, 0]]));
  const fall = osc(d, glide(784, 200, 1.2), hit(0.01, 0.35));
  return reverb(mix([body, 0, 1], [fall, 0, 0.2]), { room: 0.7, wet: 0.2, tail: 0.6 });
});

def('block.beacon.power_select', { peak: 0.8 }, () => {
  const d = 1.5;
  const a = fm(d, note('E5'), 2, env([[0, 2], [0.4, 0.3]]), hit(0.003, 0.5));
  const b = fm(d, note('B5'), 2, env([[0, 2], [0.4, 0.3]]), hit(0.003, 0.6));
  const bed = gain(hum(d, 82.4, 700, 1.5), swell(d, 0.25, 1, 1.5));
  return reverb(mix([a, 0, 0.6], [b, 0.11, 0.6], [bed, 0, 0.45]), { room: 0.75, wet: 0.25, tail: 0.8 });
});

def('block.beacon.ambient', { peak: 0.6 }, () => {
  const d = 3.2;
  const drone = nz(lp(mix([osc(d, 82.4, 1, 'saw'), 0, 0.5], [osc(d, 82.9, 1, 'saw', { phase: 0.5 }), 0, 0.5],
    [osc(d, 41.2), 0, 0.6]), t => 380 + 120 * Math.sin(TAU * 0.6 * t), 1.5));
  const high = tremolo(osc(d, 659.3), 3, 0.6);
  return gain(mix([drone, 0, 1], [high, 0, 0.12]), env([[0, 0], [0.5, 1], [d - 0.8, 1], [d, 0]]));
});

def('block.conduit.activate', { peak: 0.8 }, () => {
  const d = 2.3;
  const deep = osc(d, glide(55, 110, 1.6), env([[0, 0], [0.3, 1], [1.6, 0.8], [d, 0]]));
  const ring = partials(1.4, note('A5'), [[1, 1, 0.6], [2.0, 0.4, 0.4], [3.01, 0.2, 0.2]]);
  return reverb(mix([deep, 0, 0.9], [nz(lp(bubbles(1.7, 40, 250, 1100), 3000)), 0.1, 0.35], [ring, 1.0, 0.5],
    [whoosh(1.2, 300, 2500, { q: 1.5, peak: 0.8 }), 0, 0.35]), { room: 0.85, wet: 0.3, tail: 1 });
});

def('block.conduit.deactivate', { peak: 0.8 }, () => {
  const d = 2.0;
  const deep = osc(d, glide(110, 50, 1.6), env([[0, 0], [0.05, 1], [d, 0, 0.7]]));
  return reverb(mix([deep, 0, 0.9], [nz(lp(bubbles(1.2, 25, 200, 700), 2000)), 0, 0.3],
    [whoosh(1.2, 2200, 250, { q: 1.5, peak: 0.2 }), 0, 0.35]), { room: 0.85, wet: 0.3, tail: 0.8 });
});

def('block.respawn_anchor.charge', { peak: 0.85 }, () => mix(
  [drive(thump(0.5, 140, 50, 0.14, 0.03), 1.6), 0, 0.9],
  [gain(zap(0.55, 180, 1100), swell(0.55, 0.7, 1.2, 1)), 0.02, 0.5],
  [sparkle(0.4, 8, 3000, 8000, 0.05), 0.35, 0.3],
));

def('block.respawn_anchor.deplete', { peak: 0.85 }, () => reverb(mix(
  [osc(1.1, glide(600, 70, 0.9), hit(0.005, 0.35), 'tri'), 0, 0.6],
  [nz(lp(noise(1.1, 'pink', hit(0.005, 0.3)), glide(5000, 200, 0.9), 1.5)), 0, 0.6],
  [thump(0.4, 110, 45, 0.12), 0, 0.5],
), { room: 0.7, wet: 0.2, tail: 0.5 }));

def('block.end_portal_frame.fill', { peak: 0.8 }, () => reverb(mix(
  [nz(hp(burst(0.03, 'white', 0.004), 2500)), 0, 0.4],
  [thump(0.3, 220, 110, 0.06), 0, 0.5],
  [fm(1.1, note('C5'), 1.5, env([[0, 2.5], [0.3, 0.4]]), hit(0.003, 0.35)), 0.01, 0.55],
  [partials(1.0, note('C6'), [[1, 1, 0.3], [2.76, 0.3, 0.1]]), 0.01, 0.25],
), { room: 0.7, wet: 0.22, tail: 0.6 }));

def('block.end_portal.spawn', { peak: 0.9 }, () => {
  const d = 4.5;
  const boom = drive(mix([thump(2.0, 85, 28, 0.9, 0.15), 0, 1], [nz(lp(noise(2.5, 'brown', hit(0.01, 0.8)), 260)), 0, 0.9]), 1.8);
  const voices = choir(d - 0.3, [note('A2'), note('E3'), note('B3'), note('E4')], { vowel: 'a', attack: 1.2, release: 1.8 });
  const rise = nz(gain(bp(noise(2.0, 'pink'), glide(300, 4000, 2.0), 2), swell(2.0, 0.85, 2, 1)));
  return reverb(mix([boom, 0, 1], [voices, 0.2, 0.5], [rise, 0.3, 0.3], [sparkle(2.2, 30, 2500, 8000, 0.09), 1.6, 0.3]),
    { room: 0.92, damp: 0.45, wet: 0.3, tail: 2 });
});

def('block.lodestone.place', { peak: 0.85 }, () => reverb(mix(
  [thump(0.4, 160, 60, 0.1), 0, 0.9],
  [nz(lp(burst(0.15, 'white', 0.03), 1500)), 0, 0.4],
  [metal(0.8, 310, PLATE, 0.35), 0, 0.35],
  [fm(0.4, 2800, 1.41, env([[0, 2], [0.2, 0]]), hit(0.002, 0.06)), 0.01, 0.15],
), { room: 0.6, wet: 0.18, tail: 0.5 }));

// ------------------------------------------------ crystal and glass

const CRYSTAL = [2093, 2349.3, 2637, 3136, 3520, 3951];

def('block.amethyst_block.chime', { variants: 3, peak: 0.7 }, () => {
  const layers = [];
  for (let k = 0, count = ri(2, 3); k < count; k++) {
    layers.push([partials(1.2, pick(CRYSTAL), [[1, 1, 0.45, 1.2], [2.0, 0.25, 0.2], [2.756, 0.15, 0.12]]), k * rr(0.04, 0.08), rr(0.5, 1)]);
  }
  return reverb(mix(...layers), { room: 0.7, wet: 0.25, tail: 0.7 });
});

def('block.amethyst_block.resonate', { peak: 0.7 }, () => {
  const tone = partials(2.0, 880, [[1, 1, 0.9, 1.5], [2.0, 0.4, 0.6, 2.2], [3.0, 0.2, 0.4], [4.2, 0.1, 0.2]], 0.04);
  return reverb(mix([tone, 0, 1], [sparkle(0.6, 5, 3500, 7000, 0.1), 0.05, 0.2]), { room: 0.8, wet: 0.3, tail: 1 });
});

def('block.amethyst_cluster.break', { peak: 0.8 }, () => reverb(mix(
  [nz(hp(burst(0.12, 'white', 0.02), 3500)), 0, 0.5],
  [sparkle(0.25, 18, 3000, 9500, 0.035, 2), 0, 0.8],
  [partials(0.8, 2637, [[1, 1, 0.25], [2.756, 0.4, 0.1]]), 0, 0.3],
), { room: 0.6, wet: 0.2, tail: 0.5 }));

def('block.amethyst_cluster.place', { peak: 0.7 }, () => reverb(mix(
  [nz(hp(burst(0.02, 'white', 0.003), 4000)), 0, 0.35],
  [partials(0.6, 3520, [[1, 1, 0.12], [2.0, 0.3, 0.06], [2.756, 0.2, 0.05]]), 0, 0.8],
), { room: 0.5, wet: 0.15, tail: 0.4 }));

def('block.glass.break', { variants: 2, peak: 0.85 }, () => reverb(mix(
  [nz(hp(burst(0.15, 'white', 0.025), 2000)), 0, 0.6],
  [nz(lp(burst(0.06, 'white', 0.01), 900)), 0, 0.35],
  [sparkle(0.35, 30, 2500, 9500, 0.03, 2.2), 0, 0.8],
  [sparkle(0.5, 10, 1500, 4000, 0.05, 1.5), 0.05, 0.35],
), { room: 0.55, wet: 0.15, tail: 0.4 }));

def('entity.item.break', { variants: 2, peak: 0.8 }, () => mix(
  [nz(bp(burst(0.04, 'white', 0.006), 2600, 1.2)), 0, 0.9],
  [osc(0.08, glide(1000, 280, 0.05), hit(0.001, 0.02), 'tri'), 0, 0.5],
  [crackle(0.2, 120, 1500, 6000, t => Math.exp(-t / 0.06)), 0.01, 0.35],
));

def('entity.splash_potion.break', { peak: 0.85 }, () => reverb(mix(
  [sparkle(0.25, 14, 2200, 7000, 0.035, 2), 0, 0.6],
  [nz(hp(burst(0.08, 'white', 0.015), 2500)), 0, 0.35],
  [nz(bp(noise(0.6, 'white', hit(0.01, 0.15)), glide(2000, 700, 0.4), 0.9)), 0.02, 0.6],
  [bubbles(0.6, 14, 400, 1600, 1.3), 0.05, 0.35],
), { room: 0.5, wet: 0.15, tail: 0.4 }));

def('entity.player.hurt_freeze', { peak: 0.8 }, () => reverb(mix(
  [sparkle(0.3, 26, 3000, 9000, 0.012, 2), 0, 0.8],
  [crackle(0.35, t => 600 * Math.exp(-t / 0.1), 3000, 9000), 0, 0.45],
  [nz(hp(noise(0.6, 'white', swell(0.6, 0.15, 1, 2)), 4000)), 0, 0.2],
  [partials(0.8, note('D7'), [[1, 1, 0.25, 4], [2.756, 0.25, 0.1]]), 0.02, 0.25],
), { room: 0.6, wet: 0.2, tail: 0.5 }));

// ------------------------------------------------ blasts and booms

def('entity.generic.explode', { variants: 3, peak: 0.95 }, () => explosion(2.2, { size: rr(0.9, 1.15), bright: rr(0.8, 1.1) }));

def('entity.dragon_fireball.explode', { peak: 0.95 }, () => mix(
  [explosion(1.8, { size: 0.8, bright: 1.2, debris: 0.5 }), 0, 0.9],
  [nz(gain(bp(noise(1.6, 'pink'), t => 300 + 2500 * Math.exp(-t / 0.4), 1.4), hit(0.02, 0.5))), 0, 0.5],
  [sparkle(1.0, 18, 2500, 8000, 0.07, 1.3), 0.05, 0.3],
  [partials(1.6, note('D5'), [[1, 1, 0.6], [1.5, 0.6, 0.5], [2.0, 0.4, 0.4]], 0.05), 0.02, 0.15],
));

def('entity.firework_rocket.blast', { peak: 0.9 }, () => echo(mix(
  [nz(bp(burst(0.12, 'white', 0.018), 1400, 0.5)), 0, 1],
  [thump(0.3, 140, 55, 0.07), 0, 0.6],
), 0.19, 0.3, 0.35, 0.8));

def('entity.firework_rocket.large_blast', { peak: 0.95 }, () => reverb(echo(drive(mix(
  [nz(bp(burst(0.2, 'white', 0.035), 900, 0.5)), 0, 1],
  [thump(0.6, 110, 38, 0.2, 0.05), 0, 0.9],
  [nz(lp(noise(0.8, 'brown', hit(0.005, 0.2)), 400)), 0, 0.5],
), 1.6), 0.24, 0.35, 0.4, 1.2), { room: 0.8, wet: 0.2, tail: 0.8 }));

def('entity.firework_rocket.launch', { peak: 0.75 }, () => {
  const d = 1.0;
  return mix(
    [nz(gain(bp(noise(d), glide(600, 3800, d * 0.9), 3.5), swell(d, 0.55, 1.2, 1.5))), 0, 0.8],
    [osc(d, glide(1300, 2700, d * 0.9), swell(d, 0.5, 1.5, 2), 'sine', { vib: [11, 0.01] }), 0, 0.18],
    [nz(hp(burst(0.05, 'white', 0.008), 1500)), 0, 0.3],
  );
});

def('entity.firework_rocket.twinkle', { peak: 0.7 }, () => reverb(mix(
  [crackle(1.6, t => 260 * Math.exp(-t / 0.7), 2500, 9000, t => Math.exp(-t / 0.8)), 0, 1],
  [sparkle(1.5, 18, 3500, 9000, 0.03), 0, 0.35],
), { room: 0.7, wet: 0.2, tail: 0.6 }));

def('entity.wither.break_block', { peak: 0.95 }, () => reverb(drive(mix(
  [nz(lp(burst(0.5, 'white', 0.09), 3200)), 0, 1],
  [thump(0.8, 120, 40, 0.25, 0.04), 0, 1],
  [crackle(1.0, t => 400 * Math.exp(-t / 0.25), 400, 4000, t => Math.exp(-t / 0.35)), 0.02, 0.6],
  [nz(lp(noise(1.0, 'brown', hit(0.01, 0.35)), 300)), 0, 0.7],
), 2.2), { room: 0.75, wet: 0.2, tail: 0.6 }));

def('entity.warden.sonic_boom', { peak: 0.95 }, () => {
  const d = 2.0;
  const ringdown = fm(d, glide(320, 60, 0.6), 1.41, env([[0, 6], [0.5, 1]]), hit(0.003, 0.45));
  const shock = drive(mix(
    [thump(1.4, 110, 30, 0.5, 0.06), 0, 1],
    [nz(lp(noise(1.2, 'white', hit(0.002, 0.15)), t => 200 + 6000 * Math.exp(-t / 0.05), 0.8)), 0, 0.8],
  ), 2.5);
  return reverb(mix([shock, 0, 1], [ringdown, 0, 0.45], [whoosh(0.6, 5000, 300, { q: 0.8, peak: 0.05 }), 0, 0.35]),
    { room: 0.9, wet: 0.28, tail: 1.4 });
});

def('entity.lightning_bolt.impact', { variants: 2, peak: 0.95 }, () => lightningCrack(1.2));

def('entity.lightning_bolt.thunder', { variants: 2, peak: 0.95 }, () => thunder(rr(3.6, 4.2)));

def('item.trident.thunder', { peak: 0.95 }, () => mix(
  [lightningCrack(1.0), 0, 0.9],
  [thunder(3.0, { crack: 0.5 }), 0.05, 0.8],
));

// ------------------------------------------------ fire, ice, water, slime

def('entity.blaze.shoot', { variants: 2, peak: 0.85 }, () => {
  const d = 0.7;
  const f = t => (t < 0.08 ? 400 * Math.pow(4.5, t / 0.08) : 1800 * Math.pow(0.45, (t - 0.08) / (d - 0.08)));
  return mix(
    [nz(gain(bp(noise(d, 'pink'), f, 1.2), hit(0.01, 0.2))), 0, 1],
    [nz(lp(noise(d, 'brown', hit(0.01, 0.18)), 300)), 0, 0.5],
    [crackle(d, t => 160 * Math.exp(-t / 0.25), 1200, 6000, t => Math.exp(-t / 0.25)), 0, 0.3],
  );
});

def('item.firecharge.use', { peak: 0.85 }, () => {
  const d = 0.8;
  return mix(
    [nz(lp(noise(d, 'pink', env([[0, 0], [0.12, 1, 1.6], [d, 0, 0.5]])), glide(200, 2600, 0.15), 0.8)), 0, 1],
    [crackle(d, t => 200 * Math.exp(-t / 0.3), 1500, 7000, t => Math.exp(-t / 0.3)), 0.05, 0.3],
    [thump(0.3, 110, 55, 0.1), 0.08, 0.4],
  );
});

def('block.fire.extinguish', { variants: 2, peak: 0.7 }, () => {
  const d = 0.9;
  return mix(
    [nz(hp(noise(d, 'white', hit(0.01, 0.22)), glide(2500, 5000, 0.4))), 0, 0.8],
    [nz(bp(noise(d, 'white', hit(0.02, 0.3)), 6500, 1.5)), 0, 0.3],
    [crackle(0.4, 140, 1500, 6000, t => Math.exp(-t / 0.12)), 0, 0.25],
  );
});

def('entity.player.splash', { variants: 2, peak: 0.85 }, () => splash(1.0, 1));

def('entity.generic.splash', { variants: 2, peak: 0.8 }, () => splash(0.7, 0.6));

def('entity.dolphin.play', { peak: 0.75 }, () => {
  const layers = [];
  for (let k = 0; k < 3; k++) {
    const f0 = rr(1500, 2200), len = rr(0.08, 0.14);
    layers.push([fm(len, glide(f0, f0 * rr(1.4, 1.9), len), 0.5, 1.2, swell(len, 0.3, 1, 1.5)), k * rr(0.12, 0.17), rr(0.6, 1)]);
  }
  layers.push([crackle(0.3, 60, 2000, 7000), 0.3, 0.25]);
  return reverb(mix(...layers), { room: 0.5, wet: 0.2, tail: 0.4 });
});

def('entity.puffer_fish.blow_up', { peak: 0.8 }, () => mix(
  [osc(0.55, t => (150 + 320 * Math.pow(Math.min(1, t / 0.5), 0.7)) * (1 + 0.05 * Math.sin(TAU * 14 * t)), swell(0.55, 0.8, 1, 1), 'tri'), 0, 0.7],
  [nz(lp(noise(0.55, 'pink', swell(0.55, 0.8, 1, 2)), 900)), 0, 0.35],
  [bubbles(0.5, 8, 300, 900), 0, 0.3],
));

def('entity.guardian.attack', { peak: 0.75 }, () => {
  const d = 1.6;
  const beam = nz(bp(osc(d, glide(180, 800, d, 0.9), 1, 'saw'), glide(500, 3500, d), 4));
  const whine = osc(d, glide(1200, 2600, d));
  return reverb(gain(mix([tremolo(beam, t => 8 + 30 * t / d, 0.5), 0, 0.8], [whine, 0, 0.15]),
    env([[0, 0], [0.1, 0.4], [d - 0.15, 1, 1.5], [d, 0]])), { room: 0.6, wet: 0.2, tail: 0.5 });
});

def('entity.elder_guardian.curse', { peak: 0.8 }, () => {
  const d = 1.7;
  const cluster = mix(...[440, 466.2, 622.3, 659.3].map(f => [osc(d, f, 1, 'sine', { vib: [5, 0.01] }), 0, 0.3]));
  const suck = nz(reverse(reverb(nz(hp(burst(0.3, 'white', 0.08), 1500)), { room: 0.8, wet: 1, tail: 0.6 })));
  return reverb(mix([gain(tremolo(cluster, 6, 0.5), swell(d, 0.4, 1.5, 1.5)), 0, 0.8], [suck, 0, 0.35]),
    { room: 0.8, wet: 0.3, tail: 0.8 });
});

def('entity.elder_guardian.ambient', { peak: 0.75 }, () => {
  const d = 2.2;
  return reverb(gain(creature(d, { f0: glide(75, 58, d), vowel: vowelMorph('u', 'o', d), scale: 0.8, jitter: 0.015,
    breath: 0.15, rasp: 0.05, drive: 1.2 }), swell(d, 0.4, 1.4, 1.4)), { room: 0.85, wet: 0.35, tail: 1 });
});

def('entity.slime.squish', { peak: 0.8 }, () => mix(
  [nz(bp(noise(0.3, 'pink', hit(0.004, 0.06)), glide(1600, 400, 0.15), 3)), 0, 1],
  [osc(0.15, glide(260, 140, 0.1), hit(0.003, 0.04)), 0, 0.45],
));

def('entity.slime.jump', { peak: 0.8 }, () => mix(
  [osc(0.4, t => (180 + 260 * Math.min(1, t / 0.15)) * (1 + 0.06 * Math.sin(TAU * 13 * t)), hit(0.005, 0.12)), 0, 0.7],
  [nz(bp(noise(0.2, 'pink', hit(0.003, 0.04)), glide(1200, 500, 0.1), 2.5)), 0, 0.6],
));

def('block.slime_block.fall', { peak: 0.85 }, () => mix(
  [nz(lp(noise(0.4, 'pink', hit(0.003, 0.07)), 800)), 0, 1],
  [thump(0.3, 130, 70, 0.07), 0, 0.6],
  [nz(bp(noise(0.3, 'pink', hit(0.01, 0.07)), glide(1100, 350, 0.2), 3)), 0.02, 0.5],
));

def('block.brewing_stand.brew', { peak: 0.7 }, () => reverb(mix(
  [nz(lp(bubbles(1.3, 34, 300, 1300), 3500)), 0, 0.8],
  [partials(1.2, note('E6'), [[1, 1, 0.5, 1], [2.756, 0.2, 0.15]]), 0, 0.12],
), { room: 0.6, wet: 0.2, tail: 0.6 }));

// ------------------------------------------------ hits, metal and machines

def('entity.zombie.attack_iron_door', { peak: 0.9 }, () => reverb(mix(
  [metal(0.9, 185, PLATE, 0.3), 0, 0.8],
  [nz(bp(burst(0.06, 'white', 0.01), 1800, 0.7)), 0, 0.6],
  [thump(0.25, 140, 70, 0.05), 0, 0.6],
  [tremolo(metal(0.6, 410, PLATE, 0.12), 38, 0.8), 0.02, 0.25],
), { room: 0.6, wet: 0.18, tail: 0.5 }));

def('block.anvil.land', { peak: 0.95 }, () => reverb(mix(
  [metal(1.4, 430, [1, 1.47, 2.09, 2.56, 3.73, 4.6], 0.7), 0, 0.8],
  [thump(0.5, 110, 45, 0.15, 0.03), 0, 1],
  [nz(bp(burst(0.08, 'white', 0.012), 2500, 0.6)), 0, 0.5],
), { room: 0.6, wet: 0.18, tail: 0.6 }));

def('block.anvil.use', { peak: 0.85 }, () => reverb(mix(
  [metal(0.8, 1150, [1, 1.53, 2.31, 3.17], 0.3), 0, 0.8],
  [nz(bp(burst(0.03, 'white', 0.005), 3500, 0.8)), 0, 0.45],
  [metal(0.5, 870, [1, 1.53, 2.31], 0.12), 0.09, 0.45],
  [thump(0.2, 200, 120, 0.04), 0.09, 0.3],
), { room: 0.55, wet: 0.16, tail: 0.5 }));

def('block.iron_door.close', { peak: 0.9 }, () => reverb(mix(
  [thump(0.4, 150, 70, 0.09), 0, 1],
  [metal(0.6, 240, PLATE, 0.14), 0, 0.5],
  [nz(lp(burst(0.12, 'white', 0.025), 2000)), 0, 0.4],
  [metal(0.3, 520, [1, 2.32], 0.05), 0.07, 0.2],
), { room: 0.6, wet: 0.15, tail: 0.4 }));

def('entity.iron_golem.attack', { peak: 0.9 }, () => drive(mix(
  [whoosh(0.12, 500, 1500, { q: 1, peak: 0.9 }), 0, 0.4],
  [thump(0.5, 130, 48, 0.13, 0.03), 0.1, 1],
  [nz(lp(burst(0.2, 'white', 0.04), 900)), 0.1, 0.5],
), 1.8));

def('entity.ravager.attack', { peak: 0.9 }, () => drive(mix(
  [thump(0.4, 120, 55, 0.1), 0, 0.9],
  [crackle(0.25, 900, 500, 3500, t => Math.exp(-t / 0.07)), 0, 0.7],
  [creature(0.25, { f0: 75, vowel: 'o', scale: 0.7, growl: 30, drive: 2 }), 0, 0.3],
), 1.8));

def('block.piston.extend', { peak: 0.8 }, () => mix(
  [whoosh(0.18, 600, 1700, { q: 1.1, peak: 0.6 }), 0, 0.5],
  [nz(bp(burst(0.03, 'white', 0.005), 2600, 1)), 0.12, 0.7],
  [thump(0.25, 190, 110, 0.05), 0.12, 0.6],
));

def('block.dispenser.launch', { peak: 0.8 }, () => mix(
  [nz(bp(burst(0.02, 'white', 0.003), 3200, 1.2)), 0, 0.6],
  [nz(bp(noise(0.3, 'white', hit(0.004, 0.06)), glide(900, 2500, 0.2), 1)), 0.01, 0.8],
  [thump(0.2, 160, 90, 0.04), 0, 0.5],
));

def('item.shield.block', { peak: 0.85 }, () => mix(
  [thump(0.3, 170, 105, 0.06), 0, 0.9],
  [nz(bp(burst(0.05, 'white', 0.008), 1800, 0.9)), 0, 0.6],
  [metal(0.5, 760, PLATE, 0.13), 0, 0.3],
));

def('entity.player.attack.sweep', { variants: 3, peak: 0.75 }, () => {
  const d = rr(0.32, 0.4), top = rr(2800, 3800);
  const f = t => {
    const u = t / d;
    return u < 0.4 ? 700 * Math.pow(top / 700, u / 0.4) : top * Math.pow(1400 / top, Math.min(1, (u - 0.4) / 0.6));
  };
  return mix([nz(gain(bp(noise(d, 'pink'), f, 2.4), swell(d, 0.4, 1.4, 1.6))), 0, 1], [osc(d, t => f(t) * 0.5, swell(d, 0.4, 2, 2)), 0, 0.05]);
});

def('item.trident.hit', { peak: 0.85 }, () => reverb(mix(
  [nz(hp(burst(0.03, 'white', 0.004), 2000)), 0, 0.7],
  [metal(0.6, 1450, [1, 1.58, 2.24, 3.1], 0.16), 0, 0.5],
  [thump(0.2, 220, 120, 0.04), 0, 0.5],
), { room: 0.5, wet: 0.12, tail: 0.3 }));

def('item.trident.riptide_1', { peak: 0.85 }, () => {
  const d = 1.3;
  const rush = nz(tremolo(bp(noise(d, 'pink'), t => 600 + 1800 * Math.sin(Math.PI * t / d), 0.9), t => 9 + 6 * t, 0.55));
  const spray = nz(hp(noise(d, 'white', swell(d, 0.3, 1.2, 1.5)), 3500));
  const tone = osc(d, glide(300, 900, d), swell(d, 0.5, 1.5, 1.5), 'tri');
  return reverb(mix([gain(rush, swell(d, 0.3, 1, 1.4)), 0, 0.9], [spray, 0, 0.2], [tone, 0, 0.12]), { room: 0.7, wet: 0.2, tail: 0.6 });
});

def('item.trident.return', { peak: 0.8 }, () => {
  const d = 0.9;
  return reverb(mix(
    [whoosh(d, 3200, 700, { q: 1.6, peak: 0.75 }), 0, 0.9],
    [partials(0.8, note('A6'), [[1, 1, 0.3], [2.756, 0.3, 0.1]]), d * 0.72, 0.3],
    [sparkle(0.5, 6, 3000, 7000, 0.05), d * 0.7, 0.25],
  ), { room: 0.65, wet: 0.2, tail: 0.6 });
});

def('entity.arrow.hit', { variants: 2, peak: 0.8 }, () => mix(
  [nz(bp(burst(0.04, 'white', 0.007), rr(800, 1100), 1)), 0, 0.8],
  [thump(0.2, 240, 140, 0.04), 0, 0.7],
));

def('entity.arrow.shoot', { peak: 0.75 }, () => mix(
  [fm(0.35, 190, 1, env([[0, 3], [0.1, 0.3]]), hit(0.001, 0.07)), 0, 0.5],
  [whoosh(0.3, 2500, 900, { q: 1.4, peak: 0.15 }), 0.01, 0.7],
));

def('entity.evoker_fangs.attack', { peak: 0.85 }, () => mix(
  [nz(bp(burst(0.03, 'white', 0.004), 1900, 1.2)), 0, 0.9],
  [nz(bp(burst(0.03, 'white', 0.004), 2500, 1.2)), 0.07, 0.8],
  [crackle(0.3, 500, 600, 3000, t => Math.exp(-t / 0.08)), 0.07, 0.5],
  [thump(0.3, 150, 70, 0.06), 0.07, 0.6],
));

def('entity.phantom.bite', { peak: 0.85 }, () => mix(
  [crackle(0.2, 900, 700, 4000, t => Math.exp(-t / 0.05)), 0, 0.8],
  [nz(bp(burst(0.03, 'white', 0.005), 2000, 1)), 0, 0.5],
  [fm(0.15, glide(1300, 850, 0.12), 1.5, 2, hit(0.003, 0.04)), 0.01, 0.3],
));

def('entity.bee.sting', { peak: 0.75 }, () => mix(
  [fm(0.1, glide(3200, 1500, 0.06), 0.05, 3, hit(0.001, 0.03)), 0, 0.6],
  [nz(hp(burst(0.02, 'white', 0.003), 3000)), 0.03, 0.4],
));

def('entity.enderman.teleport', { variants: 2, peak: 0.8 }, () => {
  const d = 0.75, top = rr(1500, 1900);
  const sweep = t => (t < 0.07 ? 260 * Math.pow(top / 260, t / 0.07) : top * Math.pow(180 / top, Math.min(1, (t - 0.07) / 0.5)));
  const warp = fm(d, sweep, 0.5, env([[0, 3], [0.6, 0.6]]), env([[0, 0], [0.02, 1], [0.25, 0.7], [d, 0, 0.6]]));
  const air = nz(gain(bp(noise(d), t => sweep(t) * 2, 2), env([[0, 0], [0.05, 1], [d, 0, 0.5]])));
  return reverb(flange(mix([warp, 0, 0.7], [air, 0, 0.5]), { base: 0.0025, depth: 0.0018, rate: 3, feedback: 0.6 }),
    { room: 0.6, wet: 0.2, tail: 0.5 });
});

// ------------------------------------------------ creatures (all made up: throats, not recordings)

def('entity.ender_dragon.growl', { peak: 0.9 }, () => {
  const d = 2.6;
  const voice = creature(d, { f0: env([[0, 62], [0.6, 92, 0.7], [1.6, 84], [d, 55]]), vowel: vowelMorph('o', 'a', 1.2), scale: 0.62,
    growl: 31, growlDepth: 0.5, jitter: 0.05, breath: 0.35, rasp: 0.5, drive: 3 });
  return reverb(gain(voice, env([[0, 0], [0.15, 1, 0.7], [1.8, 0.85], [d, 0, 0.7]])), { room: 0.85, wet: 0.3, tail: 1.2 });
});

def('entity.ender_dragon.flap', { peak: 0.85 }, () => mix(
  [nz(lp(noise(0.7, 'pink', env([[0, 0], [0.08, 1, 0.6], [0.6, 0, 0.6]])), t => 250 + 700 * Math.sin(Math.PI * Math.min(1, t / 0.5)), 0.8)), 0, 1],
  [thump(0.3, 70, 40, 0.1), 0.06, 0.45],
));

def('entity.ender_dragon.shoot', { peak: 0.9 }, () => {
  const d = 1.1;
  return reverb(mix(
    [gain(creature(0.5, { f0: glide(85, 70, 0.5), vowel: 'a', scale: 0.65, growl: 28, jitter: 0.06, breath: 0.4, rasp: 0.6, drive: 3 }),
      hit(0.02, 0.18)), 0, 0.7],
    [nz(gain(hp(noise(d), glide(1500, 5000, d)), swell(d, 0.25, 1, 1.4))), 0.05, 0.4],
    [whoosh(d, 400, 2400, { q: 1, peak: 0.3 }), 0, 0.5],
  ), { room: 0.75, wet: 0.22, tail: 0.6 });
});

def('entity.warden.heartbeat', { peak: 0.95 }, () => heartbeat());

def('entity.warden.roar', { peak: 0.9 }, () => {
  const d = 2.6;
  const voice = creature(d, { f0: env([[0, 40], [0.5, 66, 0.6], [1.8, 58], [d, 36]]), vowel: vowelMorph('u', 'a', 0.9), scale: 0.48,
    growl: 24, growlDepth: 0.6, jitter: 0.06, breath: 0.3, rasp: 0.7, drive: 3.5 });
  return reverb(gain(voice, env([[0, 0], [0.25, 1, 0.8], [1.9, 0.9], [d, 0, 0.6]])), { room: 0.85, wet: 0.3, tail: 1.2 });
});

def('entity.wither.spawn', { peak: 0.95 }, () => {
  const d = 4.6;
  const boom = drive(mix([thump(2.5, 75, 26, 1.1, 0.12), 0, 1], [nz(lp(noise(3, 'brown', hit(0.01, 1.0)), 240)), 0, 1],
    [nz(hp(burst(0.15, 'white', 0.02), 900)), 0, 0.3]), 2.2);
  const dark = choir(d - 0.4, [note('D2'), note('A2'), note('D3'), note('F3'), note('G#3')], { vowel: 'o', scale: 0.85, attack: 0.9, release: 2 });
  const scream = gain(creature(2.4, { f0: glide(140, 95, 2.4), vowel: vowelMorph('a', 'u', 2.4), scale: 0.9, growl: 17, jitter: 0.03,
    breath: 0.5, rasp: 0.4, drive: 2.2 }), swell(2.4, 0.3, 1.5, 1.2));
  return reverb(mix([boom, 0, 1], [dark, 0.15, 0.5], [scream, 0.25, 0.3]), { room: 0.92, damp: 0.5, wet: 0.32, tail: 2 });
});

def('entity.wither.shoot', { peak: 0.85 }, () => {
  const d = 0.7;
  return mix(
    [drive(osc(d, glide(160, 70, 0.4), hit(0.005, 0.15), 'saw'), 2.5), 0, 0.45],
    [nz(gain(lp(noise(d, 'pink'), glide(3000, 400, 0.5), 1.2), hit(0.005, 0.18))), 0, 0.8],
    [nz(hp(noise(0.3, 'white', hit(0.002, 0.05)), 3000)), 0, 0.25],
  );
});

def('entity.ravager.roar', { peak: 0.9 }, () => {
  const d = 1.6;
  return reverb(gain(creature(d, { f0: env([[0, 85], [0.35, 128, 0.7], [1.0, 115], [d, 80]]), vowel: vowelMorph('o', 'a', 0.6), scale: 0.72,
    growl: 33, growlDepth: 0.55, jitter: 0.05, breath: 0.35, rasp: 0.55, drive: 2.6 }), env([[0, 0], [0.1, 1, 0.7], [1.1, 0.85], [d, 0, 0.6]])),
    { room: 0.7, wet: 0.22, tail: 0.8 });
});

def('entity.wolf.growl', { peak: 0.85 }, () => {
  const d = 1.3;
  return lp(gain(creature(d, { f0: t => 92 + 8 * Math.sin(TAU * 1.7 * t), vowel: 'u', scale: 0.85, growl: 27, growlDepth: 0.85, jitter: 0.07,
    breath: 0.4, rasp: 0.6, drive: 2.0 }), swell(d, 0.25, 1, 1.2)), 1800);
});

def('entity.hoglin.angry', { peak: 0.85 }, () => {
  const grunt = len => gain(creature(len, { f0: glide(118, 88, len), vowel: 'o', scale: 0.8, growl: 36, growlDepth: 0.5, jitter: 0.08,
    breath: 0.6, rasp: 0.6, drive: 2.2 }), hit(0.01, len / 2.6));
  const snort = len => nz(bp(noise(len, 'pink', hit(0.005, len / 3)), 700, 1.5));
  return mix([grunt(0.32), 0, 0.8], [snort(0.15), 0.02, 0.35], [grunt(0.38), 0.36, 0.9], [snort(0.18), 0.37, 0.4]);
});

def('entity.polar_bear.warning', { peak: 0.9 }, () => {
  const d = 1.1;
  return reverb(gain(creature(d, { f0: env([[0, 115], [0.3, 165, 0.7], [d, 105]]), vowel: vowelMorph('o', 'a', 0.5), scale: 0.86,
    growl: 30, growlDepth: 0.4, jitter: 0.04, breath: 0.3, rasp: 0.45, drive: 2.2 }), env([[0, 0], [0.08, 1], [0.7, 0.85], [d, 0, 0.6]])),
    { room: 0.6, wet: 0.18, tail: 0.6 });
});

def('entity.phantom.flap', { peak: 0.8 }, () => tremolo(nz(lp(noise(0.45, 'pink', env([[0, 0], [0.05, 1, 0.6], [0.4, 0, 0.6]])),
  t => 400 + 600 * Math.sin(Math.PI * Math.min(1, t / 0.35)), 1)), 24, 0.45));

def('entity.phantom.swoop', { peak: 0.8 }, () => {
  const d = 1.2;
  return reverb(mix(
    [whoosh(d, 2600, 500, { q: 1.5, peak: 0.45 }), 0, 0.9],
    [osc(d, glide(950, 480, d), swell(d, 0.45, 1.5, 1.5), 'sine', { vib: [6, 0.015] }), 0, 0.18],
  ), { room: 0.6, wet: 0.2, tail: 0.5 });
});

def('block.sculk_shrieker.shriek', { peak: 0.8 }, () => {
  const d = 1.6;
  const v = creature(d, { f0: t => (620 + 280 * Math.min(1, t / 0.4)) * (1 + 0.02 * Math.sin(TAU * 6.5 * t)), vowel: 'i', scale: 1.15,
    jitter: 0.02, breath: 0.4, rasp: 0.2, drive: 1.5 });
  const ring = new Float32Array(v.length);
  for (let i = 0; i < v.length; i++) ring[i] = v[i] * Math.sin(TAU * 37 * i / SR);
  return reverb(gain(mix([v, 0, 0.6], [ring, 0, 0.5]), env([[0, 0], [0.12, 1, 0.7], [1.1, 0.8], [d, 0, 0.6]])),
    { room: 0.85, wet: 0.35, tail: 1 });
});

def('entity.allay.item_thrown', { peak: 0.7 }, () => mix(
  [whoosh(0.35, 1500, 3500, { q: 1.5, peak: 0.4 }), 0, 0.7],
  [fm(0.3, 2600, 2, env([[0, 1.5], [0.15, 0]]), hit(0.002, 0.07)), 0.12, 0.3],
));

def('entity.allay.hurt', { peak: 0.7 }, () => mix(
  [osc(0.3, t => (t < 0.06 ? 1400 + 12000 * t : 2120 - 1500 * (t - 0.06)), swell(0.3, 0.25, 1, 1.5), 'sine', { vib: [14, 0.02] }), 0, 0.8],
  [nz(hp(noise(0.3, 'pink', swell(0.3, 0.25, 1, 2)), 2500)), 0, 0.2],
));

def('entity.bee.loop_aggressive', { peak: 0.7 }, () => {
  const d = 1.6;
  const buzz = osc(d, t => 215 * (1 + 0.025 * Math.sin(TAU * 7 * t) + 0.01 * Math.sin(TAU * 13.3 * t)), 1, 'saw');
  return gain(tremolo(nz(bp(buzz, 950, 1.2)), 31, 0.3), env([[0, 0], [0.15, 1], [d - 0.3, 1], [d, 0]]));
});

def('entity.breeze.wind_burst', { peak: 0.85 }, () => {
  const d = 0.9;
  return mix(
    [nz(lp(noise(d, 'pink', env([[0, 0], [0.04, 1, 0.5], [d, 0, 0.6]])), t => 300 + 3200 * Math.exp(-t / 0.18), 0.7)), 0, 1],
    [thump(0.3, 90, 45, 0.08), 0, 0.35],
    [whoosh(d, 2500, 600, { q: 1.2, peak: 0.15 }), 0.03, 0.45],
  );
});

// ------------------------------------------------ small things

def('entity.fishing_bobber.throw', { peak: 0.7 }, () => mix(
  [whoosh(0.3, 1500, 4500, { q: 2, peak: 0.6 }), 0, 0.9],
  [osc(0.3, glide(1800, 3600, 0.3), swell(0.3, 0.6, 2, 2)), 0, 0.06],
));

def('entity.fishing_bobber.retrieve', { peak: 0.7 }, () => mix(
  [crackle(0.45, 70, 2500, 7000), 0, 0.5],
  [whoosh(0.45, 800, 2600, { q: 2, peak: 0.7 }), 0, 0.6],
));

def('item.lead.tied', { peak: 0.75 }, () => mix(
  [gain(creak(0.25, t => 40 + 80 * t, 700, 5), swell(0.25, 0.5, 1, 1)), 0, 0.8],
  [nz(bp(burst(0.02, 'white', 0.003), 2800, 1.3)), 0.22, 0.5],
));

def('item.lead.break', { peak: 0.8 }, () => mix(
  [nz(bp(burst(0.02, 'white', 0.003), 2600, 1)), 0, 1],
  [crackle(0.15, 400, 1500, 5000, t => Math.exp(-t / 0.04)), 0.005, 0.45],
  [whoosh(0.3, 2200, 700, { q: 1.5, peak: 0.1 }), 0.01, 0.4],
));

def('block.tripwire.attach', { peak: 0.7 }, () => mix(
  [fm(0.35, 520, 1, env([[0, 2], [0.1, 0.2]]), hit(0.001, 0.08)), 0, 0.6],
  [nz(bp(burst(0.02, 'white', 0.002), 3000, 1.5)), 0, 0.45],
));

def('block.tripwire.click_on', { peak: 0.65 }, () => mix(
  [nz(bp(burst(0.015, 'white', 0.002), 3200, 1.5)), 0, 0.8],
  [osc(0.04, 1500, hit(0.0005, 0.008)), 0, 0.4],
));

def('block.tripwire.click_off', { peak: 0.65 }, () => mix(
  [nz(bp(burst(0.015, 'white', 0.002), 2100, 1.5)), 0, 0.8],
  [osc(0.04, 1000, hit(0.0005, 0.008)), 0, 0.4],
));

def('item.book.page_turn', { peak: 0.65 }, () => {
  const d = 0.4;
  const flutter = env([[0, 0], [0.03, 0.6], [0.06, 0.3], [0.1, 1], [0.14, 0.5], [0.2, 0.8], [0.3, 0.2], [d, 0]]);
  return gain(hp(bp(noise(d), t => 3500 + 2500 * Math.sin(TAU * 3 * t), 0.8), 1800), flutter);
});

def('block.chest.locked', { peak: 0.75 }, () => mix(
  [metal(0.15, 1800, [1, 1.58, 2.31], 0.03), 0, 0.7],
  [nz(bp(burst(0.02, 'white', 0.003), 2500, 1.2)), 0, 0.5],
  [metal(0.15, 1650, [1, 1.58, 2.31], 0.03), 0.075, 0.6],
  [nz(bp(burst(0.02, 'white', 0.003), 2300, 1.2)), 0.075, 0.45],
  [thump(0.15, 180, 120, 0.03), 0.075, 0.4],
));

def('block.bell.resonate', { peak: 0.9 }, () => {
  const bell = partials(3.4, 330, [[0.5, 0.6, 2.6, 0.6], [1, 1, 2.0, 1.1], [1.19, 0.5, 1.4], [1.5, 0.45, 1.2, 0.8], [2, 0.6, 1.0, 1.5],
    [2.51, 0.3, 0.6], [2.66, 0.25, 0.5], [3.01, 0.2, 0.4], [4.1, 0.12, 0.25]]);
  const strike = mix([nz(hp(burst(0.03, 'white', 0.005), 1500)), 0, 0.4], [thump(0.2, 200, 140, 0.04), 0, 0.3]);
  return reverb(mix([bell, 0, 1], [strike, 0, 0.5]), { room: 0.85, wet: 0.25, tail: 1.5 });
});

def('entity.player.hurt_sweet_berry_bush', { peak: 0.75 }, () => {
  const layers = [];
  for (let k = 0; k < 5; k++) {
    layers.push([nz(bp(noise(0.08, 'white', hit(0.003, rr(0.012, 0.03))), rr(2500, 5000), 1.3)), rr(0, 0.25), rr(0.4, 1)]);
  }
  layers.push([nz(hp(noise(0.35, 'white', swell(0.35, 0.2, 1, 2)), 3000)), 0, 0.25]);
  return mix(...layers);
});

def('block.chorus_flower.grow', { peak: 0.8 }, () => {
  const d = 0.9;
  return reverb(mix(
    [gain(creak(d, t => 28 + 22 * Math.sin(TAU * 1.3 * t), 600, 5), swell(d, 0.6, 1.3, 1.2)), 0, 0.7],
    [osc(0.12, glide(250, 600, 0.1), hit(0.003, 0.04)), d * 0.7, 0.4],
    [bubbles(0.4, 5, 500, 1200), d * 0.55, 0.25],
  ), { room: 0.5, wet: 0.15, tail: 0.4 });
});

def('block.fungus.place', { peak: 0.75 }, () => mix(
  [nz(lp(noise(0.25, 'pink', hit(0.004, 0.05)), 1200)), 0, 0.8],
  [osc(0.2, glide(200, 110, 0.12), hit(0.003, 0.05)), 0, 0.5],
));

def('block.fungus.break', { peak: 0.75 }, () => mix(
  [nz(bp(noise(0.25, 'pink', hit(0.003, 0.04)), 900, 1.2)), 0, 0.9],
  [crackle(0.15, 300, 500, 2500, t => Math.exp(-t / 0.05)), 0, 0.45],
));

def('block.sand.break', { peak: 0.75 }, () => crackle(0.55, t => 900 * Math.exp(-t / 0.15), 1500, 6000, t => Math.exp(-t / 0.18)));

// ================================================================== making them

/** Cleans a finished sound up: no low rumble offset, no clicks at the ends, the set loudness, no silence at the end. */
function finish(x, opts) {
  const y = new Float32Array(x.length), a = 1 - TAU * 12 / SR;
  let px = 0, py = 0;
  for (let i = 0; i < x.length; i++) {
    const v = Number.isFinite(x[i]) ? x[i] : 0;
    py = v - px + a * py;
    px = v;
    y[i] = py;
  }
  const p = peakOf(y), g = p > 1e-9 ? (opts.peak || 0.85) / p : 0;
  for (let i = 0; i < y.length; i++) y[i] *= g;
  let end = y.length;
  while (end > 1 && Math.abs(y[end - 1]) < 5e-4) end--;
  const z = y.slice(0, Math.min(y.length, Math.max(end + S(0.01), S(0.02))));
  const fin = Math.min(S(0.001), z.length >> 2), fout = Math.min(S(0.012), z.length >> 2);
  for (let i = 0; i < fin; i++) z[i] *= i / fin;
  for (let i = 0; i < fout; i++) z[z.length - 1 - i] *= i / fout;
  return z;
}

/** Makes one take of a sound. The seed comes from its name, so a sound never changes unless its recipe does. */
function render(key, variant = 0) {
  const d = SOUNDS[key];
  if (!d) throw new Error('no sound called ' + key);
  R = seeded(hashOf(key + '#' + variant));
  const x = d.make(variant);
  let bad = 0;
  for (let i = 0; i < x.length; i++) if (!Number.isFinite(x[i])) bad++;
  if (bad) throw new Error(key + ' has ' + bad + ' broken samples');
  return finish(x, d.opts);
}

function statsOf(x) {
  let p = 0, s = 0;
  for (let i = 0; i < x.length; i++) {
    const a = Math.abs(x[i]);
    if (a > p) p = a;
    s += x[i] * x[i];
  }
  return { seconds: x.length / SR, peak: p, rms: Math.sqrt(s / x.length) };
}

// ================================================================== the pack (Node only)

function wavBytes(samples) {
  const n = samples.length, buf = Buffer.alloc(44 + n * 2);
  buf.write('RIFF', 0, 'ascii');
  buf.writeUInt32LE(36 + n * 2, 4);
  buf.write('WAVE', 8, 'ascii');
  buf.write('fmt ', 12, 'ascii');
  buf.writeUInt32LE(16, 16);
  buf.writeUInt16LE(1, 20);
  buf.writeUInt16LE(1, 22);
  buf.writeUInt32LE(SR, 24);
  buf.writeUInt32LE(SR * 2, 28);
  buf.writeUInt16LE(2, 32);
  buf.writeUInt16LE(16, 34);
  buf.write('data', 36, 'ascii');
  buf.writeUInt32LE(n * 2, 40);
  for (let i = 0; i < n; i++) buf.writeInt16LE(Math.max(-32767, Math.min(32767, Math.round(samples[i] * 32767))), 44 + i * 2);
  return buf;
}

const CRC_TABLE = (() => {
  const t = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xEDB88320 ^ (c >>> 1) : c >>> 1;
    t[n] = c >>> 0;
  }
  return t;
})();

function crc32(bytes) {
  let c = 0xFFFFFFFF;
  for (let i = 0; i < bytes.length; i++) c = CRC_TABLE[(c ^ bytes[i]) & 0xFF] ^ (c >>> 8);
  return (c ^ 0xFFFFFFFF) >>> 0;
}

/** A zip with one fixed date on every file, so the same files always make the same zip (and the same checksum). */
function zipBytes(files, zlib) {
  const time = 0, date = ((2026 - 1980) << 9) | (1 << 5) | 1;
  const parts = [], central = [];
  let offset = 0;
  for (const [name, data] of files) {
    const nameBuf = Buffer.from(name, 'ascii'), crc = crc32(data);
    const squeeze = !name.endsWith('.ogg') && !name.endsWith('.png');
    const body = squeeze ? zlib.deflateRawSync(data, { level: 9 }) : data;
    const method = squeeze ? 8 : 0;
    const local = Buffer.alloc(30);
    local.writeUInt32LE(0x04034b50, 0);
    local.writeUInt16LE(20, 4);
    local.writeUInt16LE(0, 6);
    local.writeUInt16LE(method, 8);
    local.writeUInt16LE(time, 10);
    local.writeUInt16LE(date, 12);
    local.writeUInt32LE(crc, 14);
    local.writeUInt32LE(body.length, 18);
    local.writeUInt32LE(data.length, 22);
    local.writeUInt16LE(nameBuf.length, 26);
    local.writeUInt16LE(0, 28);
    parts.push(local, nameBuf, body);
    const entry = Buffer.alloc(46);
    entry.writeUInt32LE(0x02014b50, 0);
    entry.writeUInt16LE(20, 4);
    entry.writeUInt16LE(20, 6);
    entry.writeUInt16LE(0, 8);
    entry.writeUInt16LE(method, 10);
    entry.writeUInt16LE(time, 12);
    entry.writeUInt16LE(date, 14);
    entry.writeUInt32LE(crc, 16);
    entry.writeUInt32LE(body.length, 20);
    entry.writeUInt32LE(data.length, 24);
    entry.writeUInt16LE(nameBuf.length, 28);
    entry.writeUInt32LE(offset, 42);
    central.push(entry, nameBuf);
    offset += 30 + nameBuf.length + body.length;
  }
  const centralSize = central.reduce((s, b) => s + b.length, 0);
  const end = Buffer.alloc(22);
  end.writeUInt32LE(0x06054b50, 0);
  end.writeUInt16LE(files.length, 8);
  end.writeUInt16LE(files.length, 10);
  end.writeUInt32LE(centralSize, 12);
  end.writeUInt32LE(offset, 16);
  return Buffer.concat([...parts, ...central, end]);
}

/** The pack's picture in the game's pack list: a glowing orb sending out sound waves. */
function iconPng(zlib) {
  const w = 64, h = 64, raw = Buffer.alloc((w * 4 + 1) * h);
  for (let y = 0; y < h; y++) {
    raw[y * (w * 4 + 1)] = 0;
    for (let x = 0; x < w; x++) {
      const dx = x + 0.5 - 22, dy = y + 0.5 - 32, r = Math.hypot(dx, dy), bg = Math.max(0, 1 - r / 50);
      let cr = 18 + 34 * bg, cg = 8 + 12 * bg, cb = 36 + 70 * bg;
      const glow = Math.exp(-Math.pow(r / 8.5, 2)), halo = Math.exp(-Math.pow(r / 15, 2)) * 0.35;
      cr += 235 * glow + 120 * halo;
      cg += 170 * glow + 40 * halo;
      cb += 255 * glow + 200 * halo;
      if (dx > 0 && Math.abs(Math.atan2(dy, dx)) < 0.8) {
        for (const ring of [17, 25, 33]) {
          const d = Math.abs(r - ring);
          if (d < 1.8) {
            const a = (1 - d / 1.8) * (1 - (ring - 17) / 40);
            cr += 200 * a;
            cg += 140 * a;
            cb += 255 * a;
          }
        }
      }
      const i = y * (w * 4 + 1) + 1 + x * 4;
      raw[i] = Math.min(255, Math.round(cr));
      raw[i + 1] = Math.min(255, Math.round(cg));
      raw[i + 2] = Math.min(255, Math.round(cb));
      raw[i + 3] = 255;
    }
  }
  const chunk = (type, data) => {
    const len = Buffer.alloc(4), crc = Buffer.alloc(4), td = Buffer.concat([Buffer.from(type, 'ascii'), data]);
    len.writeUInt32BE(data.length, 0);
    crc.writeUInt32BE(crc32(td), 0);
    return Buffer.concat([len, td, crc]);
  };
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(w, 0);
  ihdr.writeUInt32BE(h, 4);
  ihdr[8] = 8;
  ihdr[9] = 6;
  return Buffer.concat([Buffer.from([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]), chunk('IHDR', ihdr),
    chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]);
}

function main() {
  const fs = require('fs'), path = require('path'), os = require('os'), zlib = require('zlib'), crypto = require('crypto');
  const { spawnSync } = require('child_process');
  const checkOnly = process.argv.includes('--check');
  const plugin = path.resolve(__dirname, '..');
  const out = path.join(plugin, 'src', 'main', 'resources', 'sounds');
  const stop = message => {
    console.error('MythicPowers sounds: ' + message);
    process.exit(1);
  };
  if (!checkOnly) {
    const probe = spawnSync('oggenc', ['--version'], { encoding: 'utf8' });
    if (probe.error || probe.status !== 0) stop('oggenc is missing. Install it first: sudo apt-get install -y vorbis-tools');
  }
  const work = fs.mkdtempSync(path.join(os.tmpdir(), 'mythicpowers-sounds-'));
  const keys = Object.keys(SOUNDS).sort();
  const files = [], soundsJson = {};
  let takes = 0, seconds = 0, started = Date.now();
  for (const key of keys) {
    const { opts } = SOUNDS[key];
    const variants = opts.variants || 1, list = [];
    for (let v = 0; v < variants; v++) {
      const samples = render(key, v), st = statsOf(samples);
      takes++;
      seconds += st.seconds;
      const base = key.replace(/\./g, '_') + (variants > 1 ? '_' + (v + 1) : '');
      list.push(opts.stream ? { name: 'mythicpowers:' + base, stream: true } : { name: 'mythicpowers:' + base });
      if (checkOnly) {
        console.log(base.padEnd(42) + st.seconds.toFixed(2).padStart(6) + ' s   peak ' + st.peak.toFixed(2) + '   rms ' + st.rms.toFixed(3));
        continue;
      }
      const wav = path.join(work, base + '.wav'), ogg = path.join(work, base + '.ogg');
      fs.writeFileSync(wav, wavBytes(samples));
      const run = spawnSync('oggenc', ['-Q', '-q', '4', '--serial', String(hashOf(base) & 0x7fffffff), '-o', ogg, wav], { encoding: 'utf8' });
      if (run.error || run.status !== 0) stop('oggenc failed on ' + base + ': ' + (run.stderr || run.error));
      files.push(['assets/mythicpowers/sounds/' + base + '.ogg', fs.readFileSync(ogg)]);
    }
    soundsJson[key] = { sounds: list };
  }
  fs.rmSync(work, { recursive: true, force: true });
  if (checkOnly) {
    console.log(keys.length + ' sounds, ' + takes + ' takes, ' + seconds.toFixed(1) + ' s of sound, made in ' + (Date.now() - started) + ' ms');
    return;
  }
  const mcmeta = {
    pack: { description: 'MythicPowers: every power\'s own sounds', min_format: 69, max_format: 99 },
  };
  files.sort((a, b) => (a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0));
  files.push(['assets/mythicpowers/sounds.json', Buffer.from(JSON.stringify(soundsJson, null, 1) + '\n', 'utf8')]);
  files.unshift(['pack.png', iconPng(zlib)]);
  files.unshift(['pack.mcmeta', Buffer.from(JSON.stringify(mcmeta, null, 2) + '\n', 'utf8')]);
  const zip = zipBytes(files, zlib);
  fs.mkdirSync(out, { recursive: true });
  fs.writeFileSync(path.join(out, 'MythicPowers-sounds.zip'), zip);
  fs.writeFileSync(path.join(out, 'sounds.txt'), keys.join('\n') + '\n');
  const props = ['# Made by sounds/generate-sounds.js while the jar was built. Do not edit.', 'sounds=' + keys.length];
  const pom = fs.readFileSync(path.join(plugin, 'pom.xml'), 'utf8');
  const version = (/<artifactId>MythicPowers<\/artifactId>\s*<version>([^<]+)<\/version>/.exec(pom) || [])[1];
  const repo = process.env.GITHUB_REPOSITORY;
  if (repo && version) props.push('github-url=https://github.com/' + repo + '/releases/download/v' + version + '/MythicPowers-sounds.zip');
  fs.writeFileSync(path.join(out, 'pack.properties'), props.join('\n') + '\n');
  const sha1 = crypto.createHash('sha1').update(zip).digest('hex');
  console.log('MythicPowers sounds: ' + keys.length + ' sounds (' + takes + ' takes, ' + seconds.toFixed(1) + ' s) in '
    + (zip.length / 1048576).toFixed(2) + ' MB, made in ' + ((Date.now() - started) / 1000).toFixed(1) + ' s. SHA-1 ' + sha1);
  console.log('Written to ' + out);
}

if (typeof module !== 'undefined' && typeof require !== 'undefined' && require.main === module) main();
if (typeof window !== 'undefined') {
  window.MythicSounds = { SR, SOUNDS, render, statsOf, keys: () => Object.keys(SOUNDS).sort() };
}
