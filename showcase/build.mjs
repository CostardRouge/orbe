// Puts Orbe's showcase together: one page in two languages, published on GitHub Pages.
//   node showcase/build.mjs            writes showcase/build/
//   node showcase/build.mjs --serve    the same, then serves it on http://localhost:4350/orbe/
// The captures and the social picture are docs/orbe/'s, copied at build time: no second copy to forget.

import { cp, mkdir, readFile, rm, writeFile } from "node:fs/promises";
import { createServer } from "node:http";
import { dirname, extname, join, normalize } from "node:path";
import { fileURLToPath } from "node:url";
import { en, fr } from "./strings.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const root = join(here, "..");
const out = join(here, "build");
const SITE = "https://costardrouge.github.io/orbe/";

const missing = Object.keys(en).filter((key) => !(key in fr)).concat(Object.keys(fr).filter((key) => !(key in en)));
if (missing.length) throw new Error(`Only in one language: ${missing.join(", ")}`);

/** The spheres, in SphereGrid's airy rows: 5, 4, 5. */
const ROWS = [
  [["jellyfin", "Jellyfin"], ["youtube", "YouTube"], ["spotify", "Spotify"], ["francetv", "france.tv"], ["m6", "M6+"]],
  [["arte", "ARTE"], ["tv", "TV"], ["metube", "MeTube"], ["air", ""]],
  [["airplay", "AirPlay Status"], ["ambilight", "Ambilight Suite"], ["aurora", "Aurora"], ["guide", ""], ["moments", "Moments"]],
];

const radio = (name, value, label, checked, inner = `<span>${label}</span>`) =>
  `<label><input type="radio" name="${name}" value="${value}" aria-label="${label}"${checked ? " checked" : ""}>${inner}</label>`;

const template = await readFile(join(here, "index.html"), "utf8");
await rm(out, { recursive: true, force: true });
await mkdir(join(out, "fr"), { recursive: true });
await mkdir(join(out, "screens"));
for (const name of ["site.css", "site.js", "backdrop.js", "icon.svg", "icons", "fonts"]) await cp(join(here, name), join(out, name), { recursive: true });
for (const name of ["control-center", "settings-background", "sidebar"]) await cp(join(root, "docs/orbe", `${name}.jpg`), join(out, "screens", `${name}.jpg`));
await cp(join(root, "docs/orbe/social-preview.jpg"), join(out, "og.jpg"));

for (const [lang, strings] of [["en", en], ["fr", fr]]) {
  const french = lang === "fr";
  const url = french ? `${SITE}fr/` : SITE;
  const back = french ? "../" : "";
  // French sets a space before these signs, and a line must not break there.
  const words = Object.fromEntries(Object.entries(strings).map(([key, text]) => [key, french && typeof text === "string" ? text.replace(/ (?=[:;!?»%])/g, "\u00a0") : text]));
  const values = {
    ...words, lang, url,
    site: SITE,
    root: back,
    other: french ? "en" : "fr",
    otherHref: french ? "../" : "fr/",
    locale: french ? "fr_FR" : "en_GB",
    spheres: ROWS.map((row) => `<div>${row.map(([icon, name]) => `<span class="sphere"><img src="${back}icons/${icon}.webp" width="160" height="160" alt=""><small>${name || strings.appNames[icon]}</small></span>`).join("")}</div>`).join(""),
    palettes: strings.paletteNames.map((name, i) => radio("palette", i, name, i === 3, `<span class="swatch p${i}"></span>`)).join(""),
    animations: Object.entries(strings.animationNames).map(([value, name]) => radio("animation", value, name, value === "aurora")).join(""),
    dims: [0, 20, 40, 60].map((dim) => radio("dim", dim, `${dim}${french ? "\u00a0" : ""}%`, dim === 0)).join(""),
    looks: Object.entries(strings.lookNames).map(([value, name]) => radio("look", value, name, value === "dark")).join(""),
    // "<" is escaped so that no text can close the script it is written in.
    jsonld: JSON.stringify({ "@context": "https://schema.org", "@type": "SoftwareApplication", name: "Orbe", url, inLanguage: lang, description: words.description, applicationCategory: "UtilitiesApplication", operatingSystem: "Android TV 8.0", image: `${SITE}og.jpg`, license: "https://opensource.org/licenses/MIT", isAccessibleForFree: true, offers: { "@type": "Offer", price: "0", priceCurrency: "EUR" }, author: { "@type": "Person", name: "Steeve Pommier" } }).replaceAll("<", "\\u003c"),
  };
  const fill = (text) => text.replace(/\{\{(\w+)\}\}/g, (_, key) => {
    if (typeof values[key] !== "string") throw new Error(`The page asks for {{${key}}}, which nothing gives`);
    return values[key];
  });
  // Twice: a text may itself ask for the way back to the root.
  await writeFile(join(out, french ? "fr" : "", "index.html"), fill(fill(template)));
}
await writeFile(join(out, "sitemap.xml"), `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n  <url><loc>${SITE}</loc></url>\n  <url><loc>${SITE}fr/</loc></url>\n</urlset>\n`);
console.log("showcase/build/ written");

if (process.argv.includes("--serve")) {
  const types = { ".html": "text/html; charset=utf-8", ".css": "text/css", ".js": "text/javascript", ".svg": "image/svg+xml", ".jpg": "image/jpeg", ".webp": "image/webp", ".woff2": "font/woff2", ".txt": "text/plain; charset=utf-8", ".xml": "application/xml" };
  // Under the same path as on Pages, to catch a link that forgets it.
  createServer(async (request, response) => {
    const path = normalize(decodeURIComponent(new URL(request.url ?? "/", "http://localhost").pathname));
    if (!path.startsWith("/orbe/")) return response.writeHead(302, { location: "/orbe/" }).end();
    const file = join(out, path.slice("/orbe/".length), path.endsWith("/") ? "index.html" : "");
    const body = await readFile(file).catch(() => null);
    response.writeHead(body ? 200 : 404, { "content-type": types[extname(file)] ?? "application/octet-stream" }).end(body ?? "Not found");
  }).listen(4350, "127.0.0.1", () => console.log("http://localhost:4350/orbe/"));
}
