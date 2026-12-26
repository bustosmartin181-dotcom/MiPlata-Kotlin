/* Guarda el simulador en el teléfono para que abra sin señal. Primero busca la versión nueva; sin internet, usa la guardada.
   Ojo: en esta misma dirección viven otras páginas (el viaje compartido, la lista): acá solo se borran los cajones "simulador-". */
const CACHE = "simulador-v1";
const ARCHIVOS = ["./", "./index.html", "./app.js", "./calc.js", "./datos.js", "./icono.png", "./manifest.json"];
self.addEventListener("install", (e) => { e.waitUntil(caches.open(CACHE).then((c) => c.addAll(ARCHIVOS.map((a) => new Request(a, { cache: "no-cache" })))).then(() => self.skipWaiting())); });
self.addEventListener("activate", (e) => { e.waitUntil(caches.keys().then((ks) => Promise.all(ks.filter((k) => k.startsWith("simulador-") && k !== CACHE).map((k) => caches.delete(k)))).then(() => self.clients.claim())); });
self.addEventListener("fetch", (e) => {
  const u = new URL(e.request.url);
  if (e.request.method !== "GET" || u.origin !== location.origin) return; // mapas y cotizaciones van por su cuenta
  e.respondWith(fetch(u.href, { cache: "no-cache" }).then((r) => { if (r.ok) { const c = r.clone(); caches.open(CACHE).then((k) => k.put(e.request, c)); } return r; })
    .catch(() => caches.open(CACHE).then((k) => k.match(e.request, { ignoreSearch: true }).then((r) => r || k.match("./index.html")))));
});
