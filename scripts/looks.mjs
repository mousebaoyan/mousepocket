// Draws 鼠洞's avatar frames and backdrops, which are code there, into the app's assets, standing
// still. Run again when the forum has new ones, from a checkout of it that has been built:
//
//   node scripts/looks.mjs ../mousehole
import { mkdirSync, readdirSync, rmSync, writeFileSync } from "node:fs";
import { createRequire } from "node:module";
import { join, resolve } from "node:path";

const forum = resolve(process.argv[2] ?? "../mousehole");
const assets = resolve(import.meta.dirname, "../app/src/main/assets");
const require = createRequire(join(forum, "package.json"));
const { createServer } = await import(require.resolve("vite"));
const { createElement } = require("react");
const { renderToStaticMarkup } = require("react-dom/server");
const { chromium } = require("@playwright/test");
const sharp = require("sharp");

process.chdir(forum);
const vite = await createServer({ server: { middlewareMode: true }, appType: "custom", logLevel: "error" });
const { AvatarFrame } = await vite.ssrLoadModule("/app/components/frame.tsx");
const { Backdrop } = await vite.ssrLoadModule("/app/components/backdrop.tsx");
const { FRAMES, BACKGROUNDS } = await vite.ssrLoadModule("/server/modules/users/customization.ts");

for (const folder of ["frames", "backdrops"]) {
  rmSync(join(assets, folder), { recursive: true, force: true });
  mkdirSync(join(assets, folder), { recursive: true });
}
for (const key of FRAMES) {
  const svg = renderToStaticMarkup(createElement(AvatarFrame, { frame: { key, moving: false } }))
    .replace(/ class="[^"]*"/, ' xmlns="http://www.w3.org/2000/svg"')
    .replaceAll(/ (class|style)='[^']*'/g, "");
  writeFileSync(join(assets, "frames", `${key}.svg`), svg);
}

const styles = readdirSync(join(forum, "build/client/assets")).filter((f) => f.endsWith(".css"));
const browser = await chromium.launch();
const page = await browser.newPage({ viewport: { width: 360, height: 200 }, deviceScaleFactor: 2 });
await page.goto(`file://${join(forum, "build/client/assets", styles[0])}`);
for (const preset of BACKGROUNDS) {
  const drawn = renderToStaticMarkup(createElement(Backdrop, { background: { preset, moving: false }, place: "card" }));
  await page.setContent(
    `${styles.map((f) => `<link rel="stylesheet" href="file://${join(forum, "build/client/assets", f)}">`).join("")}
     <style>html,body{background:transparent!important;margin:0;overflow:hidden!important;scrollbar-gutter:auto!important}</style><div style="position:relative;width:360px;height:200px;overflow:hidden">${drawn}</div>`,
    { waitUntil: "load" },
  );
  const png = await page.screenshot({ omitBackground: true });
  await sharp(png).webp({ quality: 80, alphaQuality: 80 }).toFile(join(assets, "backdrops", `${preset}.webp`));
}
await browser.close();
await vite.close();
