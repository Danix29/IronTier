import { Hono } from "hono";
import { type AppEnv, limit } from "./auth";

const LATEST = "https://github.com/Danix29/IronTier/releases/latest/download";
const APK = `${LATEST}/irontier.apk`;
const PUBLISHED_TTL_MS = 300_000;
const MISSING_TTL_MS = 30_000;
const TIMEOUT_MS = 5_000;

/** What was found out last. The Cache API does nothing on workers.dev, so each instance remembers it by itself. */
let known = { isPublished: false, until: 0 };

/** The first redirection only points to the latest version; the second one means that its APK exists. */
async function findOut(): Promise<boolean> {
  let url = new URL(APK);
  for (let hop = 0; hop < 2; hop++) {
    const response = await fetch(url.href, { method: "HEAD", redirect: "manual", signal: AbortSignal.timeout(TIMEOUT_MS) });
    if (response.status === 404) return false;
    const next = response.headers.get("location");
    if (response.status !== 302 || !next) throw new Error(`GitHub answered ${response.status}`);
    url = new URL(next, url);
    if (hop === 0 && url.origin !== "https://github.com") throw new Error("the redirection leaves GitHub");
  }
  return true;
}

async function isPublished(): Promise<boolean> {
  if (Date.now() < known.until) return known.isPublished;
  // Without an answer, whatever was true before is the best guess.
  const isPublished = await findOut().catch(() => known.isPublished);
  known = { isPublished, until: Date.now() + (isPublished ? PUBLISHED_TTL_MS : MISSING_TTL_MS) };
  return isPublished;
}

/** Links that never change, for the QR of the app and for the app itself, wherever its versions end up being. */
export const download = new Hono<AppEnv>()
  .use("/android/*", async (c, next) => {
    await limit(c.env.LIMIT_IP, c.req.header("cf-connecting-ip") ?? "unknown");
    c.header("cache-control", "no-store");
    await next();
  })
  .get("/android", async (c) => c.redirect((await isPublished()) ? APK : "/?pronto", 302))
  // Number, size and checksum of the latest version, with which the app decides whether to update itself.
  .get("/android/version", (c) => c.redirect(`${LATEST}/irontier.json`, 302))
  // ML-DSA-65 signature of that file. The app installs nothing without it.
  .get("/android/signature", (c) => c.redirect(`${LATEST}/irontier.json.sig`, 302));
