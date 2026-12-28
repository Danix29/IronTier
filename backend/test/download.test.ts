import { SELF } from "cloudflare:test";
import { afterEach, describe, expect, it, vi } from "vitest";

const LATEST = "https://github.com/Danix29/IronTier/releases/latest/download/irontier.apk";
const TAGGED = "https://github.com/Danix29/IronTier/releases/download/v0.2.0/irontier.apk";

function github(answers: Record<string, Response | Error>) {
  vi.stubGlobal("fetch", async (input: RequestInfo | URL) => {
    const answer = answers[String(input)];
    if (!answer || answer instanceof Error) throw answer ?? new Error(`unexpected ${String(input)}`);
    return answer;
  });
}

const redirection = (location: string) => new Response(null, { status: 302, headers: { location } });
const download = async () => (await SELF.fetch("https://irontier.test/android", { redirect: "manual" })).headers.get("location");

afterEach(() => vi.unstubAllGlobals());

describe("download link", () => {
  it("leads to the latest APK when it is published", async () => {
    github({ [LATEST]: redirection(TAGGED), [TAGGED]: redirection("https://release-assets.githubusercontent.com/x") });
    expect(await download()).toBe(LATEST);
  });

  it("says so when there is no release, no APK in it or no GitHub", async () => {
    github({ [LATEST]: new Response(null, { status: 404 }) });
    expect(await download()).toBe("/?pronto");
    github({ [LATEST]: redirection(TAGGED), [TAGGED]: new Response(null, { status: 404 }) });
    expect(await download()).toBe("/?pronto");
    github({ [LATEST]: new Error("network") });
    expect(await download()).toBe("/?pronto");
  });

  it("tells the app where the details of the latest version are", async () => {
    const response = await SELF.fetch("https://irontier.test/android/version", { redirect: "manual" });
    expect(response.status).toBe(302);
    expect(response.headers.get("cache-control")).toBe("no-store");
    expect(response.headers.get("location")).toBe("https://github.com/Danix29/IronTier/releases/latest/download/irontier.json");
  });
});
