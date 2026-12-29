import { env } from "cloudflare:test";
import { afterEach, describe, expect, it, vi } from "vitest";
import { fromBase64url } from "../src/codes";
import { HYBRID, isHandOver } from "../src/signatures";
import { Client, classicSigner, errorOf, handOver, hybridSigner } from "./client";
import vectors from "./vectors/identity-v2.json";

const root = fromBase64url(vectors.root)!;
const [, , method, path, time] = vectors.message.split("\n");
const BODY = { code: "IRON-7K9P" };

/** The same file as IdentityTest.kt, with a signature made by each side. */
describe("interoperability with the app", () => {
  afterEach(async () => {
    vi.useRealTimers();
    // Both sign the same request, so for the server the second one would be a repetition of the first.
    await env.DB.prepare("DELETE FROM used_signatures WHERE time = ?").bind(Number(time)).run();
  });

  it("derives the same keys from the same root", async () => {
    const [classic, hybrid] = [await classicSigner(root), await hybridSigner(root)];

    expect(classic.publicKey).toBe(vectors.classicPublicKey);
    expect([hybrid.publicKey, hybrid.id]).toEqual([vectors.hybridPublicKey, vectors.hybridId]);
    expect((await handOver(root, hybrid)).signature).toBe(vectors.handOver);
    expect(await isHandOver({ publicKey: vectors.classicPublicKey, signature: vectors.handOver }, vectors.hybridPublicKey)).toBe(true);
  });

  it.each(["kotlin", "typescript"] as const)("accepts a whole request signed in %s", async (language) => {
    vi.useFakeTimers({ now: Number(time), toFake: ["Date"] });
    const client = await (await Client.hybrid(root)).joined();
    const authorization = `IronTier ${client.id}.${time}.${vectors.signature[language]}`;

    // The code of a friend that does not exist: it goes past the signature.
    const response = await client.send(method!, path!, BODY, { authorization });
    expect([response.status, await errorOf(response)]).toEqual([404, "unknown_code"]);
    const other = await client.send(method!, path!, { code: "IRON-7K9Q" }, { authorization });
    expect([other.status, await errorOf(other)]).toEqual([401, "unauthorized"]);
  });

  it("refuses the signature of the app when only one half is good", async () => {
    const [key, message] = [fromBase64url(vectors.hybridPublicKey)!, new TextEncoder().encode(vectors.message)];
    const signature = fromBase64url(vectors.signature.kotlin)!;
    const without = (from: number, to: number) => new Uint8Array(signature).fill(0, from, to);

    expect(await HYBRID.verify(key, signature, message)).toBe(true);
    expect(await HYBRID.verify(key, without(0, 64), message)).toBe(false);
    expect(await HYBRID.verify(key, without(64, 2_484), message)).toBe(false);
  });
});
