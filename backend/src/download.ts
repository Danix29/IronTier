import { Hono } from "hono";
import { type AppEnv, limit } from "./auth";

const LATEST = "https://github.com/Danix29/IronTier/releases/latest/download";
const APK = `${LATEST}/irontier.apk`;
const CHECK_TTL_SECONDS = 300;

/** The first redirection only points to the latest version; the second one means that its APK exists. */
async function isPublished(): Promise<boolean> {
  let url = APK;
  for (let hop = 0; hop < 2; hop++) {
    const response = await fetch(url, { method: "HEAD", redirect: "manual", cf: { cacheTtl: CHECK_TTL_SECONDS } });
    const next = response.headers.get("location");
    if (response.status !== 302 || !next) return false;
    url = next;
  }
  return true;
}

/** Links that never change, for the QR of the app and for the app itself, wherever its versions end up being. */
export const download = new Hono<AppEnv>()
  .use("/android/*", async (c, next) => {
    await limit(c.env.LIMIT_IP, c.req.header("cf-connecting-ip") ?? "unknown");
    c.header("cache-control", "no-store");
    await next();
  })
  .get("/android", async (c) => c.redirect((await isPublished().catch(() => false)) ? APK : "/?pronto", 302))
  // Number, size and checksum of the latest version, with which the app decides whether to update itself.
  .get("/android/version", (c) => c.redirect(`${LATEST}/irontier.json`, 302));
