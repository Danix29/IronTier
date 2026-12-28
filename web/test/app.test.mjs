// The built app in WebKit, the engine of every browser on iPhone, at the size of one.
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { after, afterEach, before, beforeEach, test } from "node:test";
import { devices, webkit } from "playwright";
import { serve } from "./server.mjs";

const DAY = 86_400_000;
let server, browser, context, page, problems;

before(async () => {
  [server, browser] = await Promise.all([serve(), webkit.launch()]);
});
after(async () => {
  await browser?.close();
  await server?.close();
});
beforeEach(async () => {
  const { defaultBrowserType, ...phone } = devices["iPhone 14"];
  context = await browser.newContext({ ...phone, acceptDownloads: true, locale: "es-ES" });
  problems = [];
  page = await newPage();
});
afterEach(async () => {
  await context.close();
  assert.deepEqual(problems, []);
});

async function newPage() {
  const created = await context.newPage();
  created.setDefaultTimeout(10_000);
  created.on("pageerror", (error) => problems.push(String(error.stack ?? error)));
  return created;
}

const button = (name) => page.getByRole("button", { name, exact: true }).first();
const tab = (name) => page.locator("nav").getByText(name).tap();
const file = (content) => ({ name: "copia.json", mimeType: "application/json", buffer: Buffer.from(typeof content === "string" ? content : JSON.stringify(content)) });
const body = () => page.locator("canvas").first().waitFor();

/** The backup that the engine report leaves, with a couple of months of sessions. */
async function backup() {
  const report = await readFile(new URL("../build/engine-report.txt", import.meta.url), "utf8");
  const data = JSON.parse(report.trimEnd().split("\n").at(-1));
  data.sessions = Array.from({ length: 30 }, (_, i) => {
    const startedAt = Date.now() - (60 - i * 2) * DAY;
    return { id: i + 1, title: "Torso", startedAt, endedAt: startedAt + 3_600_000, checkInId: null };
  });
  data.sets = data.sessions.flatMap(({ id, startedAt }) => ["bench_press", "barbell_row"].flatMap((exerciseId) => [0, 1, 2].map((set) => ({
    sessionId: id, exerciseId, completedAt: startedAt + set * 200_000, bodyWeightKg: 78, rir: 1, weightKg: 90, reps: 6, durationSeconds: 0,
  }))));
  return data;
}

async function openRestored() {
  await page.goto(server.url);
  await page.locator("input[type=file]").setInputFiles(file(await backup()));
  await body();
}

async function startSession() {
  await tab("Entrenar");
  await page.locator(".actions .main:not(:disabled)").tap();
  await page.locator(".stepper").first().waitFor();
}

test("asks for the profile and the marks and then shows the body", async () => {
  await page.goto(server.url);
  await button("Hombre").tap();
  for (const [label, value] of [["Día", "17"], ["Mes", "5"], ["Año", "1998"], ["Peso (kg)", "78,4"], ["Altura (cm)", "181"]]) {
    await page.getByLabel(label, { exact: true }).fill(value);
  }
  await button("Guardar").tap();
  await page.getByText("Press de banca", { exact: true }).tap();
  await page.locator("dialog input").nth(0).fill("72,5");
  await page.locator("dialog input").nth(1).fill("6");
  await page.locator("dialog .main").tap();
  await page.getByText("72,5 kg × 6").waitFor();
  await button("Continuar").tap();
  await body();
  await page.locator(".figure").first().getByText("Pecho", { exact: true }).dispatchEvent("click");
  await page.locator(".detail h2", { hasText: "Pecho" }).waitFor();
});

test("draws nothing while nothing changes", async () => {
  await openRestored();
  await page.locator(".toast").waitFor({ state: "detached" });
  const activity = await page.evaluate(async () => {
    let count = 0;
    for (const name of ["fill", "stroke", "drawImage"]) {
      const original = CanvasRenderingContext2D.prototype[name];
      CanvasRenderingContext2D.prototype[name] = function (...values) {
        count++;
        return original.apply(this, values);
      };
    }
    new MutationObserver((changes) => (count += changes.length)).observe(document.body, { subtree: true, childList: true, attributes: true, characterData: true });
    await new Promise((resolve) => setTimeout(resolve, 1500));
    return count + document.getAnimations().length;
  });
  assert.equal(activity, 0);
});

test("a set logged right before closing is still there, with its rest", async () => {
  await openRestored();
  await startSession();
  await button("Registrar serie").tap();
  await button("Saltar descanso").waitFor();
  await page.reload();
  await page.locator(".banner").tap();
  await page.locator(".set").first().waitFor();
  assert.equal(await page.locator(".set").count(), 1);
  await button("Saltar descanso").tap();
  await button("Terminar").tap();
  await page.locator("dialog").getByText("Terminar", { exact: true }).tap();
  await body();
  assert.equal(await page.locator(".banner").count(), 0);
});

/** Logs a set of [kg] in a session of bench press, whose best weight so far is 90 kg. */
async function logBench(kg) {
  await tab("Entrenar");
  await page.getByText("Mis rutinas", { exact: true }).tap();
  await button("Nueva rutina").tap();
  await page.getByLabel("Nombre").fill("Pecho");
  await button("Añadir ejercicio").tap();
  await page.getByLabel("Buscar ejercicio").fill("press de banca");
  await page.locator(".line").getByText("Press de banca", { exact: true }).tap();
  await button("Guardar").tap();
  await page.locator(".panel h2", { hasText: "Pecho" }).tap();
  await button("Preparar Pecho").tap();
  await page.locator(".actions .main:not(:disabled)", { hasText: "Empezar" }).tap();
  await page.locator(".stepper .value").first().tap();
  await page.locator("dialog input").fill(String(kg));
  await button("Aceptar").tap();
  await button("Registrar serie").tap();
}

async function finishSession() {
  await button("Terminar").tap();
  await page.locator("dialog").getByText("Terminar", { exact: true }).tap();
}

test("nothing is lost when the phone closes the storage behind the app", async () => {
  await page.addInitScript(() => {
    window.connections = [];
    const open = IDBFactory.prototype.open;
    IDBFactory.prototype.open = function (...args) {
      const request = open.apply(this, args);
      request.addEventListener("success", () => window.connections.push(request.result));
      return request;
    };
  });
  await openRestored();
  await startSession();
  await page.evaluate(() => window.connections.forEach((connection) => connection.close()));

  await button("Registrar serie").tap();
  await button("Saltar descanso").waitFor();
  await page.waitForFunction(() => window.connections.length === 2);
  // Neither does the saving stop there.
  await button("Saltar descanso").tap();
  await button("Registrar serie").tap();
  await button("Saltar descanso").waitFor();
  await page.waitForTimeout(300);
  await page.reload();

  await page.getByText(/^Sesión en curso/).tap();
  await page.getByText(/^Serie 3 de/).waitFor();
});

test("opens even if the browser refuses to say whether it is open elsewhere", async () => {
  await page.addInitScript(() => {
    navigator.locks.request = () => Promise.reject(new Error("refused"));
  });
  await openRestored();
});

test("the sound hardware rests when there is nothing to announce", async () => {
  await page.addInitScript(() => {
    // WebKit has no sound on Windows and Linux, so only its state is imitated.
    window.AudioContext = class {
      state = "suspended";
      constructor() {
        window.audio = this;
      }
      async resume() {
        this.state = "running";
      }
      async suspend() {
        this.state = "suspended";
      }
    };
  });
  await openRestored();
  await startSession();
  await button("Registrar serie").tap();
  await page.waitForFunction(() => window.audio?.state === "running");
  await button("Saltar descanso").tap();
  await page.waitForFunction(() => window.audio.state === "suspended");
});

test("a record is stamped without getting in the way, and the tier it earns is celebrated once", async () => {
  await openRestored();
  await logBench(140);
  const record = page.locator(".record");
  await record.getByText("Récord").waitFor();
  assert.match(await record.innerText(), /140 kg/);
  // Right under the stamp, without waiting for it to leave.
  const { x, y, width, height } = await button("Técnica").boundingBox();
  await page.touchscreen.tap(x + width / 2, y + height / 2);
  await page.locator("dialog.sheet").waitFor();
  assert.equal(await record.count(), 1);
  await page.keyboard.press("Escape");
  await record.waitFor({ state: "detached" });
  assert.equal(await page.locator(".set").count(), 1);

  await finishSession();
  const moment = page.locator("dialog.moment");
  await moment.getByText(/^Pecho sube de .+ a .+/).waitFor();
  await moment.tap({ position: { x: 60, y: 60 } });
  assert.equal(await page.locator("dialog.whole").count(), 1);
  await moment.tap({ position: { x: 60, y: 60 } });
  await moment.waitFor({ state: "detached" });
  await page.waitForTimeout(500);
  await page.reload();
  await body();
  await page.waitForTimeout(500);
  assert.equal(await moment.count(), 0);
});

test("with reduced motion nothing moves, and everything is still told", async () => {
  await page.emulateMedia({ reducedMotion: "reduce" });
  await openRestored();
  await logBench(140);
  await page.locator(".record").getByText("Récord").waitFor();
  assert.equal(await page.evaluate(() => document.getAnimations().length + document.querySelectorAll(".chalk").length), 0);
  await page.locator(".record").waitFor({ state: "detached" });
  await finishSession();
  await page.locator("dialog.whole").tap({ position: { x: 60, y: 60 } });
  await page.locator("dialog.moment").waitFor({ state: "detached" });
});

test("holding a round button goes on until it is let go, and a tap is one step", async () => {
  await openRestored();
  await startSession();
  const reps = page.locator(".stepper").nth(1);
  const value = async () => Number(await reps.locator(".value").innerText());
  const start = await value();
  await reps.locator(".round").last().tap();
  await page.waitForFunction(([before]) => Number(document.querySelectorAll(".stepper .value")[1].innerText) === before + 1, [start]);
  const { x, y, width, height } = await reps.locator(".round").last().boundingBox();
  await page.mouse.move(x + width / 2, y + height / 2);
  await page.mouse.down();
  await page.waitForTimeout(1200);
  await page.mouse.up();
  await page.waitForTimeout(100);
  const held = await value();
  assert.ok(held >= start + 4, `${start} -> ${held}`);
  await page.waitForTimeout(300);
  assert.equal(await value(), held);
});

test("opens without connection", async () => {
  await openRestored();
  await page.evaluate(async () => (await navigator.serviceWorker.ready).active);
  await page.reload();
  await body();
  await context.setOffline(true);
  await page.reload();
  await body();
});

test("exports what it was given and refuses anything else", async () => {
  await openRestored();
  await tab("Ajustes");
  // Without the share sheet, which a test cannot answer.
  await page.evaluate(() => Object.defineProperty(navigator, "canShare", { value: undefined }));
  const [download] = await Promise.all([page.waitForEvent("download"), button("Guardar copia de seguridad").tap()]);
  const exported = JSON.parse(await readFile(await download.path(), "utf8"));
  assert.equal(exported.sets.length, 180);
  assert.equal(exported.profile.weightKg, 78.4);
  await page.locator("input[type=file]").setInputFiles(file("{}"));
  await page.locator("dialog .destructive").tap();
  await page.getByText("no es una copia válida").waitFor();
});

test("a second tab waits until the first one is closed", async () => {
  await openRestored();
  const first = page;
  page = await newPage();
  await page.goto(server.url);
  await page.getByText("otra pestaña").waitFor();
  await first.close();
  await body();
});

test("comes back to the list of routines after saving one", async () => {
  await openRestored();
  await tab("Entrenar");
  await page.getByText("Mis rutinas", { exact: true }).tap();
  await button("Nueva rutina").tap();
  await page.getByLabel("Nombre").fill("De prueba");
  await button("Añadir ejercicio").tap();
  await page.getByLabel("Buscar ejercicio").fill("TRICEPS polea");
  await page.locator(".line").first().tap();
  await button("Guardar").tap();
  await page.locator(".panel h2", { hasText: "De prueba" }).waitFor();
});

test("logs food, and going back works like the gesture of the phone", async () => {
  await openRestored();
  await tab("Nutrición");
  await button("Añadir comida").tap();
  await page.getByLabel("Buscar alimento").fill("platano");
  await page.locator(".line", { hasText: "Plátano" }).first().tap();
  await page.locator("dialog .main").tap();
  await page.goBack();
  await page.locator(".panel", { hasText: "Plátano" }).waitFor();
});

test("data that cannot be read is never written over", async () => {
  await openRestored();
  await page.waitForTimeout(500);
  const stored = (action) => page.evaluate((value) => new Promise((resolve) => {
    const request = indexedDB.open("irontier", 1);
    request.onsuccess = () => {
      const store = request.result.transaction("values", "readwrite").objectStore("values");
      const operation = value === null ? store.get("data") : store.put(value, "data");
      operation.onsuccess = () => resolve(operation.result);
    };
  }), action);
  await stored("{broken");
  await page.reload();
  await page.getByText("No se pueden leer tus datos").waitFor();
  assert.equal(await stored(null), "{broken");
  await button("Empezar de cero").tap();
  await page.locator("dialog button").last().tap();
  await page.getByText("Sexo biológico").waitFor();
});

test("on an iPhone it first explains how to install it", async () => {
  await page.addInitScript(() => Object.defineProperty(navigator, "standalone", { value: false }));
  await page.goto(server.url);
  await page.getByText("Añadir a pantalla de inicio").waitFor();
  await button("Seguir en el navegador").tap();
  await page.getByText("Sexo biológico").waitFor();
});
