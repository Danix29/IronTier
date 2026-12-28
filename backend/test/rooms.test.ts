import { env, evictDurableObject, runDurableObjectAlarm, runInDurableObject, SELF } from "cloudflare:test";
import { describe, expect, it, vi } from "vitest";
import { Client, errorOf, settings } from "./client";

type Message = Record<string, unknown> & { t: string };

class Peer {
  readonly received: Message[] = [];
  closed: number | null = null;

  constructor(readonly socket: WebSocket) {
    socket.accept();
    socket.addEventListener("message", (event) => {
      if (event.data !== "pong") this.received.push(JSON.parse(event.data as string));
    });
    socket.addEventListener("close", (event) => {
      this.closed = event.code;
    });
  }

  send(message: unknown): void {
    this.socket.send(typeof message === "string" ? message : JSON.stringify(message));
  }

  waitFor(type: string): Promise<Message> {
    return vi.waitFor(() => {
      const found = this.received.find((message) => message.t === type);
      if (!found) throw new Error(`no "${type}" yet: ${JSON.stringify(this.received)}`);
      return found;
    });
  }
}

async function open(owner: Client): Promise<string> {
  const response = await owner.send("POST", "/v1/rooms");
  expect(response.status).toBe(201);
  return ((await response.json()) as { code: string }).code;
}

async function join(client: Client, code: string): Promise<Peer> {
  const path = `/v1/rooms/${code}/socket`;
  const response = await SELF.fetch(`https://api.test${path}`, {
    headers: { authorization: await client.authorization("GET", path, ""), upgrade: "websocket" },
  });
  expect(response.status).toBe(101);
  return new Peer(response.webSocket!);
}

const pair = () => Promise.all([Client.registered("Ana"), Client.registered("Luis")]);
const stubOf = (code: string) => env.ROOMS.get(env.ROOMS.idFromName(code));
const SET = { t: "set", ex: "bench_press", w: 82.5, r: 8, rir: 2, pr: false };

describe("room", () => {
  it("is not for who is invisible", async () => {
    const [ana, luis] = await pair();
    const code = await open(luis);
    await ana.send("PUT", "/v1/me", settings({ invisible: true }));

    const created = await ana.send("POST", "/v1/rooms");
    const joined = await ana.send("GET", `/v1/rooms/${code}/socket`, undefined, { headers: { upgrade: "websocket" } });

    expect([created.status, await errorOf(created)]).toEqual([403, "invisible"]);
    expect([joined.status, await errorOf(joined)]).toEqual([403, "invisible"]);
  });

  it("has a code of six unambiguous characters", async () => {
    expect(await open(await Client.registered())).toMatch(/^[2-9A-HJ-NP-Z]{6}$/);
  });

  it("tells who is inside and who comes and goes", async () => {
    const [ana, luis] = await pair();
    const code = await open(ana);
    const first = await join(ana, code);
    expect(await first.waitFor("here")).toEqual({ t: "here", m: [[ana.id, "Ana"]] });

    const second = await join(luis, code);

    expect((await second.waitFor("here")).m).toEqual(expect.arrayContaining([[ana.id, "Ana"], [luis.id, "Luis"]]));
    expect(await first.waitFor("join")).toEqual({ t: "join", u: luis.id, n: "Luis" });
    second.socket.close(1000);
    expect(await first.waitFor("left")).toEqual({ t: "left", u: luis.id });
  });

  it("broadcasts sets, records and rests to the others, signed by the server", async () => {
    const [ana, luis] = await pair();
    const code = await open(ana);
    const [first, second] = [await join(ana, code), await join(luis, code)];

    first.send({ ...SET, pr: true });
    first.send({ t: "rest", s: 90 });

    expect(await second.waitFor("set")).toEqual({ ...SET, pr: true, u: ana.id });
    expect(await second.waitFor("rest")).toEqual({ t: "rest", u: ana.id, s: 90 });
    expect(first.received.some((message) => message.t === "set")).toBe(false);
  });

  it("does not let anyone speak for another", async () => {
    const [ana, luis] = await pair();
    const code = await open(ana);
    const [first, second] = [await join(ana, code), await join(luis, code)];

    first.send({ ...SET, u: luis.id });

    expect(await second.waitFor("set")).toEqual({ ...SET, u: ana.id });
  });

  it("keeps working after hibernating", async () => {
    const [ana, luis] = await pair();
    const code = await open(ana);
    const [first, second] = [await join(ana, code), await join(luis, code)];
    await second.waitFor("here");

    await evictDurableObject(stubOf(code));
    first.send(SET);

    expect(await second.waitFor("set")).toMatchObject({ u: ana.id });
  });

  it("answers pings without waking up", async () => {
    const ana = await Client.registered();
    const peer = await join(ana, await open(ana));
    const pong = new Promise((resolve) => peer.socket.addEventListener("message", (event) => event.data === "pong" && resolve(true)));

    peer.send("ping");

    expect(await pong).toBe(true);
  });

  it("replaces the old connection of who comes back, without announcing it", async () => {
    const [ana, luis] = await pair();
    const code = await open(ana);
    const [witness, old] = [await join(ana, code), await join(luis, code)];
    await witness.waitFor("join");

    await join(luis, code);

    await vi.waitFor(() => expect(old.closed).toBe(4000));
    witness.send("ping");
    await new Promise((resolve) => setTimeout(resolve, 100));
    expect(witness.received.filter((message) => message.t === "left" || message.t === "join")).toHaveLength(1);
  });

  it.each(["not json", "{}", JSON.stringify({ t: "set" }), JSON.stringify({ ...SET, w: -1 }), "x".repeat(600)])(
    "ignores the invalid message %s",
    async (message) => {
      const [ana, luis] = await pair();
      const code = await open(ana);
      const [first, second] = [await join(ana, code), await join(luis, code)];

      first.send(message);
      first.send({ t: "rest", s: 60 });

      await second.waitFor("rest");
      expect(second.received.map((received) => received.t)).toEqual(["here", "rest"]);
    },
  );

  it("disconnects who floods it", async () => {
    const [ana] = await pair();
    const peer = await join(ana, await open(ana));

    for (let i = 0; i < 40; i++) peer.send({ t: "rest", s: 60 });

    await vi.waitFor(() => expect(peer.closed).toBe(1008));
  });

  it("tells the others that who floods it has gone, once", async () => {
    const [ana, luis] = await pair();
    const code = await open(ana);
    const [witness, flooder] = [await join(ana, code), await join(luis, code)];

    for (let i = 0; i < 40; i++) flooder.send({ t: "rest", s: 60 });

    expect(await witness.waitFor("left")).toEqual({ t: "left", u: luis.id });
    await new Promise((resolve) => setTimeout(resolve, 100));
    expect(witness.received.filter((message) => message.t === "left")).toHaveLength(1);
  });

  it("does not open once expired, even if its alarm has not run yet", async () => {
    const ana = await Client.registered();
    const code = await open(ana);
    await runInDurableObject(stubOf(code), (_, state) => state.storage.put("expiresAt", Date.now() - 1));

    const path = `/v1/rooms/${code}/socket`;
    const response = await SELF.fetch(`https://api.test${path}`, {
      headers: { authorization: await ana.authorization("GET", path, ""), upgrade: "websocket" },
    });

    expect(response.status).toBe(404);
    expect(await runInDurableObject(stubOf(code), (_, state) => state.storage.get("expiresAt"))).toBeUndefined();
  });

  it("does not outlive its expiry when the last one leaves near the end", async () => {
    const ana = await Client.registered();
    const code = await open(ana);
    const peer = await join(ana, code);
    await peer.waitFor("here");
    const expiresAt = Date.now() + 60_000;
    await runInDurableObject(stubOf(code), async (_, state) => {
      await state.storage.put("expiresAt", expiresAt);
      await state.storage.deleteAlarm();
    });

    peer.socket.close(1000);

    await vi.waitFor(async () =>
      expect(await runInDurableObject(stubOf(code), (_, state) => state.storage.getAlarm())).toBe(expiresAt),
    );
  });

  it("keeps going when one of its connections is broken", async () => {
    const [ana, luis, eva] = await Promise.all(["Ana", "Luis", "Eva"].map((name) => Client.registered(name)));
    const code = await open(ana!);
    const [first, broken] = [await join(ana!, code), await join(luis!, code)];
    await broken.waitFor("here");
    // The room reaches its sockets through the same objects while it is awake.
    await runInDurableObject(stubOf(code), (_, state) => {
      const socket = state.getWebSockets(luis!.id)[0]!;
      const getWebSockets = state.getWebSockets.bind(state);
      const fail = () => {
        throw new Error("broken");
      };
      const faulty = new Proxy(socket, {
        get: (target, key) => {
          if (key === "send") return fail;
          const value = Reflect.get(target, key, target);
          return typeof value === "function" ? value.bind(target) : value;
        },
      });
      state.getWebSockets = (tag) => getWebSockets(tag).map((each) => (each === socket ? faulty : each));
    });

    const third = await join(eva!, code);

    expect((await third.waitFor("here")).m).toHaveLength(3);
    await vi.waitFor(() => expect(first.received).toContainEqual({ t: "join", u: eva!.id, n: "Eva" }));
  });

  it("only opens with a code that exists", async () => {
    const ana = await Client.registered();

    const missing = "/v1/rooms/ZZZZZZ/socket";
    const response = await SELF.fetch(`https://api.test${missing}`, {
      headers: { authorization: await ana.authorization("GET", missing, ""), upgrade: "websocket" },
    });
    expect(response.status).toBe(404);
    expect((await ana.send("GET", `/v1/rooms/${await open(ana)}/socket`)).status).toBe(426);
  });

  it("needs a signature", async () => {
    const code = await open(await Client.registered());
    const response = await SELF.fetch(`https://api.test/v1/rooms/${code}/socket`, { headers: { upgrade: "websocket" } });
    expect(response.status).toBe(401);
  });

  it("holds eight people", async () => {
    const people = await Promise.all(Array.from({ length: 9 }, (_, i) => Client.registered(`P${i}`)));
    const code = await open(people[0]!);
    for (const person of people.slice(0, 8)) await join(person, code);

    const path = `/v1/rooms/${code}/socket`;
    const response = await SELF.fetch(`https://api.test${path}`, {
      headers: { authorization: await people[8]!.authorization("GET", path, ""), upgrade: "websocket" },
    });
    expect(response.status).toBe(409);
  });

  it("is erased when its alarm finds it empty", async () => {
    const ana = await Client.registered();
    const code = await open(ana);

    expect(await runDurableObjectAlarm(stubOf(code))).toBe(true);

    const path = `/v1/rooms/${code}/socket`;
    const response = await SELF.fetch(`https://api.test${path}`, {
      headers: { authorization: await ana.authorization("GET", path, ""), upgrade: "websocket" },
    });
    expect(response.status).toBe(404);
  });

  it("stays open while there is someone inside", async () => {
    const [ana, luis] = await pair();
    const code = await open(ana);
    const peer = await join(ana, code);
    await peer.waitFor("here");

    await runDurableObjectAlarm(stubOf(code));
    await join(luis, code);

    expect(await peer.waitFor("join")).toMatchObject({ u: luis.id });
  });
});
