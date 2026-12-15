const cacheName = "tripbook-shell";
const shell = ["/", "/index.html", "/app.css", "/app.js", "/ledger.js", "/store.js", "/cloud.js", "/manifest.webmanifest"];
self.addEventListener("install", event => {
  event.waitUntil((async () => {
    const cache = await caches.open(cacheName);
    await cache.addAll(shell.map(path => new Request(path, { cache: "reload" })));
    await self.skipWaiting();
  })());
});
self.addEventListener("activate", event => event.waitUntil(self.clients.claim()));
self.addEventListener("fetch", event => {
  const url = new URL(event.request.url);
  if (event.request.method !== "GET" || url.origin !== location.origin || !shell.includes(url.pathname)) return;
  event.respondWith((async () => {
    const cache = await caches.open(cacheName);
    try {
      const response = await fetch(event.request, { cache: "no-cache" });
      if (response.ok) await cache.put(url.pathname, response.clone());
      return response;
    } catch (error) {
      return (await cache.match(url.pathname)) || Response.error();
    }
  })());
});
