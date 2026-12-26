/* 🧪 Simulador de vacaciones: se abre desde Ajustes de Mis vacaciones. Es de prueba: no lee ni cambia el viaje de la app,
   ni manda nada a ningún lado (lo que se simula queda en este teléfono). Las cuentas están en calc.js. */
import * as C from "./calc.js";
const { plata, miles } = C;

const $ = (q) => document.querySelector(q);
const esc = (t) => String(t ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
/* con "sim_" adelante: esta dirección la comparten otras páginas */
const leer = (k, d) => { try { return JSON.parse(localStorage.getItem("sim_" + k)) ?? d; } catch { return d; } };
const guardar = (k, v) => { try { localStorage.setItem("sim_" + k, JSON.stringify(v)); } catch { /* sin lugar o en privado */ } };

/* ---------- lo que manda la app al abrir (de dónde salen, el auto y las cotizaciones) ---------- */
const MENDOZA = { n: "Mendoza", d: "Mendoza", la: -32.89, lo: -68.845, cc: "AR" };
let base = { desde: MENDOZA, kml: 12, litro: 0, ...leer("base", {}) };
let cot = leer("cot", null) || C.COT_RESPALDO;
let sims = leer("lista", []);
let abierta = null, vista = "inicio", midiendo = null, turno = 0;

(function deLaApp() {
  const q = new URLSearchParams(location.hash.slice(1));
  const n = (k) => { const x = parseFloat(q.get(k)); return Number.isFinite(x) ? x : 0; };
  if (q.get("app")) {
    const la = n("la"), lo = n("lo");
    if (la || lo) base.desde = { n: (q.get("n") || "Mi casa").split(",")[0], d: q.get("n") || "", la, lo, cc: C.paisDe(la, lo) || "AR" };
    if (n("kml") > 0) base.kml = n("kml");
    if (n("litro") > 0) base.litro = n("litro");
    base.tema = q.get("tema") || "";
    guardar("base", base);
    if (n("usd") > 0) {
      const porDolar = { USD: 1 };
      for (const m of ["CLP", "BRL", "UYU", "EUR", "PYG", "BOB"]) if (n(m) > 0) porDolar[m] = n("usd") / n(m);
      if (!(cot.fecha > (q.get("f") || ""))) { cot = { fecha: q.get("f") || "", oficial: n("usd"), porDolar: { ...cot.porDolar, ...porDolar } }; guardar("cot", cot); }
    }
    history.replaceState(null, "", location.pathname);
  }
})();
const oscuro = matchMedia("(prefers-color-scheme:dark)");
const tema = () => { const o = base.tema ? base.tema === "oscuro" : oscuro.matches; document.documentElement.classList.toggle("osc", o); $("meta[name=theme-color]").content = o ? "#10131a" : "#f7f8fb"; };
tema(); oscuro.addEventListener("change", tema);

async function traer(url, ms = 12000) {
  const c = new AbortController(), t = setTimeout(() => c.abort(), ms);
  try { const r = await fetch(url, { signal: c.signal }); if (!r.ok && r.status !== 400) throw new Error(r.status); return await r.json(); } finally { clearTimeout(t); }
}
async function cotizaciones() {
  const [o, d] = await Promise.allSettled([traer("https://dolarapi.com/v1/dolares/oficial"), traer("https://open.er-api.com/v6/latest/USD")]);
  const oficial = o.value?.venta > 0 ? o.value.venta : 0, rates = d.value?.rates;
  if (!oficial && !rates) return;
  const f = new Date(), hoy = `${f.getFullYear()}-${String(f.getMonth() + 1).padStart(2, "0")}-${String(f.getDate()).padStart(2, "0")}`;
  cot = { fecha: oficial ? hoy : cot.fecha, oficial: oficial || cot.oficial, porDolar: rates ? { ...rates, USD: 1 } : cot.porDolar, aprox: oficial ? false : cot.aprox };
  guardar("cot", cot); pintar();
}

/* ---------- lugares ---------- */
const L = (n, d, cc, la, lo) => ({ n, d, cc, la, lo });
const LUGARES = [
  L("Bariloche", "Río Negro", "AR", -41.134, -71.31), L("Mar del Plata", "Buenos Aires", "AR", -38.005, -57.543), L("Puerto Iguazú", "Misiones", "AR", -25.597, -54.578),
  L("Las Grutas", "Río Negro", "AR", -40.81, -65.09), L("Villa Carlos Paz", "Córdoba", "AR", -31.42, -64.5), L("Salta", "Salta", "AR", -24.789, -65.41), L("Ushuaia", "Tierra del Fuego", "AR", -54.807, -68.304),
  L("Buenos Aires", "", "AR", -34.604, -58.382), L("El Calafate", "Santa Cruz", "AR", -50.338, -72.265), L("Puerto Madryn", "Chubut", "AR", -42.769, -65.038), L("San Rafael", "Mendoza", "AR", -34.617, -68.33),
  L("San Martín de los Andes", "Neuquén", "AR", -40.157, -71.353), L("Villa La Angostura", "Neuquén", "AR", -40.762, -71.645), L("Pinamar", "Buenos Aires", "AR", -37.108, -56.861), L("Villa Gesell", "Buenos Aires", "AR", -37.264, -56.973),
  L("Merlo", "San Luis", "AR", -32.343, -65.014), L("Tilcara", "Jujuy", "AR", -23.577, -65.394), L("Río Grande", "Tierra del Fuego", "AR", -53.787, -67.709), L("Mendoza", "Mendoza", "AR", -32.89, -68.845), L("Córdoba", "Córdoba", "AR", -31.417, -64.183),
  L("Viña del Mar", "Valparaíso", "CL", -33.0245, -71.5518), L("La Serena", "Coquimbo", "CL", -29.9045, -71.2489), L("Santiago", "", "CL", -33.449, -70.669), L("Concón", "Valparaíso", "CL", -32.923, -71.52), L("Pucón", "Araucanía", "CL", -39.272, -71.977),
  L("San Pedro de Atacama", "Antofagasta", "CL", -22.911, -68.2), L("Iquique", "Tarapacá", "CL", -20.213, -70.15), L("Puerto Varas", "Los Lagos", "CL", -41.319, -72.985),
  L("Punta del Este", "Maldonado", "UY", -34.96, -54.95), L("Montevideo", "", "UY", -34.905, -56.191), L("Colonia del Sacramento", "Colonia", "UY", -34.464, -57.84),
  L("Río de Janeiro", "", "BR", -22.968, -43.187), L("Florianópolis", "Santa Catarina", "BR", -27.595, -48.548), L("Búzios", "Río de Janeiro", "BR", -22.757, -41.889), L("Camboriú", "Santa Catarina", "BR", -26.993, -48.635),
  L("Salvador de Bahía", "Bahía", "BR", -12.973, -38.502), L("Porto de Galinhas", "Pernambuco", "BR", -8.505, -35.005), L("Maceió", "Alagoas", "BR", -9.665, -35.735), L("São Paulo", "", "BR", -23.55, -46.633),
  L("Asunción", "", "PY", -25.286, -57.612), L("Encarnación", "Itapúa", "PY", -27.33, -55.866), L("Uyuni", "Potosí", "BO", -20.46, -66.825), L("Cusco", "", "PE", -13.532, -71.967), L("Lima", "", "PE", -12.12, -77.03),
  L("Cartagena", "Bolívar", "CO", 10.4, -75.55), L("San Andrés", "", "CO", 12.584, -81.7), L("Punta Cana", "", "DO", 18.65, -68.4), L("Cancún", "Quintana Roo", "MX", 21.135, -86.765), L("Playa del Carmen", "Quintana Roo", "MX", 20.63, -87.075),
  L("La Habana", "", "CU", 23.137, -82.36), L("Aruba", "", "AW", 12.56, -70.04), L("Miami", "Florida", "US", 25.79, -80.13), L("Orlando", "Florida", "US", 28.538, -81.379), L("Nueva York", "", "US", 40.75, -73.985),
  L("Madrid", "", "ES", 40.417, -3.703), L("Barcelona", "", "ES", 41.387, 2.17), L("Roma", "", "IT", 41.9, 12.48), L("París", "", "FR", 48.857, 2.352), L("Londres", "", "GB", 51.507, -0.128), L("Lisboa", "", "PT", 38.722, -9.139), L("Tokio", "", "JP", 35.677, 139.76),
];
const IDEAS = ["Bariloche", "Mar del Plata", "Puerto Iguazú", "Florianópolis", "Río de Janeiro", "Punta Cana", "Madrid"];
const llano = (t) => t.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase().trim();
const conocidos = (t) => { const q = llano(t); return q.length < 2 ? [] : LUGARES.filter((l) => llano(l.n).split(" ").some((_, i, p) => p.slice(i).join(" ").startsWith(q)) || llano(l.n + " " + l.d + " " + C.nombrePais(l.cc)).startsWith(q)).slice(0, 5); };
async function buscarLugares(t) {
  const js = await traer(`https://photon.komoot.io/api/?q=${encodeURIComponent(t)}&limit=12&lat=-34.6&lon=-64`, 9000);
  const tipos = ["city", "town", "village", "hamlet", "suburb", "locality", "neighbourhood", "quarter", "municipality", "borough", "island", "islet", "state", "county", "national_park"];
  return (js.features || []).filter((f) => f.properties?.name && f.geometry?.coordinates && tipos.includes(f.properties.osm_value)).map((f) => {
    const p = f.properties; return L(p.name, p.state && p.state !== p.name ? p.state : p.county || "", (p.countrycode || "").toUpperCase(), f.geometry.coordinates[1], f.geometry.coordinates[0]);
  });
}
const noches = (n) => `${n} ${n === 1 ? "noche" : "noches"}`;
const mismo = (a, b) => C.kmEntre(a.la, a.lo, b.la, b.lo) < 15 && llano(a.n) === llano(b.n);

/* ---------- las simulaciones ---------- */
const actual = () => sims.find((s) => s.id === abierta);
const cambiar = (c) => { Object.assign(actual(), c); guardar("lista", sims); pintar(); };
const enAutoSePuede = (s) => C.EN_AUTO.includes(s.destino.cc) && C.EN_AUTO.includes(s.desde.cc);
function nueva(destino) {
  const s = { id: Date.now().toString(36), destino, desde: base.desde, fecha: "", noches: 7, personas: 2, nivel: 1, fondo: 0, tarjeta: false, kml: base.kml, litro: base.litro, over: {}, ruta: null };
  s.medio = enAutoSePuede(s) && C.kmEntre(s.desde.la, s.desde.lo, destino.la, destino.lo) * 1.3 <= 2000 ? "auto" : "avion";
  sims.unshift(s); guardar("lista", sims); abierta = s.id; ir("panel"); if (s.medio === "auto") medir(s);
}
/** Mide el camino con el mapa (dos servidores gratis). Si no contesta, queda una distancia estimada y se avisa. */
async function medir(s) {
  const mio = ++turno; midiendo = s.id;
  if (!s.ruta) s.ruta = C.rutaEstimada(s.desde, s.destino);
  pintar();
  const camino = `${s.desde.lo},${s.desde.la};${s.destino.lo},${s.destino.la}?overview=full&geometries=polyline&steps=true`;
  let r = null, noHay = false;
  for (const b of ["https://router.project-osrm.org/route/v1/driving/", "https://routing.openstreetmap.de/routed-car/route/v1/driving/"]) {
    try { const js = await traer(b + camino, 20000); r = C.leerRuta(js); if (r) break; noHay = js.code === "NoRoute"; } catch { /* el otro */ }
    if (mio !== turno) break;
  }
  const vive = sims.includes(s);
  if (vive && mio === turno) {
    if (r) s.ruta = r;
    else if (noHay) { s.medio = "avion"; s.ruta = null; decir("No hay camino por ruta hasta ahí: lo pasé a avión"); }
    guardar("lista", sims);
  }
  if (midiendo === s.id && mio === turno) { midiendo = null; pintar(); }
}

/* ---------- moverse (con el botón Atrás del teléfono) ---------- */
function ir(v, reemplazar) { vista = v; const e = { v, a: abierta }; reemplazar ? history.replaceState(e, "") : history.pushState(e, ""); pintar(); scrollTo(0, 0); }
addEventListener("popstate", (e) => {
  if ($("#hoja").innerHTML) { $("#hoja").innerHTML = ""; if (e.state?.v === vista) return; }
  vista = e.state?.v || "inicio"; abierta = e.state?.a ?? null; if (vista !== "inicio" && !actual()) vista = "inicio"; pintar(); scrollTo(0, 0);
});
function decir(t) { const a = $("#aviso"); a.textContent = t; a.classList.add("on"); clearTimeout(decir.t); decir.t = setTimeout(() => a.classList.remove("on"), 3200); }

/* ---------- pantallas ---------- */
const cab = (t, sub, atras = true) => `<header class="cab">${atras ? '<button class="vol" data-a="atras" aria-label="Volver">←</button>' : ""}<div><h1>${t}</h1>${sub ? `<small>${sub}</small>` : ""}</div></header>`;
const fechaCorta = (f) => { const [, m, d] = f.split("-").map(Number); return `${d} ${"ene feb mar abr may jun jul ago sep oct nov dic".split(" ")[m - 1]}`; };
const lugar = (l) => esc(l.n + (l.d && l.d !== l.n ? ", " + l.d : ""));
const fila = (p, a, extra = "") => `<button class="fila" data-a="${a}" ${extra}><span class="ic">${p.icono}</span><span class="x"><span>${p.nombre}</span> <span class="lap">${p.mano ? "✎ tuyo" : "✎"}</span><small>${esc(p.detalle)}</small></span><b>${plata(p.total)}</b></button>`;
const filaFija = (ic, n, d, m) => `<div class="fila"><span class="ic">${ic}</span><span class="x"><span>${n}</span>${d ? `<small>${d}</small>` : ""}</span><b>${m}</b></div>`;

function inicio() {
  return `${cab("Simulador de vacaciones", "probá cuánto saldría ir a cualquier lugar", false)}
  <section class="heroe"><div class="d">¿A dónde se irían?</div><div class="t2">Elegís un lugar y ya sale la cuenta.</div>
    <button class="busca" data-a="buscar">🔎 Escribí un lugar del mundo…</button></section>
  <section class="card"><div class="lab">Ideas para probar</div><div class="ideas">${IDEAS.map((n) => `<button data-a="idea" data-n="${n}">${C.bandera(LUGARES.find((l) => l.n === n).cc)} ${n}</button>`).join("")}</div></section>
  ${sims.length ? `<section class="card"><div class="lab">Mis simulaciones</div>${sims.map((s) => { const r = C.calcular(s, cot); return `<div class="guar"><button class="fila" data-a="abrir" data-i="${s.id}"><span class="ic">${C.bandera(s.destino.cc)}</span><span class="x"><span>${esc(s.destino.n)}</span><small>${s.medio === "auto" ? "🚗" : "✈️"} ${noches(s.noches)} · ${s.personas} pers. · ${C.NIVELES[s.nivel][1]}</small></span><b>${plata(r.total)}</b></button><button class="qui" data-a="quitar" data-i="${s.id}" aria-label="Sacar ${esc(s.destino.n)}">✕</button></div>`; }).join("")}</section>` : ""}
  <p class="pie">🧪 Es solo para probar: no toca el viaje que tenés en la app.<br>Las simulaciones quedan guardadas en este teléfono.</p>`;
}

function panel(s) {
  const r = C.calcular(s, cot), falta = C.diasHasta(s.fecha), auto = s.medio === "auto";
  const vuelta = s.fecha ? C.sumarDias(s.fecha, s.noches + r.nochesPaso) : "";
  const mos = (v, i, f, t, m, d) => `<button class="mos" data-a="ver" data-v="${v}"><i style="background:${f}">${i}</i><span>${t}</span><b>${m}</b><small>${d}</small></button>`;
  const dif = s.fondo - r.total;
  return `${cab("Simulación", "no toca tu viaje de la app")}
  <section class="heroe"><div class="r">Desde ${esc(s.desde.n)}${s.destino.cc === s.desde.cc ? "" : " a " + esc(C.nombrePais(s.destino.cc))} ${C.bandera(s.destino.cc)}</div><div class="d">${esc(s.destino.n)}</div>
    <div class="pil"><button data-a="fecha">📅 ${s.fecha ? `${fechaCorta(s.fecha)} → ${fechaCorta(vuelta)}` : "Poner fecha"}</button><button data-a="desde">📍 Salir de otro lado</button></div>
    <div class="t">${plata(r.total)}</div><div class="t2">todo el viaje · US$ ${miles(r.dolares)}</div>${s.personas > 1 ? `<div class="t2">${plata(r.porPersona)} cada uno</div>` : ""}${falta > 0 ? `<div class="t2">Faltan ${falta} días</div>` : ""}</section>
  ${midiendo === s.id ? '<div class="avi">⏳ Midiendo la ruta… el número se ajusta solo en unos segundos.</div>' : auto && s.ruta?.est ? '<div class="avi">📏 No pude medir la ruta: los km son estimados y faltan los peajes.<button data-a="medir">🔄 Medir de nuevo</button></div>' : ""}
  <div class="dos"><div class="paso"><span>Noches allá</span><div><button data-a="mas" data-k="noches" data-d="-1" aria-label="Una noche menos">−</button><b>${s.noches}</b><button data-a="mas" data-k="noches" data-d="1" aria-label="Una noche más">+</button></div></div>
    <div class="paso"><span>Personas</span><div><button data-a="mas" data-k="personas" data-d="-1" aria-label="Una persona menos">−</button><b>${s.personas}</b><button data-a="mas" data-k="personas" data-d="1" aria-label="Una persona más">+</button></div></div></div>
  <section class="card"><div class="lab">¿Cómo van?</div>${medios(s)}<div class="lab" style="margin-top:14px">¿Cómo la quieren pasar?</div>
    <div class="ops">${C.NIVELES.map(([i, n], k) => `<button data-a="nivel" data-k="${k}" class="${s.nivel === k ? "on" : ""}" aria-pressed="${s.nivel === k}"><i>${i}</i>${n}</button>`).join("")}</div></section>
  <div class="mosg">${mos("ruta", auto ? "🗺️" : "✈️", "#3b7be02e", auto ? "La ruta" : "Pasajes", plata(r.viaje), auto ? `${miles(s.ruta.km)} km de ida` : `${s.personas} ida y vuelta`)}
    ${mos("aloj", "🏡", "#f59e0b33", "Alojamiento", plata(r.aloj), `${plata(r.valores.aloj.m, r.valores.aloj.mon)} la noche`)}
    ${mos("gastos", "🧾", "#d6336c2b", "Gastos allá", plata(r.gastos), "comida y paseos")}
    ${mos("plata", "💰", "#12a3662e", "La plata", s.fondo ? `<span class="${dif >= 0 ? "verde" : "rojo"}" style="font-size:21px;font-weight:900">${plata(Math.abs(dif))}</span>` : "¿Alcanza?", s.fondo ? (dif >= 0 ? "les sobra" : "les falta") : "poné cuánto tienen")}</div>
  ${r.avisos.map((a) => `<div class="avi">⚠️ ${esc(a)}</div>`).join("")}
  <button class="fuerte wa" data-a="whatsapp">📤 Mandar por WhatsApp</button>
  <button class="sua" data-a="copiar">⧉ Copiar esta para comparar</button>
  <button class="sua" data-a="inicio">🌎 Probar otro lugar</button>
  <p class="pie">Son precios de referencia, no una cotización.<br>Todo lo que tiene ✎ lo podés cambiar.</p>`;
}
const medios = (s) => `<div class="ops"><button data-a="medio" data-k="auto" class="${s.medio === "auto" ? "on" : ""}" aria-pressed="${s.medio === "auto"}" ${enAutoSePuede(s) ? "" : "disabled"}><i>🚗</i>${enAutoSePuede(s) ? "En auto" : "En auto no se llega"}</button><button data-a="medio" data-k="avion" class="${s.medio === "avion" ? "on" : ""}" aria-pressed="${s.medio === "avion"}"><i>✈️</i>En avión</button></div>`;

function dibujo(s) {
  const auto = s.medio === "auto" && s.ruta;
  let p = auto ? s.ruta.dibujo : null;
  if (!p) { const a = s.desde, b = s.destino; p = Array.from({ length: 30 }, (_, i) => { const t = i / 29; return [a.la + (b.la - a.la) * t + Math.sin(Math.PI * t) * Math.abs(b.lo - a.lo) * 0.12, a.lo + (b.lo - a.lo) * t]; }); }
  const W = 480, H = 250, la = p.map((x) => x[0]), lo = p.map((x) => x[1]), cy = (Math.min(...la) + Math.max(...la)) / 2, cx = (Math.min(...lo) + Math.max(...lo)) / 2, f = Math.cos((cy * Math.PI) / 180);
  const e = Math.min((W - 120) / Math.max(0.5, (Math.max(...lo) - Math.min(...lo)) * f), (H - 90) / Math.max(0.5, Math.max(...la) - Math.min(...la)));
  const X = (o) => W / 2 + (o - cx) * f * e, Y = (a) => H / 2 - (a - cy) * e, via = (l) => l.map((x, i) => `${i ? "L" : "M"}${X(x[1]).toFixed(1)} ${Y(x[0]).toFixed(1)}`).join("");
  const tierra = C.contornos().flatMap(([, l]) => l).filter(({ caja: k }) => X(k[3]) > 0 && X(k[2]) < W && Y(k[0]) > 0 && Y(k[1]) < H).map(({ p: q }) => `<path d="${via(q.filter((_, i) => i % 2 === 0))}Z" fill="var(--tierra)" stroke="var(--borde)" stroke-width="1"/>`).join("");
  const pin = (l, c, t) => { const x = X(l.lo), y = Y(l.la), der = x > W * 0.62; return `<circle cx="${x}" cy="${y}" r="7" fill="${c}" stroke="#fff" stroke-width="3"/><text x="${x + (der ? -13 : 13)}" y="${y + 5}" text-anchor="${der ? "end" : "start"}" font-size="16" font-weight="800" fill="var(--texto)" stroke="var(--tarjeta)" stroke-width="4" paint-order="stroke">${esc(t)}</text>`; };
  return `<svg class="mapa" viewBox="0 0 ${W} ${H}" role="img" aria-label="Mapa de ${esc(s.desde.n)} a ${esc(s.destino.n)}"><rect width="${W}" height="${H}" fill="var(--mar)"/>${tierra}<path d="${via(p)}" fill="none" stroke="#e0425f" stroke-width="4.5" stroke-linecap="round" stroke-linejoin="round" ${auto && !s.ruta.est ? "" : 'stroke-dasharray="3 9"'}/>${pin(s.desde, "#3b7be0", s.desde.n)}${pin(s.destino, "#e0425f", s.destino.n)}</svg>`;
}

function ruta(s) {
  const r = C.calcular(s, cot), otro = C.calcular({ ...s, medio: s.medio === "auto" ? "avion" : "auto", ruta: s.ruta || (enAutoSePuede(s) ? C.rutaEstimada(s.desde, s.destino) : null) }, cot);
  const parte = (id) => r.partes.find((p) => p.id === id), hs = (h) => { const m = Math.round(h * 60); return `${Math.floor(m / 60)} h${m % 60 ? ` ${m % 60} min` : ""}`; };
  let h;
  if (s.medio === "auto") {
    const t = s.ruta, nf = parte("nafta");
    h = `<section class="card">${dibujo(s)}<div class="lin"><b class="tot">${miles(t.km)} km de ida</b><span class="suave">${hs(t.horas)}</span></div>
      <p class="suave chico">${t.est ? "Estimado: todavía no pude medir el camino." : r.diasManejo > 1 ? `Son ${r.diasManejo} días de manejo de ida (hasta 8 horas por día), con ${r.nochesPaso / 2} ${r.nochesPaso > 2 ? "noches" : "noche"} en el camino.` : "Se hace en un día."}${t.pasos.length ? ` Cruzan por ${esc(t.pasos.join(" y "))}.` : ""}</p>
      ${t.est && midiendo !== s.id ? '<button class="sua" data-a="medir" style="margin:10px 0 0">🔄 Medir la ruta</button>' : ""}</section>
    <section class="card"><div class="lab">Cuánto sale, ida y vuelta</div>
      ${nf.nafta.map((x) => `<button class="fila" data-a="auto"><span class="ic">⛽</span><span class="x"><span>Nafta en ${esc(C.nombrePais(x.p))}</span> <span class="lap">✎</span><small>${miles(x.km)} km · ${miles(x.l)} litros a ${plata(x.litro)}</small></span><b>${plata(x.t)}</b></button>`).join("")}
      ${["peajes", "balsas", "nochePaso"].map(parte).filter(Boolean).map((p) => fila(p, "monto", `data-k="${p.id}"`)).join("")}
      <div class="lin tot" style="padding-top:10px"><span>Total del viaje</span><b>${plata(r.viaje)}</b></div></section>
    ${t.peajes.length && !s.over.peajes ? `<section class="card"><details><summary>🛣️ Ver los ${t.peajes.length} peajes</summary>${t.peajes.map((p) => filaFija("", esc(p.n), `${esc(p.r)}${!p.vuelta ? " · solo a la ida" : !p.ida ? " · solo a la vuelta" : ""}`, p.m == null ? "sin tarifa" : plata(p.m, p.mon))).join("")}<p>Tarifas de 2026, por cada pasada. Las de Argentina son con TelePASE. Pueden haber subido.</p></details></section>` : ""}`;
  } else {
    h = `<section class="card">${dibujo(s)}${fila(parte("pasaje"), "monto", 'data-k="pasaje"')}
      <p class="suave chico">${s.over.pasaje ? "Es el precio que cargaste vos." : `Estimado por la distancia (${miles(r.kmVuelo)} km), con precios de vuelos desde Buenos Aires de fines de 2026, sin valija despachada. En temporada alta puede salir bastante más: mirá el real y cargalo.`}</p></section>
    <a class="fuerte" target="_blank" rel="noopener" href="https://www.google.com/travel/flights?hl=es-419&curr=USD&q=${encodeURIComponent(`vuelos de ${s.desde.n} a ${s.destino.n}${s.fecha ? ` del ${s.fecha} al ${C.sumarDias(s.fecha, s.noches)}` : ""}`)}">🔎 Ver precios reales de vuelos</a>`;
  }
  if (enAutoSePuede(s)) h += `<section class="card"><div class="lab">¿Y si fueran ${s.medio === "auto" ? "en avión" : "en auto"}?</div><div class="lin"><span>Todo el viaje saldría</span><b>${plata(otro.total)}</b></div><p class="suave chico">${Math.abs(otro.total - r.total) < 1000 ? "Casi lo mismo." : `${plata(Math.abs(otro.total - r.total))} ${otro.total > r.total ? "más" : "menos"} que ${s.medio === "auto" ? "en auto" : "en avión"}.`}${s.medio === "avion" && !s.ruta ? " Con los km estimados." : ""}</p></section>`;
  return cab(s.medio === "auto" ? "La ruta" : "Pasajes", `${esc(s.desde.n)} → ${esc(s.destino.n)}`) + h + (s.medio === "auto" ? `<a class="sua" target="_blank" rel="noopener" href="https://www.google.com/maps/dir/?api=1&origin=${s.desde.la},${s.desde.lo}&destination=${s.destino.la},${s.destino.lo}&travelmode=driving">🗺️ Ver el camino en Google Maps</a>` : "");
}

function aloj(s) {
  const r = C.calcular(s, cot), p = r.partes.find((x) => x.id === "aloj"), mes = +s.fecha.slice(5, 7);
  const llegan = s.fecha ? C.sumarDias(s.fecha, r.nochesPaso / 2) : "", sale = s.fecha ? C.sumarDias(llegan, s.noches) : "", d = encodeURIComponent(`${s.destino.n}, ${C.nombrePais(s.destino.cc)}`);
  const f = s.fecha ? `&checkin=${llegan}&checkout=${sale}` : "";
  return `${cab("Alojamiento", `${noches(s.noches)} en ${esc(s.destino.n)}`)}
  <section class="card">${fila(p, "monto", 'data-k="aloj"')}<p class="suave chico">${s.over.aloj ? "Es el precio que cargaste vos." : `Es un estimado para ${s.personas}, estilo "${C.NIVELES[s.nivel][1]}".${[1, 2, 7].includes(mes) ? " En temporada alta suele salir más." : ""}`}</p></section>
  <section class="card"><div class="lab">Mirá precios de verdad</div><div class="links"><a class="sua" target="_blank" rel="noopener" href="https://www.booking.com/searchresults.es-ar.html?ss=${d}&selected_currency=USD&group_adults=${s.personas}&no_rooms=1&group_children=0${f}">Booking</a><a class="sua" target="_blank" rel="noopener" href="https://www.airbnb.com.ar/s/${d}/homes?currency=USD&adults=${s.personas}${f}">Airbnb</a></div>
    <p class="suave chico" style="margin-top:9px">Si encontrás uno que te gusta, volvé y cargá cuánto sale por noche.</p></section>
  <button class="fuerte" data-a="monto" data-k="aloj">✎ Cargar el precio por noche</button>`;
}
function gastos(s) {
  const r = C.calcular(s, cot), g = (id) => r.partes.find((x) => x.id === id), m = C.monedaDe(s.destino.cc), cambio = cot.porDolar[m];
  const alla = (v) => (m === "ARS" || m === "USD" || !cambio || v.mon === m ? "" : ` · ${plata((v.m * C.enPesos(cot, v.mon)) / C.enPesos(cot, m), m)}`);
  return `${cab("Gastos allá", `${C.NIVELES[s.nivel].join(" ")} · ${s.personas} ${s.personas > 1 ? "personas" : "persona"}`)}
  <section class="card"><div class="ops">${C.NIVELES.map(([i, n], k) => `<button data-a="nivel" data-k="${k}" class="${s.nivel === k ? "on" : ""}" aria-pressed="${s.nivel === k}"><i>${i}</i>${n}</button>`).join("")}</div></section>
  <section class="card">${["comida", "salidas"].map((id) => fila({ ...g(id), detalle: g(id).detalle + alla(r.valores[id]) }, "monto", `data-k="${id}"`)).join("")}
    <button class="fila" data-a="imprevistos"><span class="ic">🧯</span><span class="x"><span>Imprevistos</span> <span class="lap">✎</span><small>${s.imprevistos ?? C.IMPREVISTOS}% de todo el viaje, por las dudas</small></span><b>${plata(g("imprevistos")?.total || 0)}</b></button></section>
  <p class="pie">Los montos por día son para todos juntos.</p>`;
}
function plataV(s) {
  const r = C.calcular(s, cot), dif = s.fondo - r.total, j = C.cuantoJuntar(s.fecha, -dif), fuera = s.destino.cc !== "AR", m = C.monedaDe(s.destino.cc);
  return `${cab("La plata", "cuánto sale y si les alcanza")}
  <section class="card"><div class="lab">¿Cuánta plata tienen para esto?</div><button class="fila" data-a="fondo"><span class="ic">💰</span><span class="x"><span>${s.fondo ? "Tienen" : "Cargar cuánto tienen"}</span> <span class="lap">✎</span></span><b>${s.fondo ? plata(s.fondo) : "$0"}</b></button>
    ${s.fondo ? `<div class="bar"><i style="width:${Math.min(100, (s.fondo / r.total) * 100)}%;background:${dif >= 0 ? "#12a366" : "#e8622a"}"></i></div><div class="lin"><b class="tot ${dif >= 0 ? "verde" : "rojo"}">${dif >= 0 ? "Les sobran" : "Les faltan"} ${plata(Math.abs(dif))}</b></div>
    <p class="suave chico">${dif >= 0 ? "" : j ? `Juntando ${plata(j.monto)} ${j.cada} llegan a tiempo (${j.veces} ${j.cada === "por mes" ? (j.veces > 1 ? "meses" : "mes") : j.veces > 1 ? "semanas" : "semana"}).` : "Poné la fecha y te digo cuánto juntar por mes."}</p>` : ""}</section>
  <section class="card"><div class="lab">En qué se va</div>${r.partes.map((p) => filaFija(p.icono, p.nombre, esc(p.detalle), plata(p.total))).join("")}<div class="lin tot" style="padding-top:10px"><span>Total</span><b>${plata(r.total)}</b></div></section>
  ${fuera ? `<section class="card"><div class="lab">¿Cómo pagan lo de afuera?</div><div class="ops"><button data-a="tarjeta" data-k="0" class="${s.tarjeta ? "" : "on"}" aria-pressed="${!s.tarjeta}"><i>💵</i>Con dólares</button><button data-a="tarjeta" data-k="1" class="${s.tarjeta ? "on" : ""}" aria-pressed="${s.tarjeta}"><i>💳</i>Tarjeta en pesos (+30%)</button></div></section>` : ""}
  <section class="card"><div class="lab">El cambio que usé</div><button class="fila" data-a="dolar"><span class="ic">🇺🇸</span><span class="x"><span>Dólar oficial</span> <span class="lap">✎</span><small>${cot.aprox ? "aproximado, de diciembre de 2026" : cot.fecha ? `del ${fechaCorta(cot.fecha)}` : ""}</small></span><b>${plata(cot.oficial)}</b></button>
    ${m !== "ARS" && m !== "USD" && cot.porDolar[m] ? filaFija(C.bandera(s.destino.cc), `1 dólar allá`, "cambio de mercado", plata(cot.porDolar[m], m)) : ""}</section>
  <section class="card"><details><summary>ℹ️ De dónde salen los precios</summary><p>Peajes, nafta y comida de Argentina y Chile: los mismos que usa la app.</p><p>Otros países: gasto diario promedio por persona de HelloSafe 2026, repartido entre dormir, comer y pasear según BudgetYourTrip.</p><p>Alojamiento en Argentina: iProfesional (28/11/2026) y La Capital (2/12/2026). Vuelos: iProfesional, La Capital y Kayak, noviembre y diciembre de 2026. Nafta de afuera: GlobalPetrolPrices, 2026.</p><p>Son promedios para tener una idea. Lo que cargues vos a mano siempre manda.</p></details></section>`;
}
function pintar() {
  const s = actual(); if (vista !== "inicio" && !s) vista = "inicio";
  if (s && s.medio === "auto" && !s.ruta) s.ruta = C.rutaEstimada(s.desde, s.destino);
  $("#app").innerHTML = vista === "inicio" ? inicio() : { panel, ruta, aloj, gastos, plata: plataV }[vista](s);
}

/* ---------- ventanitas ---------- */
function hoja(html, alta) { if (!$("#hoja").innerHTML) history.pushState({ v: vista, a: abierta }, ""); $("#hoja").innerHTML = `<div class="fondo" data-a="cerrar"><div class="hoja ${alta ? "alta" : ""}" role="dialog" aria-modal="true">${html}</div></div>`; $("#hoja input")?.focus(); }
const cerrar = () => { if ($("#hoja").innerHTML) history.back(); };
/** Cierra la ventanita y recién ahí sigue (el Atrás del teléfono y el navegador van en orden). */
const cerrarY = (f) => { if (!$("#hoja").innerHTML) return f(); addEventListener("popstate", () => f(), { once: true }); history.back(); };

function pedirLugar(titulo, alElegir) {
  hoja(`<h2>${titulo}</h2><p>Ciudad, pueblo o isla de cualquier país.</p><input id="bus" autocomplete="off" enterkeyhint="search" placeholder="Ej. Florianópolis" aria-label="Lugar"><div class="sug" id="sug"></div>`, true);
  let lista = [], t, n = 0;
  const mostrar = (nota) => { const c = $("#sug"); if (c) c.innerHTML = lista.map((l, i) => `<button data-s="${i}"><i>${C.bandera(l.cc)}</i><span><b>${esc(l.n)}</b><small>${esc([l.d, C.nombrePais(l.cc)].filter(Boolean).join(", "))}</small></span></button>`).join("") + (nota ? `<p style="margin-top:12px">${nota}</p>` : ""); };
  $("#bus").addEventListener("input", (e) => {
    const q = e.target.value; clearTimeout(t); const mio = ++n; const ya = conocidos(q); lista = ya; mostrar(q.trim().length >= 3 ? "Buscando…" : "");
    if (q.trim().length < 3) return;
    t = setTimeout(async () => {
      let nota = "";
      try { const l = await buscarLugares(q.trim()); if (mio !== n) return; lista = ya.slice(); for (const x of l) if (x.cc && !lista.some((y) => mismo(x, y))) lista.push(x); lista = lista.slice(0, 9); if (!lista.length) nota = "No lo encontré. Probá con la ciudad más cercana."; }
      catch { if (mio !== n) return; nota = ya.length ? "" : "No pude buscar: revisá internet y probá de nuevo."; }
      mostrar(nota);
    }, 350);
  });
  $("#sug").addEventListener("click", (e) => { const b = e.target.closest("[data-s]"); if (b) { const l = lista[b.dataset.s]; cerrarY(() => alElegir(l)); } });
}
const TITULOS = { aloj: ["Alojamiento", "Cuánto sale una noche, para todos."], comida: ["Comida", "Cuánto gastan por día, entre todos."], salidas: ["Paseos y salidas", "Cuánto gastan por día, entre todos."], pasaje: ["Pasaje", "Ida y vuelta, por persona."],
  nochePaso: ["Dormir en el camino", "Cuánto sale cada noche de paso, para todos."], peajes: ["Peajes", "Todos los peajes, ida y vuelta."], balsas: ["Balsa", "Todos los cruces, ida y vuelta."] };
const enCampo = (n) => (n ? String(Math.round(n * 100) / 100).replace(".", ",") : "");
function pedirMonto(k) {
  const s = actual(), v = s.over[k], m = C.monedaDe(s.destino.cc), mons = ["ARS", "USD", ...(m !== "ARS" && m !== "USD" && cot.porDolar[m] ? [m] : [])];
  let mon = v && mons.includes(v.mon) ? v.mon : ["aloj", "pasaje", "nochePaso"].includes(k) ? "USD" : s.destino.cc !== "AR" && mons[2] ? mons[2] : "ARS";
  hoja(`<h2>${TITULOS[k][0]}</h2><p>${TITULOS[k][1]}</p><input class="grande" id="mon" inputmode="decimal" autocomplete="off" placeholder="0" value="${v ? enCampo(v.m) : ""}" aria-label="Monto">
    <div class="mons">${mons.map((x) => `<button data-m="${x}" class="${x === mon ? "on" : ""}">${x === "ARS" ? "🇦🇷 Pesos" : x === "USD" ? "🇺🇸 Dólares" : `${C.bandera(s.destino.cc)} ${C.simbolo(x)}`}</button>`).join("")}</div>
    <button class="fuerte" id="ok">Guardar</button>${v ? '<button class="sua" id="est">Volver al estimado</button>' : ""}`);
  $(".mons").onclick = (e) => { const b = e.target.closest("[data-m]"); if (b) { mon = b.dataset.m; document.querySelectorAll(".mons button").forEach((x) => x.classList.toggle("on", x === b)); } };
  $("#ok").onclick = () => { const t = $("#mon").value.trim(); if (!t) return decir("Escribí un monto"); const n = C.aNumero(t); cerrarY(() => cambiar({ over: { ...s.over, [k]: { m: n, mon } } })); };
  if (v) $("#est").onclick = () => cerrarY(() => { const o = { ...s.over }; delete o[k]; cambiar({ over: o }); });
}
function pedirNumero(titulo, ayuda, campos, alGuardar) {
  hoja(`<h2>${titulo}</h2><p>${ayuda}</p>${campos.map(([id, n, v]) => `<label class="lab" for="n_${id}">${n}</label><input class="grande" id="n_${id}" inputmode="decimal" autocomplete="off" placeholder="0" value="${enCampo(v)}" style="margin-bottom:12px">`).join("")}<button class="fuerte" id="ok">Guardar</button>`);
  $("#ok").onclick = () => { const r = campos.map(([id]) => C.aNumero($(`#n_${id}`).value)); cerrarY(() => alGuardar(...r)); };
}
function whatsapp(s) {
  const r = C.calcular(s, cot);
  const t = [`🧪 *Simulación: ${s.destino.n}* ${C.bandera(s.destino.cc)}`, `${s.medio === "auto" ? "🚗 En auto" : "✈️ En avión"} desde ${s.desde.n} · ${noches(s.noches)} · ${s.personas} ${s.personas > 1 ? "personas" : "persona"}`, s.fecha ? `📅 Salida: ${fechaCorta(s.fecha)}` : "", "",
    ...r.partes.filter((p) => p.total > 0).map((p) => `${p.icono} ${p.nombre}: ${plata(p.total)}`), "", `*Total: ${plata(r.total)}* (US$ ${miles(r.dolares)})`, "_Precios de referencia_"].filter((x, i, a) => x || a[i - 1]).join("\n");
  open("https://wa.me/?text=" + encodeURIComponent(t), "_blank", "noopener");
}

const ACC = {
  atras: () => (history.state?.v ? history.back() : ir("inicio", true)),
  cerrar: (b, e) => { if (e.target === b) cerrar(); },
  buscar: () => pedirLugar("¿A dónde se irían?", nueva), idea: (b) => nueva(LUGARES.find((l) => l.n === b.dataset.n)),
  abrir: (b) => { abierta = b.dataset.i; ir("panel"); const s = actual(); if (s.medio === "auto" && s.ruta?.est && midiendo !== s.id) medir(s); },
  quitar: (b) => { const s = sims.find((x) => x.id === b.dataset.i); hoja(`<h2>¿Sacar ${esc(s.destino.n)}?</h2><p>Se borra esta simulación. El viaje de la app no se toca.</p><button class="fuerte" id="ok">Sacar</button><button class="sua" id="no">Dejarla</button>`); $("#no").onclick = cerrar; $("#ok").onclick = () => cerrarY(() => { sims = sims.filter((x) => x !== s); guardar("lista", sims); pintar(); }); },
  ver: (b) => ir(b.dataset.v), inicio: () => { abierta = null; ir("inicio"); },
  mas: (b) => { const k = b.dataset.k, s = actual(); cambiar({ [k]: Math.min(k === "noches" ? 90 : 12, Math.max(1, s[k] + +b.dataset.d)) }); $(`[data-k="${k}"][data-d="${b.dataset.d}"]`)?.focus({ preventScroll: true }); },
  nivel: (b) => cambiar({ nivel: +b.dataset.k }), tarjeta: (b) => cambiar({ tarjeta: b.dataset.k === "1" }),
  medio: (b) => { const s = actual(); cambiar({ medio: b.dataset.k }); if (s.medio === "auto" && (!s.ruta || s.ruta.est) && midiendo !== s.id) medir(s); },
  medir: () => medir(actual()), copiar: () => { const s = { ...structuredClone(actual()), id: Date.now().toString(36) }; sims.unshift(s); guardar("lista", sims); abierta = s.id; ir("panel", true); decir("Copia lista: cambiá lo que quieras. La otra quedó guardada."); },
  whatsapp: () => whatsapp(actual()), monto: (b) => pedirMonto(b.dataset.k),
  desde: () => pedirLugar("¿De dónde salen?", (l) => { const s = actual(); Object.assign(s, { desde: l, ruta: null }); if (!enAutoSePuede(s)) s.medio = "avion"; cambiar({}); if (s.medio === "auto") medir(s); }),
  fecha: () => { const s = actual(); hoja(`<h2>¿Cuándo salen?</h2><p>Con la fecha te digo cuánto juntar por mes.</p><input type="date" id="fe" value="${s.fecha}" aria-label="Fecha de salida" style="margin-bottom:12px"><button class="fuerte" id="ok">Guardar</button>${s.fecha ? '<button class="sua" id="sin">Sin fecha</button>' : ""}`); $("#ok").onclick = () => { const f = $("#fe").value; cerrarY(() => cambiar({ fecha: f })); }; if (s.fecha) $("#sin").onclick = () => cerrarY(() => cambiar({ fecha: "" })); },
  fondo: () => pedirNumero("¿Cuánta plata tienen?", "En pesos. Es solo para esta simulación.", [["f", "Pesos", actual().fondo]], (f) => cambiar({ fondo: f })),
  imprevistos: () => pedirNumero("Imprevistos", "Qué porcentaje suman por las dudas. Con 0 no se suma nada.", [["i", "Porcentaje", actual().imprevistos ?? C.IMPREVISTOS]], (i) => cambiar({ imprevistos: Math.min(100, i) })),
  auto: () => { const s = actual(); pedirNumero("El auto", "Cuánto rinde y a cuánto está la nafta acá.", [["k", "Kilómetros por litro", s.kml], ["l", "Litro de súper en Argentina ($)", s.litro || Math.round(C.litroEn("AR", s, cot))]], (k, l) => { if (k > 0) base.kml = k; if (l > 0) base.litro = l; guardar("base", base); cambiar({ kml: k > 0 ? k : s.kml, litro: l }); }); },
  dolar: () => pedirNumero("Dólar oficial", "Cuántos pesos sale un dólar. Vale para todas las simulaciones.", [["d", "Pesos por dólar", cot.oficial]], (d) => { if (d > 0) { cot = { ...cot, oficial: d, aprox: false, fecha: "" }; guardar("cot", cot); pintar(); } }),
};
document.addEventListener("click", (e) => { const b = e.target.closest("[data-a]"); if (b) ACC[b.dataset.a]?.(b, e); });
document.addEventListener("keydown", (e) => { if (e.key === "Escape") cerrar(); if (e.key === "Enter" && e.target.id !== "bus" && e.target.matches("#hoja input")) $("#ok")?.click(); });

history.replaceState({ v: "inicio", a: null }, "");
pintar(); cotizaciones();
if ("serviceWorker" in navigator && location.protocol === "https:") navigator.serviceWorker.register("sw.js").catch(() => {});
