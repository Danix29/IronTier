// Joins what Kotlin compiled and Preact into the only script of the web app, next to its static files.
import { build } from "esbuild";
import { stat } from "node:fs/promises";

const outfile = new URL("../backend/public/app/irontier.js", import.meta.url);

await build({
  entryPoints: [new URL("build/compileSync/js/main/productionExecutable/kotlin/IronTier-web.mjs", import.meta.url).pathname.replace(/^\/([A-Z]:)/, "$1")],
  outfile: outfile.pathname.replace(/^\/([A-Z]:)/, "$1"),
  bundle: true,
  minify: true,
  format: "esm",
  target: ["safari16.4", "chrome110"],
  // Kotlin compiles outside this folder's reach, so Preact is looked for here.
  nodePaths: [new URL("node_modules", import.meta.url).pathname.replace(/^\/([A-Z]:)/, "$1")],
  legalComments: "none",
  logLevel: "warning",
});
console.log(`irontier.js: ${Math.round((await stat(outfile)).size / 1024)} KB`);
