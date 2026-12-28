/* Guarda la página en el teléfono para que abra aunque no haya señal (la cordillera).
   Primero intenta traer la versión nueva; si no hay internet, usa la guardada.
   El lector de la camarita (ocr/, ~7 MB) va en un cajón aparte que no se borra al cambiar de versión:
   se baja una sola vez y después se usa siempre el guardado. */
const CACHE = "viaje-v5";
const OCR = "viaje-ocr-v1";
const ARCHIVOS = ["./", "./index.html", "./app.js", "./camara.js", "./outfit.woff2", "./icono.png", "./manifest.json"];
self.addEventListener("install", (e) => { e.waitUntil(caches.open(CACHE).then((c) => c.addAll(ARCHIVOS.map((a) => new Request(a, { cache: "no-cache" })))).then(() => self.skipWaiting())); });
self.addEventListener("activate", (e) => { e.waitUntil(caches.keys().then((ks) => Promise.all(ks.filter((k) => k !== CACHE && k !== OCR).map((k) => caches.delete(k)))).then(() => self.clients.claim())); });
self.addEventListener("fetch", (e) => {
  const u = new URL(e.request.url);
  if (e.request.method !== "GET" || u.origin !== location.origin) return; // Firebase va por su cuenta
  if (u.pathname.includes("/ocr/")) { // primero lo guardado: estos archivos no cambian
    e.respondWith(caches.open(OCR).then((k) => k.match(e.request, { ignoreSearch: true }).then((r) => r || fetch(e.request).then((n) => { if (n.ok) k.put(e.request, n.clone()); return n; }))));
    return;
  }
  // "no-cache": siempre pregunta si hay versión nueva (si no, el navegador mostraba la vieja hasta 10 minutos)
  e.respondWith(fetch(u.href, { cache: "no-cache" }).then((r) => { const c = r.clone(); caches.open(CACHE).then((k) => k.put(e.request, c)); return r; })
    .catch(() => caches.match(e.request, { ignoreSearch: true }).then((r) => r || caches.match("./index.html"))));
});
