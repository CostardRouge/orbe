// The launcher's Backdrop.java, redone for a browser's canvas: the same palettes, shapes, speeds and random
// numbers. Drawn in a 1280 x 720 space, whatever the size of the canvas.

export const PALETTES = [
  ["#0b0a1a", "#3a1c71", "#d76d77", "#ffaf7b"],
  ["#06161f", "#1f5f6b", "#3ad1c6", "#a8f0d8"],
  ["#2a1030", "#ff7eb3", "#ffc29a", "#b388ff"],
  ["#0d241f", "#2f9e86", "#d4fc79", "#43c6ac"],
  ["#160505", "#8a1c1c", "#ff9a3c", "#ffd27a"],
  ["#0d0f12", "#222a33", "#5a6b7d", "#9fb3c8"],
  ["#1b1433", "#8e7cc3", "#f7b7d2", "#c9a7ff"],
];
export const LIGHT_PALETTES = [
  ["#f7f4ff", "#d9c8ff", "#ffc9d6", "#ffe3cc"],
  ["#effbfc", "#a8e6e8", "#7fd3cf", "#d6f5ec"],
  ["#fff4f0", "#ffc2d6", "#ffd9bd", "#dccbff"],
  ["#f2fbf6", "#a9e3cf", "#e4f7b5", "#b5e8dd"],
  ["#fff5e8", "#ffc9a0", "#f4ae7a", "#ffe2b8"],
  ["#f5f7fa", "#d5dde8", "#b9c6d6", "#e6ecf3"],
  ["#f8f5ff", "#d8ccff", "#ffd1e6", "#e8dbff"],
];
/** The least time between two frames, in ms; 0 for a picture that stays still. */
export const FRAME = { still: 0, breathe: 50, aurora: 42, plasma: 42, mosaic: 66, ascii: 140, particles: 33, dots: 50 };

const W = 1280, H = 720, SMALL_W = 480, SMALL_H = 270;
const RAMP = " .:-=+*%#@";

/** java.util.Random, so that the bricks and the lights fall where they do on the TV. */
function javaRandom(seed) {
  const mask = (1n << 48n) - 1n;
  let s = (BigInt(seed) ^ 0x5deece66dn) & mask;
  return (bits) => {
    s = (s * 0x5deece66dn + 0xbn) & mask;
    return Number(s >> BigInt(48 - bits));
  };
}
const randoms = (n, seed) => {
  const next = javaRandom(seed);
  return Array.from({ length: n }, () => next(24) / 2 ** 24);
};
const LIGHTS = randoms(160, 7), BRICKS = randoms(144, 11);

const sheet = (w, h) => Object.assign(document.createElement("canvas"), { width: w, height: h });

const grain = (() => {
  const c = sheet(96, 96), g = c.getContext("2d"), px = g.createImageData(96, 96), next = javaRandom(5);
  for (let i = 0; i < px.data.length; i += 4) {
    px.data[i] = px.data[i + 1] = px.data[i + 2] = next(8);
    px.data[i + 3] = 255;
  }
  g.putImageData(px, 0, 0);
  return c;
})();

const stops = (gradient, colours) => {
  colours.forEach((colour, i) => gradient.addColorStop(i / (colours.length - 1), colour));
  return gradient;
};

/** Orbe's own gradient: a cone that opens from the top left corner, at 45 degrees. */
function cone(g, c) {
  if (!g.createConicGradient) return stops(g.createLinearGradient(0, 0, W, H), c);
  return stops(g.createConicGradient(((45 - 90) * Math.PI) / 180, 0, 0), [...c, c[0]]);
}

export class Backdrop {
  constructor(canvas) {
    this.canvas = canvas;
    this.g = canvas.getContext("2d", { alpha: false });
    this.small = sheet(SMALL_W, SMALL_H);
    this.soft = this.small.getContext("2d");
  }

  set({ colours, animation, dim }) {
    this.c = colours;
    this.animation = animation;
    this.dim = dim;
    this.base = cone(this.g, colours);
    this.alternate = cone(this.g, colours.map((_, i) => colours[(i + 2) % 4]));
    this.text = stops(this.g.createLinearGradient(0, 0, W, H), colours.slice(1));
    this.blobs = [0, 1, 2, 3].map((i) => {
      const colour = colours[1 + (i % 3)];
      return stops(this.soft.createRadialGradient(0, 0, 0, 0, 0, SMALL_W * (0.42 - i * 0.05)), [colour, `${colour}00`]);
    });
    this.sprites = [2, 3].map((k) => {
      const c = sheet(48, 48), g = c.getContext("2d"), light = g.createRadialGradient(24, 24, 0, 24, 24, 24);
      light.addColorStop(0, colours[k]);
      light.addColorStop(0.3, `${colours[k]}66`);
      light.addColorStop(1, `${colours[k]}00`);
      g.fillStyle = light;
      g.fillRect(0, 0, 48, 48);
      return c;
    });
  }

  draw(t) {
    const { g, canvas } = this;
    g.setTransform(canvas.width / W, 0, 0, canvas.height / H, 0, 0);
    g.globalAlpha = 1;
    g.fillStyle = this.base;
    g.fillRect(0, 0, W, H);
    if (this[this.animation]) this[this.animation](g, t);
    g.globalAlpha = 1;
    if (this.dim) {
      g.fillStyle = `rgb(0 0 0 / ${this.dim}%)`;
      g.fillRect(0, 0, W, H);
    }
    g.setTransform(1, 0, 0, 1, 0, 0);
    g.globalAlpha = 18 / 255;
    g.fillStyle = this.noise ??= g.createPattern(grain, "repeat");
    g.fillRect(0, 0, canvas.width, canvas.height);
  }

  breathe(g, t) {
    g.globalAlpha = 0.5 + 0.5 * Math.sin(t * 0.45);
    g.fillStyle = this.alternate;
    g.fillRect(0, 0, W, H);
  }

  aurora(g, t) {
    this.soft.fillStyle = this.c[0];
    this.soft.fillRect(0, 0, SMALL_W, SMALL_H);
    this.drift(g, t, 4);
  }

  plasma(g, t) {
    const s = this.soft, c = this.c;
    s.fillStyle = s.createConicGradient ? stops(s.createConicGradient((t * 9 * Math.PI) / 180, SMALL_W / 2, SMALL_H / 2), [c[1], c[2], c[3], c[1]]) : c[1];
    s.fillRect(0, 0, SMALL_W, SMALL_H);
    this.drift(g, t, 2);
  }

  drift(g, t, count) {
    const s = this.soft;
    for (let i = 0; i < count; i++) {
      const x = SMALL_W * (0.25 + 0.5 * (0.5 + 0.5 * Math.sin(t * (0.09 + i * 0.03) + i * 1.7)));
      const y = SMALL_H * (0.2 + 0.6 * (0.5 + 0.5 * Math.cos(t * (0.07 + i * 0.025) + i * 2.3)));
      s.setTransform(1, 0, 0, 1, x, y);
      s.fillStyle = this.blobs[i];
      s.fillRect(-x, -y, SMALL_W, SMALL_H);
    }
    s.setTransform(1, 0, 0, 1, 0, 0);
    g.drawImage(this.small, 0, 0, W, H);
  }

  mosaic(g, t) {
    const gap = W * 0.0045, cw = (W - gap) / 16, ch = (H - gap) / 9, step = t / 1.5;
    const lit = Math.floor(BRICKS[Math.floor(step) % 144] * 144), glow = Math.sin(Math.PI * (step % 1));
    g.fillStyle = "#fff";
    for (let i = 0; i < 144; i++) {
      g.globalAlpha = 0.03 + BRICKS[i] * 0.1 + (i === lit ? glow * 0.3 : 0);
      g.beginPath();
      if (g.roundRect) g.roundRect(gap + (i % 16) * cw, gap + Math.floor(i / 16) * ch, cw - gap, ch - gap, gap);
      else g.rect(gap + (i % 16) * cw, gap + Math.floor(i / 16) * ch, cw - gap, ch - gap);
      g.fill();
    }
  }

  ascii(g, t) {
    const line = H / 24;
    g.fillStyle = this.text;
    g.font = `bold ${line / 1.08}px ui-monospace, Menlo, Consolas, monospace`;
    const columns = Math.floor(W / g.measureText("M").width) + 1;
    for (let y = 0; y < 24; y++) {
      let row = "";
      for (let x = 0; x < columns; x++) {
        const v = Math.sin(x * 0.16 + t) + Math.sin(y * 0.27 - t * 0.8) + Math.sin((x + y) * 0.1 + t * 0.5);
        row += RAMP[Math.max(0, Math.min(9, Math.floor(((v + 3) / 6) * 10)))];
      }
      g.fillText(row, 0, (y + 0.8) * line);
    }
  }

  particles(g, t) {
    for (let i = 0; i < 40; i++) {
      const [sx, sv, ss, sp] = LIGHTS.slice(i * 4, i * 4 + 4);
      const x = W * sx + Math.sin(t * 0.6 + i) * W * 0.03;
      const y = -0.06 * H + ((t / (9 + sv * 10) + sp) % 1) * 1.12 * H;
      const r = W * (0.004 + ss * 0.009);
      g.drawImage(this.sprites[i % 3 === 0 ? 1 : 0], x - r * 2, y - r * 2, r * 4, r * 4);
    }
  }

  dots(g, t) {
    const left = W * 0.03, top = H * 0.04, cw = (W - 2 * left) / 24, ch = (H - 2 * top) / 14;
    g.fillStyle = this.c[2];
    for (let y = 0; y < 14; y++) {
      for (let x = 0; x < 24; x++) {
        const phase = 0.5 + 0.5 * Math.sin((t * Math.PI) / 2 - (x + y) * 0.14);
        g.globalAlpha = 0.35 + 0.65 * phase;
        g.beginPath();
        g.arc(left + (x + 0.5) * cw, top + (y + 0.5) * ch, W * 0.0035 * (0.6 + 1.1 * phase), 0, 7);
        g.fill();
      }
    }
  }
}
