import { Hono } from "hono";
import { type AppEnv, limit, limitByIp, parse } from "./auth";
import { randomCode } from "./codes";
import { ApiError } from "./errors";
import { roomCode } from "./schemas";

const CODE_ATTEMPTS = 5;

export const rooms = new Hono<AppEnv>()
  .post("/rooms", async (c) => {
    await limit(c.env.LIMIT_SENSITIVE, `room:${c.get("user").id}`);
    await limitByIp(c, c.env.LIMIT_SENSITIVE, "room");
    for (let attempt = 0; attempt < CODE_ATTEMPTS; attempt++) {
      const code = randomCode(6);
      if (await c.env.ROOMS.getByName(code).open()) return c.json({ code }, 201);
    }
    throw new ApiError(503, "unavailable");
  })

  .get("/rooms/:code/socket", async (c) => {
    if (c.req.header("upgrade")?.toLowerCase() !== "websocket") throw new ApiError(426, "websocket_required");
    const user = c.get("user");
    await limit(c.env.LIMIT_SENSITIVE, `join:${user.id}`);
    await limitByIp(c, c.env.LIMIT_JOIN_IP, "join");
    const code = parse(roomCode, c.req.param("code"));
    return c.env.ROOMS.getByName(code).fetch("https://room/", {
      headers: { upgrade: "websocket", "x-user-id": user.id, "x-user-name": encodeURIComponent(user.name) },
    });
  });
