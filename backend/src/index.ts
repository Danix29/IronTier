import { Hono } from "hono";
import { etag } from "hono/etag";
import { routePath } from "hono/route";
import { accounts } from "./accounts";
import { type AppEnv, limit, readBody } from "./auth";
import { ApiError } from "./errors";
import { MAX_PHOTO_BYTES } from "./photos";
import { rooms } from "./rooms";
import { sessions } from "./sessions";

export { LiveRoom } from "./room";

const MAX_JSON_BYTES = 32 * 1024;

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
  .on("GET", ["/friends", "/feed", "/users/*"], etag({ weak: true }))
  .on("GET", ["/friends", "/feed", "/users/*"], async (c, next) => {
    await next();
    c.header("cache-control", "private, no-cache");
  })
  // Registers the authentication that also protects the routes below.
  .route("/", accounts)
  .route("/", sessions)
  .route("/", rooms);

const app = new Hono<AppEnv>()
  .get("/health", (c) => c.json({ status: "ok" }))
  .route("/v1", v1)
  .notFound((c) => c.json({ error: "not_found" }, 404))
  .onError((error, c) => {
    if (error instanceof ApiError) return c.json({ error: error.code, ...error.details }, error.status);
    console.error(JSON.stringify({ event: "unhandled_error", method: c.req.method, route: routePath(c), message: error.message }));
    return c.json({ error: "internal" }, 500);
  });

export default app;
