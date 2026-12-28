// Keeps one complete version of the app for use without connection. bundle.mjs writes the version, a hash of every
// file, so a new deployment is downloaded once, as a whole, and starts the next time the app opens.
const CACHE = "irontier-__VERSION__";
const FILES = [
  "/app/", "/app/irontier.js", "/app/app.css", "/app/app.webmanifest",
  "/display.woff2", "/text.woff2", "/bold.woff2", "/icon-180.png", "/icon-192.png",
];

self.addEventListener("install", (event) => {
  event.waitUntil(caches.open(CACHE).then((cache) => cache.addAll(FILES.map((path) => new Request(path, { cache: "reload" })))));
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys()
      .then((names) => Promise.all(names.filter((name) => name.startsWith("irontier-") && name !== CACHE).map((name) => caches.delete(name))))
      .then(() => self.clients.claim()),
  );
});

self.addEventListener("fetch", (event) => {
  const { request } = event;
  const url = new URL(request.url);
  if (request.method !== "GET" || url.origin !== self.location.origin) return;
  const path = ["/app", "/app/index.html"].includes(url.pathname) ? "/app/" : url.pathname;
  if (!FILES.includes(path)) return;
  event.respondWith(caches.open(CACHE).then((cache) => cache.match(path)).then((saved) => saved ?? fetch(request)));
});
