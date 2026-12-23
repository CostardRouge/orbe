// The showcase's gestures: the home's settings, its focus, its clock, and the air. The page reads whole without
// them: the home then keeps a still background, and the sheet stays away.

import { Backdrop, FRAME, LIGHT_PALETTES, PALETTES } from "./backdrop.js";

const root = document.documentElement;
const home = document.getElementById("home");
const sheet = document.getElementById("sheet");
const canvas = document.getElementById("backdrop");
const paletteName = document.getElementById("palette-name");
const glow = document.getElementById("glow").getContext("2d");
const calm = matchMedia("(prefers-reduced-motion: reduce)");
const backdrop = new Backdrop(canvas);

// ---- the backdrop: at the pace of each animation, only while the home is on screen

let seen = true, animation = "aurora", last = 0, frame = 0, began = performance.now();

function paint(now) {
  // With reduced motion the launcher keeps an animation's first picture; so does the page.
  backdrop.draw(calm.matches ? 0 : (now - began) / 1000);
  glow.drawImage(canvas, 0, 0, 96, 54);
  last = now;
}
function tick(now) {
  frame = 0;
  if (now - last >= FRAME[animation] - 4) paint(now);
  run();
}
function run() {
  if (!frame && seen && FRAME[animation] && !calm.matches) frame = requestAnimationFrame(tick);
}

function apply() {
  const chosen = Object.fromEntries(new FormData(sheet));
  const light = chosen.look === "light";
  animation = chosen.animation;
  root.dataset.look = chosen.look;
  document.querySelector('meta[name="theme-color"]').content = light ? "#eef1f3" : "#0a1210";
  paletteName.textContent = sheet.querySelector("[name=palette]:checked").getAttribute("aria-label");
  backdrop.set({ colours: (light ? LIGHT_PALETTES : PALETTES)[chosen.palette], animation, dim: Number(chosen.dim) });
  paint(performance.now());
  run();
}

function measure() {
  const width = Math.min(1600, Math.round(home.clientWidth * Math.min(2, devicePixelRatio)));
  if (width === canvas.width) return;
  canvas.width = width;
  canvas.height = Math.round((width * 9) / 16);
  paint(performance.now());
}

sheet.elements.look.value = matchMedia("(prefers-color-scheme: light)").matches ? "light" : "dark";
sheet.hidden = false;
sheet.addEventListener("change", (event) => {
  if (event.target.name === "animation") began = performance.now();
  apply();
});
apply();
new ResizeObserver(measure).observe(home);
new IntersectionObserver(([entry]) => {
  seen = entry.isIntersecting;
  run();
}).observe(home);
calm.addEventListener("change", apply);

// ---- the focus follows the pointer, as it follows the remote on the TV

const spheres = [...home.querySelectorAll(".sphere")];
const focus = (sphere) => spheres.forEach((other) => other.classList.toggle("on", other === sphere));
focus(spheres[0]);
for (const sphere of spheres) for (const type of ["pointerenter", "pointerdown"]) sphere.addEventListener(type, () => focus(sphere));

// ---- the visitor's own time

const clock = document.getElementById("clock"), date = document.getElementById("date");
function time() {
  const now = new Date();
  clock.textContent = now.toLocaleTimeString(root.lang === "fr" ? "fr-FR" : "en-GB", { hour: "2-digit", minute: "2-digit" });
  const day = now.toLocaleDateString(root.lang === "fr" ? "fr-FR" : "en-GB", { weekday: "long", day: "numeric", month: "long" });
  date.textContent = day[0].toUpperCase() + day.slice(1).replace(",", "");
}
time();
setInterval(time, 10_000);

// ---- the air

const air = document.getElementById("air"), co2 = document.getElementById("co2");
const ppm = document.getElementById("ppm"), verdict = document.getElementById("verdict");
co2.hidden = false;
co2.addEventListener("input", () => {
  const stale = Number(co2.value) >= 1000;
  ppm.textContent = co2.value;
  co2.setAttribute("aria-valuetext", `${co2.value} ppm`);
  if (air.classList.toggle("stale", stale) !== (verdict.textContent === air.dataset.stale)) verdict.textContent = stale ? air.dataset.stale : air.dataset.fine;
});
