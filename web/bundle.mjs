// Builds the folder that the backend serves in /app: the static files, and what Kotlin compiled and Preact in one script.
import { build } from "esbuild";
import { createHash } from "node:crypto";
import { mkdir, readFile, writeFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";

const path = (relative) => fileURLToPath(new URL(relative, import.meta.url));
const output = (name) => path(`../backend/public/app/${name}`);

await mkdir(output(""), { recursive: true });
await build({
  entryPoints: [path("build/compileSync/js/main/productionExecutable/kotlin/IronTier-web.mjs")],
  outfile: output("irontier.js"),
  bundle: true,
  minify: true,
  format: "esm",
  target: ["safari16.4", "chrome110"],
  // Kotlin compiles outside this folder's reach, so Preact is looked for here.
  nodePaths: [path("node_modules")],
  legalComments: "none",
  logLevel: "warning",
});

const script = await readFile(output("irontier.js"));
const hash = createHash("sha256").update(script);
for (const name of ["index.html", "app.css", "app.webmanifest"]) {
  const content = await readFile(path(`static/${name}`));
  hash.update(content);
  await writeFile(output(name), content);
}
const worker = await readFile(path("static/sw.js"), "utf8");
hash.update(worker);
for (const name of ["display.woff2", "text.woff2", "bold.woff2", "icon-180.png", "icon-192.png"]) hash.update(await readFile(path(`../backend/public/${name}`)));
await writeFile(output("sw.js"), worker.replace("__VERSION__", hash.digest("hex").slice(0, 12)));
console.log(`irontier.js: ${Math.round(script.length / 1024)} KB`);
