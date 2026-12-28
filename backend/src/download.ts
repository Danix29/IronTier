import { Hono } from "hono";
import { type AppEnv, limit } from "./auth";

const APK = "https://github.com/Danix29/IronTier/releases/latest/download/irontier.apk";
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

/** A link that never changes, for the QR of the app, wherever the APK ends up being. */
export const download = new Hono<AppEnv>().get("/android", async (c) => {
  await limit(c.env.LIMIT_IP, c.req.header("cf-connecting-ip") ?? "unknown");
  const target = (await isPublished().catch(() => false)) ? APK : "/?pronto";
  c.header("cache-control", "no-store");
  return c.redirect(target, 302);
});
