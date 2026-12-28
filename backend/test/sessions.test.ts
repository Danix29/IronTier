import { env } from "cloudflare:test";
import { describe, expect, it, vi } from "vitest";
import { befriend, Client, errorOf, session, settings, webp } from "./client";

interface Feed {
  sessions: { userId: string; id: number; name: string; title: string; hasPhoto: boolean; location: unknown; gymVerified: boolean }[];
}

async function friends(privacy: object = {}): Promise<[Client, Client]> {
  const [ana, luis] = await Promise.all([Client.registered("Ana"), Client.registered("Luis")]);
  await befriend(ana, luis);
  await ana.send("PUT", "/v1/me", settings(privacy));
  return [ana, luis];
}

const photoPath = (owner: Client) => `/v1/users/${owner.id}/sessions/${session().id}/photo`;
const uploadPath = `/v1/sessions/${session().id}/photo`;

describe("feed", () => {
  it("shows friends' sessions as text, newest first", async () => {
    const [ana, luis] = await friends();
    await ana.send("POST", "/v1/sessions", session({ id: 1, title: "Pierna", completedAt: Date.now() - 86_400_000 }));
    expect((await ana.send("POST", "/v1/sessions", session({ id: 2 }))).status).toBe(204);

    const { sessions } = await luis.get<Feed>("/v1/feed");

    expect(sessions.map((item) => item.title)).toEqual(["Torso", "Pierna"]);
    expect(sessions[0]).toEqual({
      userId: ana.id,
      name: "Ana",
      id: 2,
      title: "Torso",
      completedAt: expect.any(Number),
      durationSeconds: 3_600,
      sets: 2,
      volumeKg: 1_280,
      records: 1,
      gymVerified: true,
      location: null,
      hasPhoto: false,
    });
  });

  it("includes one's own sessions but never a stranger's", async () => {
    const [ana] = await friends();
    const stranger = await Client.registered("Eva");
    await ana.send("POST", "/v1/sessions", session());

    expect((await ana.get<Feed>("/v1/feed")).sessions).toHaveLength(1);
    expect((await stranger.get<Feed>("/v1/feed")).sessions).toEqual([]);
  });

  it("does not show anything to who has only sent a request", async () => {
    const [ana] = await friends();
    const eva = await Client.registered("Eva");
    await eva.send("POST", "/v1/friends", { code: ana.friendCode });
    await ana.send("POST", "/v1/sessions", session());

    expect((await eva.get<Feed>("/v1/feed")).sessions).toEqual([]);
  });

  it("accepts sessions without a title", async () => {
    const [ana] = await friends();
    expect((await ana.send("POST", "/v1/sessions", session({ title: "" }))).status).toBe(204);
  });

  it("replaces a session uploaded twice", async () => {
    const [ana, luis] = await friends();
    await ana.send("POST", "/v1/sessions", session());
    await ana.send("POST", "/v1/sessions", session({ title: "Torso A" }));

    expect((await luis.get<Feed>("/v1/feed")).sessions.map((item) => item.title)).toEqual(["Torso A"]);
  });

  it("pages by date", async () => {
    const [ana, luis] = await friends();
    const now = Date.now();
    for (let i = 1; i <= 3; i++) await ana.send("POST", "/v1/sessions", session({ id: i, completedAt: now - i * 1_000 }));

    const { sessions } = await luis.get<Feed>(`/v1/feed?before=${now - 1_000}`);

    expect(sessions.map((item) => item.id)).toEqual([2, 3]);
    expect((await luis.send("GET", "/v1/feed?before=abc")).status).toBe(400);
  });

  it("supports conditional requests", async () => {
    const [ana] = await friends();
    const etag = (await ana.send("GET", "/v1/feed")).headers.get("etag")!;

    expect((await ana.send("GET", "/v1/feed", undefined, { headers: { "if-none-match": etag } })).status).toBe(304);
  });

  it("keeps only the latest sessions of each user", async () => {
    const [ana] = await friends();
    const insert = env.DB.prepare(
      "INSERT INTO sessions (user_id, id, title, completed_at, duration_seconds, sets, volume_kg, records, gym_verified) VALUES (?, ?, 'x', ?, 1, 1, 1, 0, 1)",
    );
    await env.DB.batch(Array.from({ length: 60 }, (_, i) => insert.bind(ana.id, i + 1, i + 1)));

    await ana.send("POST", "/v1/sessions", session());

    const row = await env.DB.prepare("SELECT count(*) AS count, min(id) AS oldest FROM sessions WHERE user_id = ?").bind(ana.id).first();
    expect(row).toEqual({ count: 60, oldest: 2 });
  });
});

describe("session privacy", () => {
  it("never stores a hidden location, even if the app sends it", async () => {
    const [ana, luis] = await friends();
    await ana.send("POST", "/v1/sessions", session({ location: { latitude: 40.5, longitude: -3.4 } }));

    expect((await luis.get<Feed>("/v1/feed")).sessions[0]).toMatchObject({ gymVerified: true, location: null });
    expect(await env.DB.prepare("SELECT latitude, longitude FROM sessions WHERE user_id = ?").bind(ana.id).first()).toEqual({
      latitude: null,
      longitude: null,
    });
  });

  it("shares it when the user allows it, and forgets it when they change their mind", async () => {
    const [ana, luis] = await friends({ hideLocation: false });
    await ana.send("POST", "/v1/sessions", session({ location: { latitude: 40.5, longitude: -3.4 } }));
    expect((await luis.get<Feed>("/v1/feed")).sessions[0]!.location).toEqual({ latitude: 40.5, longitude: -3.4 });

    await ana.send("PUT", "/v1/me", settings());

    expect((await luis.get<Feed>("/v1/feed")).sessions[0]!.location).toBeNull();
  });

  it("accepts nothing while invisible and hides what was there", async () => {
    const [ana, luis] = await friends();
    await ana.send("POST", "/v1/sessions", session());
    await ana.send("PUT", "/v1/me", settings({ invisible: true }));

    const response = await ana.send("POST", "/v1/sessions", session({ id: 9 }));

    expect([response.status, await errorOf(response)]).toEqual([403, "invisible"]);
    expect((await luis.get<Feed>("/v1/feed")).sessions).toEqual([]);
    expect((await luis.send("GET", `/v1/users/${ana.id}/sessions/${session().id}/ghost`)).status).toBe(404);
  });

  it("takes a session from a phone whose clock is ahead as if it had just finished", async () => {
    const [ana, luis] = await friends();
    expect((await ana.send("POST", "/v1/sessions", session({ completedAt: Date.now() + 3_600_000 }))).status).toBe(204);

    const [shared] = (await luis.get<{ sessions: { completedAt: number }[] }>("/v1/feed")).sessions;
    expect(Math.abs(shared!.completedAt - Date.now())).toBeLessThan(5_000);
  });

  it("deletes a session on request", async () => {
    const [ana, luis] = await friends();
    await ana.send("POST", "/v1/sessions", session());

    expect((await ana.send("DELETE", `/v1/sessions/${session().id}`)).status).toBe(204);
    expect((await luis.get<Feed>("/v1/feed")).sessions).toEqual([]);
  });

  it.each([
    ["an impossible load", { exercises: [{ exerciseId: "x", name: "x", sets: [{ weightKg: 5_000, reps: 1, seconds: 0, rir: 0, oneRepMaxKg: null }] }] }],
    ["no exercises", { exercises: [] }],
    ["an unexpected field", { bodyWeightKg: 80 }],
  ])("rejects %s", async (_, overrides) => {
    const [ana] = await friends();
    expect((await ana.send("POST", "/v1/sessions", session(overrides))).status).toBe(400);
  });
});

describe("ghost", () => {
  it("brings the whole session in one small response", async () => {
    const [ana, luis] = await friends();
    await ana.send("POST", "/v1/sessions", session());

    const response = await luis.send("GET", `/v1/users/${ana.id}/sessions/${session().id}/ghost`);
    const text = await response.text();

    expect(JSON.parse(text)).toEqual({ title: "Torso", completedAt: expect.any(Number), exercises: session().exercises });
    expect(text.length).toBeLessThan(2_048);
  });

  it("is only for friends", async () => {
    const [ana] = await friends();
    const stranger = await Client.registered("Eva");
    await ana.send("POST", "/v1/sessions", session());

    expect((await stranger.send("GET", `/v1/users/${ana.id}/sessions/${session().id}/ghost`)).status).toBe(404);
  });
});

describe("photos", () => {
  it("are stored for 48 hours and downloaded on demand", async () => {
    const [ana, luis] = await friends({ sharePhotos: true });
    await ana.send("POST", "/v1/sessions", session());

    expect((await ana.send("PUT", uploadPath, webp())).status).toBe(204);

    expect((await luis.get<Feed>("/v1/feed")).sessions[0]!.hasPhoto).toBe(true);
    const response = await luis.send("GET", photoPath(ana));
    expect(response.headers.get("content-type")).toBe("image/webp");
    expect(new Uint8Array(await response.arrayBuffer())).toEqual(webp());
    const { keys } = await env.EPHEMERAL_PHOTOS.list({ prefix: ana.id });
    const hours = (keys[0]!.expiration! * 1_000 - Date.now()) / 3_600_000;
    expect(hours).toBeGreaterThan(47.9);
    expect(hours).toBeLessThanOrEqual(48.1);
  });

  it("are rejected unless the user shares photos", async () => {
    const [ana] = await friends();
    await ana.send("POST", "/v1/sessions", session());

    const response = await ana.send("PUT", uploadPath, webp());

    expect([response.status, await errorOf(response)]).toEqual([403, "photos_disabled"]);
  });

  it("need a session of their own", async () => {
    const [ana] = await friends({ sharePhotos: true });
    expect((await ana.send("PUT", uploadPath, webp())).status).toBe(404);
  });

  it.each([
    ["EXIF metadata", webp([["VP8X", 10], ["VP8 ", 32], ["EXIF", 20]]), 400],
    ["XMP metadata", webp([["VP8X", 10], ["VP8 ", 32], ["XMP ", 20]]), 400],
    ["no image", webp([["VP8X", 10]]), 400],
    ["an empty image", webp([["VP8 ", 0]]), 400],
    ["something else dressed as an image", webp([["VP8 ", 32, [0x3c, 0x68, 0x74, 0x6d, 0x6c, 0x3e]]]), 400],
    ["something else dressed as a lossless image", webp([["VP8L", 32, [0x3c]]]), 400],
    ["two images", webp([["VP8 ", 32], ["VP8 ", 32]]), 400],
    ["an extended header of the wrong size", webp([["VP8X", 30], ["VP8 ", 32]]), 400],
    ["an extended header out of place", webp([["VP8 ", 32], ["VP8X", 10]]), 400],
    ["the EXIF flag", webp([["VP8X", 10, [0x08]], ["VP8 ", 32]]), 400],
    ["the animation flag", webp([["VP8X", 10, [0x02]], ["VP8 ", 32]]), 400],
    ["transparency nobody announced", webp([["VP8X", 10], ["ALPH", 40], ["VP8 ", 32]]), 400],
    ["a truncated file", webp().slice(0, 30), 400],
    ["another format", new TextEncoder().encode("\u0089PNG not a webp at all"), 400],
    ["more than 80 KB", webp([["VP8 ", 81_920]]), 413],
  ])("are rejected with %s", async (_, bytes, status) => {
    const [ana] = await friends({ sharePhotos: true });
    await ana.send("POST", "/v1/sessions", session());

    expect((await ana.send("PUT", uploadPath, bytes)).status).toBe(status);
  });

  it.each([
    ["lossless", webp([["VP8L", 32]])],
    ["extended", webp([["VP8X", 10], ["VP8 ", 32]])],
    ["transparent", webp([["VP8X", 10, [0x10]], ["ALPH", 40], ["VP8 ", 32]])],
  ])("accept %s images", async (_, bytes) => {
    const [ana] = await friends({ sharePhotos: true });
    await ana.send("POST", "/v1/sessions", session());

    expect((await ana.send("PUT", uploadPath, bytes)).status).toBe(204);
  });

  it("accept exactly 80 KB", async () => {
    const [ana] = await friends({ sharePhotos: true });
    await ana.send("POST", "/v1/sessions", session());

    expect((await ana.send("PUT", uploadPath, webp([["VP8 ", 81_920 - 20]]))).status).toBe(204);
  });

  it("are only for friends", async () => {
    const [ana] = await friends({ sharePhotos: true });
    const stranger = await Client.registered("Eva");
    await ana.send("POST", "/v1/sessions", session());
    await ana.send("PUT", uploadPath, webp());

    expect((await stranger.send("GET", photoPath(ana))).status).toBe(404);
  });

  it.each([
    ["stops sharing them", (ana: Client) => ana.send("PUT", "/v1/me", settings())],
    ["deletes the session", (ana: Client) => ana.send("DELETE", `/v1/sessions/${session().id}`)],
    ["deletes the account", (ana: Client) => ana.send("DELETE", "/v1/me")],
  ])("are erased when the user %s", async (_, action) => {
    const [ana, luis] = await friends({ sharePhotos: true });
    await ana.send("POST", "/v1/sessions", session());
    await ana.send("PUT", uploadPath, webp());

    await action(ana);

    expect((await luis.send("GET", photoPath(ana))).status).toBe(404);
    expect((await env.EPHEMERAL_PHOTOS.list({ prefix: ana.id })).keys).toEqual([]);
  });

  it("are out of reach as soon as sharing is off, whatever is left behind", async () => {
    const [ana, luis] = await friends({ sharePhotos: true });
    await ana.send("POST", "/v1/sessions", session());
    await ana.send("PUT", uploadPath, webp());

    // As if an upload under way had finished after the change.
    await env.DB.prepare("UPDATE users SET share_photos = 0 WHERE id = ?").bind(ana.id).run();

    expect((await luis.send("GET", photoPath(ana))).status).toBe(404);
    expect((await luis.get<Feed>("/v1/feed")).sessions[0]!.hasPhoto).toBe(false);
    // Turning it off once more erases them, even if the server thought that it already was.
    await ana.send("PUT", "/v1/me", settings());
    await ana.send("PUT", "/v1/me", settings({ sharePhotos: true }));
    expect((await luis.send("GET", photoPath(ana))).status).toBe(404);
    expect((await env.EPHEMERAL_PHOTOS.list({ prefix: ana.id })).keys).toEqual([]);
  });

  it("never go over ten at once, also when they arrive together", async () => {
    const [ana] = await friends({ sharePhotos: true });
    const ids = Array.from({ length: 12 }, (_, index) => index + 1);
    for (const id of ids) await ana.send("POST", "/v1/sessions", session({ id }));
    await env.DB.prepare("UPDATE sessions SET photo_expires_at = ? WHERE user_id = ? AND id <= 8").bind(Date.now() + 60_000, ana.id).run();

    const answers = await Promise.all([9, 10, 11, 12].map((id) => ana.send("PUT", `/v1/sessions/${id}/photo`, webp())));

    expect(answers.map((answer) => answer.status).sort()).toEqual([204, 204, 409, 409]);
    expect((await env.EPHEMERAL_PHOTOS.list({ prefix: ana.id })).keys).toHaveLength(2);
  });

  it("are written once, however many times the answer is lost", async () => {
    const [ana] = await friends({ sharePhotos: true });
    await ana.send("POST", "/v1/sessions", session());
    const put = vi.spyOn(Object.getPrototypeOf(env.EPHEMERAL_PHOTOS), "put");

    expect((await ana.send("PUT", uploadPath, webp())).status).toBe(204);
    expect((await ana.send("PUT", uploadPath, webp())).status).toBe(204);

    expect(put).toHaveBeenCalledTimes(1);
    vi.restoreAllMocks();
  });

  it("can be sent again when they could not be stored", async () => {
    const [ana, luis] = await friends({ sharePhotos: true });
    await ana.send("POST", "/v1/sessions", session());
    vi.spyOn(Object.getPrototypeOf(env.EPHEMERAL_PHOTOS), "put").mockRejectedValueOnce(new Error("no quota"));

    expect((await ana.send("PUT", uploadPath, webp())).status).toBe(500);
    vi.restoreAllMocks();
    expect((await luis.get<Feed>("/v1/feed")).sessions[0]!.hasPhoto).toBe(false);
    expect((await ana.send("PUT", uploadPath, webp())).status).toBe(204);
    expect((await luis.send("GET", photoPath(ana))).status).toBe(200);
  });

  it("do not multiply by changing account", async () => {
    const accounts = await Promise.all([friends({ sharePhotos: true }), friends({ sharePhotos: true })]);
    const statuses: number[] = [];
    for (let i = 0; i < 14; i++) {
      const account = accounts[i % 2]![0];
      account.ip = accounts[0]![0].ip;
      statuses.push((await account.send("PUT", uploadPath, webp())).status);
    }
    expect([statuses[0], statuses.at(-1)]).toEqual([404, 429]);
  });

  it("survive a second upload of the session text", async () => {
    const [ana, luis] = await friends({ sharePhotos: true });
    await ana.send("POST", "/v1/sessions", session());
    await ana.send("PUT", uploadPath, webp());
    await ana.send("POST", "/v1/sessions", session());

    expect((await luis.get<Feed>("/v1/feed")).sessions[0]!.hasPhoto).toBe(true);
  });
});
