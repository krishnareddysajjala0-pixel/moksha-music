const SHELL_CACHE = "moksha-granthalu-shell-v8";
const SHELL_ASSETS = [
  "/",
  "/manifest.json",
  "/icon-512.png",
  "/vendor/lame.min.js",
  "/granthalu/",
  "/granthalu/styles.css",
  "/granthalu/features.js",
  "/granthalu/standalone.js",
  "/granthalu/app.js",
];

self.addEventListener("install", (event) => {
  self.skipWaiting();
  event.waitUntil(
    caches.open(SHELL_CACHE).then((cache) => cache.addAll(SHELL_ASSETS).catch(() => {}))
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) =>
        Promise.all(
          keys
            .filter((k) => k.startsWith("moksha-granthalu-shell-") && k !== SHELL_CACHE)
            .map((k) => caches.delete(k))
        )
      )
      .then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (event) => {
  const req = event.request;
  if (req.method !== "GET") return;
  const url = new URL(req.url);

  // Never intercept API calls, cross-origin streams (R2), or large gzip bundle (handled by IndexedDB)
  if (
    url.origin !== self.location.origin ||
    url.pathname.startsWith("/api/") ||
    url.pathname.endsWith(".gz")
  ) {
    return;
  }

  // Network-first for HTML/JS/CSS so updates arrive promptly; fallback to cache offline
  event.respondWith(
    fetch(req)
      .then((res) => {
        if (res.ok && res.type === "basic") {
          const clone = res.clone();
          caches.open(SHELL_CACHE).then((cache) => cache.put(req, clone)).catch(() => {});
        }
        return res;
      })
      .catch(() => caches.match(req).then((hit) => hit || caches.match("/")))
  );
});
