import { SELF } from "cloudflare:test";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const LATEST = "https://github.com/Danix29/IronTier/releases/latest/download/irontier.apk";
const TAGGED = "https://github.com/Danix29/IronTier/releases/download/v0.2.0/irontier.apk";

function github(answers: Record<string, Response | Error>) {
  const calls: string[] = [];
  vi.stubGlobal("fetch", async (input: RequestInfo | URL) => {
    calls.push(String(input));
    const answer = answers[String(input)];
    if (!answer || answer instanceof Error) throw answer ?? new Error(`unexpected ${String(input)}`);
    return answer;
  });
  return calls;
}

const later = (seconds: number) => vi.setSystemTime(Date.now() + seconds * 1_000);
const redirection = (location: string) => new Response(null, { status: 302, headers: { location } });
const download = async () => (await SELF.fetch("https://irontier.test/android", { redirect: "manual" })).headers.get("location");

/** Each test starts when what the previous one found out no longer counts. */
let start = Date.now();
beforeEach(() => {
  start += 3_600_000;
  vi.useFakeTimers({ toFake: ["Date"], now: start });
});
afterEach(() => {
  vi.unstubAllGlobals();
  vi.useRealTimers();
});

describe("download link", () => {
  it("leads to the latest APK when it is published", async () => {
    github({ [LATEST]: redirection(TAGGED), [TAGGED]: redirection("https://release-assets.githubusercontent.com/x") });
    expect(await download()).toBe(LATEST);
  });

  it("says so when there is no release, no APK in it or no GitHub", async () => {
    github({ [LATEST]: new Response(null, { status: 404 }) });
    expect(await download()).toBe("/?pronto");
    later(31);
    github({ [LATEST]: redirection(TAGGED), [TAGGED]: new Response(null, { status: 404 }) });
    expect(await download()).toBe("/?pronto");
    later(31);
    github({ [LATEST]: new Error("network") });
    expect(await download()).toBe("/?pronto");
  });

  it("asks GitHub once in a while, not on every visit", async () => {
    const calls = github({ [LATEST]: redirection(TAGGED), [TAGGED]: redirection("https://release-assets.githubusercontent.com/x") });
    for (let i = 0; i < 5; i++) expect(await download()).toBe(LATEST);
    expect(calls).toHaveLength(2);
    later(301);
    await download();
    expect(calls).toHaveLength(4);
  });

  it("keeps offering what was there when GitHub does not answer or has had enough", async () => {
    github({ [LATEST]: redirection(TAGGED), [TAGGED]: redirection("https://release-assets.githubusercontent.com/x") });
    await download();
    for (const answer of [new Error("network"), new Response(null, { status: 429 })]) {
      later(301);
      github({ [LATEST]: answer });
      expect(await download()).toBe(LATEST);
    }
  });

  it("follows relative redirections, and none that leaves GitHub", async () => {
    github({ [LATEST]: redirection(new URL(TAGGED).pathname), [TAGGED]: redirection("https://release-assets.githubusercontent.com/x") });
    expect(await download()).toBe(LATEST);
    later(301);
    github({ [LATEST]: new Response(null, { status: 404 }) });
    await download();
    later(31);
    const calls = github({ [LATEST]: redirection("https://github.com.evil.test/irontier.apk") });
    expect(await download()).toBe("/?pronto");
    expect(calls).toEqual([LATEST]);
  });

  it.each([
    ["details", "version", "irontier.json"],
    ["signature", "signature", "irontier.json.sig"],
  ])("tells the app where the %s of the latest version is", async (_, path, file) => {
    const response = await SELF.fetch(`https://irontier.test/android/${path}`, { redirect: "manual" });
    expect(response.status).toBe(302);
    expect(response.headers.get("cache-control")).toBe("no-store");
    expect(response.headers.get("location")).toBe(`https://github.com/Danix29/IronTier/releases/latest/download/${file}`);
  });
});
