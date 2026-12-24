// Whether a site still has what 鼠兜 asks of it, by its own document:
//
//   node contract/check.ts forum http://localhost:5183/api/v1/openapi.json
//   node contract/check.ts forum <the same> --to ../mousehole/test/mousepocket
//
// The second puts broken.ts and the contract into the site's tests, with what the app can do without
// and this call never had.
import { copyFileSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { ABSENT, broken, type Contract, type Document } from "./broken.ts";

const [site, address, , to] = process.argv.slice(2);
if (!site || !address) throw new Error("node contract/check.ts forum|clock <openapi.json> [--to <folder>]");
const contract = JSON.parse(readFileSync(join(import.meta.dirname, `${site}.json`), "utf8")) as Contract;
const problems = broken(contract, (await (await fetch(address)).json()) as Document);
const matters = problems.filter((p) => !p.endsWith(ABSENT));
console.log(`${contract.calls.length} calls, ${matters.length} broken`);
for (const problem of matters) console.log(`  ${problem}`);
if (matters.length > 0) process.exitCode = 1;
if (to) {
  mkdirSync(to, { recursive: true });
  copyFileSync(join(import.meta.dirname, "broken.ts"), join(to, "broken.ts"));
  writeFileSync(join(to, "contract.json"), `${JSON.stringify({ absent: problems.filter((p) => !matters.includes(p)), ...contract }, null, 2)}\n`);
}
