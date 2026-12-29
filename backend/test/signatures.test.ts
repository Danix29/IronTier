import { afterEach, describe, expect, it, vi } from "vitest";
import { fromBase64url } from "../src/codes";
import { HYBRID } from "../src/signatures";
import { hybridSigner } from "./client";

const MESSAGE = new TextEncoder().encode("message");

async function signed() {
  const signer = await hybridSigner(crypto.getRandomValues(new Uint8Array(32)));
  return { publicKey: fromBase64url(signer.publicKey)!, signature: await signer.sign(MESSAGE) };
}

/** Counts the ML-DSA keys that the runtime imports, or refuses them like one without the algorithm. */
function watchRuntime(isSupported: boolean) {
  const importKey = crypto.subtle.importKey.bind(crypto.subtle);
  const imported = vi.fn();
  vi.spyOn(crypto.subtle, "importKey").mockImplementation(((...args: Parameters<typeof importKey>) => {
    if ((args[2] as { name?: string }).name !== "ML-DSA-44") return importKey(...args);
    if (!isSupported) return Promise.reject(new DOMException("Unrecognized key import algorithm", "NotSupportedError"));
    imported();
    return importKey(...args);
  }) as typeof importKey);
  return imported;
}

afterEach(() => vi.restoreAllMocks());

describe("hybrid verification", () => {
  // In JavaScript it took up to 20 ms of CPU on Cloudflare, and the free plan gives 10.
  it("uses the ML-DSA of the runtime", async () => {
    const { publicKey, signature } = await signed();
    const imported = watchRuntime(true);

    expect(await HYBRID.verify(publicKey, signature, MESSAGE)).toBe(true);
    expect(imported).toHaveBeenCalledOnce();
  });

  it.each([
    ["with the runtime", true],
    ["without it", false],
  ])("needs both halves and the exact message %s", async (_, isSupported) => {
    const { publicKey, signature } = await signed();
    watchRuntime(isSupported);
    const changedAt = (index: number) => signature.map((byte, i) => (i === index ? byte ^ 1 : byte));

    expect(await HYBRID.verify(publicKey, signature, MESSAGE)).toBe(true);
    for (const index of [0, 63, 64, 2_483]) {
      expect(await HYBRID.verify(publicKey, changedAt(index), MESSAGE), `byte ${index}`).toBe(false);
    }
    expect(await HYBRID.verify(publicKey, signature, MESSAGE.slice(1))).toBe(false);
    expect(await HYBRID.verify(publicKey, signature.slice(0, -1), MESSAGE)).toBe(false);
  });
});
