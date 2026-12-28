import { Hono } from "hono";
import { etag } from "hono/etag";
import { routePath } from "hono/route";
import { accounts } from "./accounts";
import { type AppEnv, forgetOldSignatures, limit, readBody } from "./auth";
import { download } from "./download";
import { ApiError } from "./errors";
import { addUpReports, gyms } from "./gyms";
import { MAX_PHOTO_BYTES } from "./photos";
import { rooms } from "./rooms";
import { sessions } from "./sessions";

export { LiveRoom } from "./room";

const MAX_JSON_BYTES = 32 * 1024;

const CACHED = ["/friends", "/feed", "/users/*", "/gyms/*"];

const v1 = new Hono<AppEnv>()
  .use(async (c, next) => {
    await limit(c.env.LIMIT_IP, c.req.header("cf-connecting-ip") ?? "unknown");
    await next();
  })
  .use(async (c, next) => {
    const isPhoto = c.req.method === "PUT" && c.req.path.endsWith("/photo");
    return readBody(isPhoto ? MAX_PHOTO_BYTES : MAX_JSON_BYTES)(c, next);
  })
  // Weak, because Cloudflare compresses the response afterwards and would weaken a strong one anyway.
  .on("GET", CACHED, etag({ weak: true }))
  .on("GET", CACHED, async (c, next) => {
    await next();
    c.header("cache-control", "private, no-cache");
  })
  // Registers the authentication that also protects the routes below.
  .route("/", accounts)
  .route("/", sessions)
  .route("/", rooms)
  .route("/", gyms);

const app = new Hono<AppEnv>()
  .use(async (c, next) => {
    await next();
    // The answer that opens a socket cannot be changed.
    if (c.res.status === 101) return;
    c.header("x-content-type-options", "nosniff");
    c.header("referrer-policy", "no-referrer");
    if (!c.res.headers.has("cache-control")) c.header("cache-control", "no-store");
  })
  .get("/health", (c) => c.json({ status: "ok" }))
  .route("/", download)
  .route("/v1", v1)
  .notFound((c) => c.json({ error: "not_found" }, 404))
  .onError((error, c) => {
    if (error instanceof ApiError) return c.json({ error: error.code, ...error.details }, error.status);
    console.error(JSON.stringify({ event: "unhandled_error", method: c.req.method, route: routePath(c), message: error.message }));
    return c.json({ error: "internal" }, 500);
  });

export default {
  fetch: app.fetch,
  /** Every night, with the gyms closed. */
  async scheduled(_event, env): Promise<void> {
    await env.DB.batch([forgetOldSignatures(env.DB), ...addUpReports(env.DB)]);
  },
} satisfies ExportedHandler<Env>;
