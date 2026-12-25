// Puts the schools' emblems on white, as the app shows them (ui/Parts.kt), in place: two thirds of what they take is how
// see-through each part is. With sharp from a checkout of 鼠洞:
//
//   node scripts/logos.mjs ../mousehole <emblem.webp>...
import { readFileSync, writeFileSync } from "node:fs";
import { createRequire } from "node:module";
import { resolve } from "node:path";

const [forum, ...files] = process.argv.slice(2);
const sharp = createRequire(resolve(forum, "package.json"))("sharp");
for (const file of files) {
  writeFileSync(file, await sharp(readFileSync(file)).flatten({ background: "#ffffff" }).webp({ quality: 65, effort: 6, smartSubsample: true }).toBuffer());
}
