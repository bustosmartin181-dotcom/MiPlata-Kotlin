/* 🧮 Las cuentas del simulador (sin pantalla ni internet, para poder probarlas: herramientas/web-simulador/prueba.mjs).
   Los peajes, países, balsas y la guía de Argentina y Chile son los mismos de la app (datos.js). */
import D from "./datos.js";

export const NIVELES = [["🛒", "Cuidando"], ["🍽️", "Normal"], ["🦐", "Dándose gustos"]];
export const PERCEPCION = 0.3;          // tarjeta en pesos, compras en el exterior
export const PARADAS = 1.15;            // las horas del mapa son sin paradas
export const NOCHE_PASO_USD = 50;
export const IMPREVISTOS = 10;
/* Respaldo si no hay internet ni cotizaciones de la app: Banco Nación 23/12/2026; los demás, aproximados de diciembre 2026 */
export const COT_RESPALDO = { fecha: "2026-12-23", oficial: 1655, porDolar: { USD: 1, CLP: 1015, BRL: 5.73, UYU: 40, EUR: 0.86 }, aprox: true };

/* Gasto de un día por persona en cada país, en US$: HelloSafe 2026 (131 países; dólar canadiense a 0,72).
   Es todo junto (dormir, comer, moverse y pasear); el reparto 44/30/26 es el de Uruguay en BudgetYourTrip. */
const CAD = 0.72, PARTE = { aloj: 0.44, comida: 0.30, salidas: 0.26 };
const DIA_CAD = { AE: 314, AT: 206, AU: 213, BB: 471, BE: 193, BO: 66, BR: 101, BS: 310, CA: 216, CH: 357, CL: 137, CN: 98, CO: 56, CR: 143, CU: 50, CZ: 139,
  DE: 205, DK: 244, DO: 187, EC: 79, EG: 140, ES: 205, FI: 213, FR: 268, GB: 245, GR: 249, GT: 62, HR: 129, HU: 107, ID: 73, IE: 193, IL: 154, IN: 51, IS: 261,
  IT: 227, JM: 165, JP: 145, KR: 134, MA: 85, MV: 382, MX: 152, MY: 103, NI: 68, NL: 239, NO: 226, NZ: 175, PA: 98, PE: 74, PH: 81, PL: 84, PR: 271, PT: 184,
  PY: 95, RO: 106, RU: 88, SE: 180, SG: 194, TH: 100, TR: 213, US: 354, UY: 100, VN: 75, ZA: 116 };
const ESCALA = { aloj: [0.55, 1, 1.8], comida: [0.6, 1, 1.8], salidas: [0.4, 1, 2] };
/* Dos personas, una noche en Argentina, en US$: iProfesional 28/11/2026 y La Capital 2/12/2026 (enero 2027), llevado de 4 a 2 personas */
const ALOJ_AR = [35, 60, 110], ALOJ_PATAGONIA = [55, 95, 170];
/* Súper por litro en US$: GlobalPetrolPrices (5/10/2026; Perú 29/6/2026). Argentina y Chile salen de la app. */
const LITRO_USD = { BR: 1.262, UY: 2.256, PY: 1.281, BO: 0.58, PE: 1.566, CO: 1.313, EC: 0.848 };
/* Ida y vuelta por persona en US$ según la distancia: iProfesional 13/11/2026, La Capital 2/12/2026 y Kayak (dic 2026) */
const VUELO = [[0, 90], [1000, 130], [1500, 200], [2000, 300], [4000, 480], [6000, 650], [7500, 900], [10000, 1250], [15000, 1700], [20000, 2000]];

export const EN_AUTO = ["AR", "CL", "UY", "BR", "PY", "BO", "PE"];
const EURO = "ES IT FR DE PT NL BE AT IE GR FI HR".split(" ");
const MONEDA = { AR: "ARS", CL: "CLP", BR: "BRL", UY: "UYU", PY: "PYG", BO: "BOB", PE: "PEN", CO: "COP", MX: "MXN", GB: "GBP", DO: "DOP" };
const SIMBOLO = { ARS: "$", USD: "US$", CLP: "CLP", BRL: "R$", EUR: "€", UYU: "UYU", PYG: "₲", BOB: "Bs", PEN: "S/", COP: "COP", MXN: "MXN", GBP: "£", DOP: "RD$" };
export const monedaDe = (cc) => MONEDA[cc] || (EURO.includes(cc) ? "EUR" : "USD");
export const simbolo = (m) => SIMBOLO[m] || m;
export const bandera = (cc) => (/^[A-Z]{2}$/.test(cc || "") ? String.fromCodePoint(...[...cc].map((c) => 127397 + c.charCodeAt(0))) : "🌎");
let nombres; try { nombres = new Intl.DisplayNames(["es"], { type: "region" }); } catch { /* navegador viejo */ }
export const nombrePais = (cc) => { try { return nombres?.of(cc) || cc; } catch { return cc; } };

export const miles = (n) => String(Math.round(Math.abs(n))).replace(/\B(?=(\d{3})+$)/g, ".");
export function plata(n, m = "ARS") {
  const s = n < 0 ? "−" : "", conDec = m !== "ARS" && m !== "CLP" && m !== "PYG" && Math.abs(n) < 100 && Math.abs(n % 1) > 0.005;
  return `${s}${simbolo(m)}${m === "ARS" ? "" : " "}${conDec ? Math.abs(n).toFixed(2).replace(".", ",") : miles(n)}`;
}
/** "1.234.567", "85,5", "85.5" → número. */
export function aNumero(t) {
  t = String(t).replace(/[^\d.,]/g, "");
  if (t.includes(",")) t = t.replace(/\./g, "").replace(",", ".");
  else if (/^\d{1,3}(\.\d{3})+$/.test(t)) t = t.replace(/\./g, "");
  const n = parseFloat(t); return Number.isFinite(n) ? n : 0;
}

/* ---------- distancias y países ---------- */
const rad = (g) => (g * Math.PI) / 180;
export function kmEntre(la1, lo1, la2, lo2) {
  const a = Math.sin(rad(la2 - la1) / 2) ** 2 + Math.cos(rad(la1)) * Math.cos(rad(la2)) * Math.sin(rad(lo2 - lo1) / 2) ** 2;
  return 12742 * Math.asin(Math.min(1, Math.sqrt(a)));
}
/** Un camino codificado (polyline) → [[lat, lon]…] */
export function decodificar(t, escala) {
  const r = []; let i = 0, a = 0, o = 0;
  const n = () => { let x = 0, s = 0, b; do { b = t.charCodeAt(i++) - 63; x |= (b & 31) << s; s += 5; } while (b >= 32); return x & 1 ? ~(x >> 1) : x >> 1; };
  while (i < t.length) { a += n(); o += n(); r.push([a / escala, o / escala]); }
  return r;
}
let _cont;
export function contornos() {
  return (_cont ||= Object.entries(D.contornos).map(([cc, l]) => [cc, l.map((t) => {
    const p = decodificar(t, 1000), la = p.map((x) => x[0]), lo = p.map((x) => x[1]);
    return { p, caja: [Math.min(...la), Math.max(...la), Math.min(...lo), Math.max(...lo)] };
  })]));
}
export function paisDe(la, lo) {
  for (const [cc, l] of contornos()) for (const { p, caja } of l) {
    if (la < caja[0] || la > caja[1] || lo < caja[2] || lo > caja[3]) continue;
    let si = false;
    for (let i = 0, j = p.length - 1; i < p.length; j = i++)
      if (p[i][0] > la !== p[j][0] > la && lo < ((p[j][1] - p[i][1]) * (la - p[i][0])) / (p[j][0] - p[i][0]) + p[i][1]) si = !si;
    if (si) return cc;
  }
  return null;
}
/** Un punto cada [cada] km más o menos: saca los que sobran y agrega en las rectas largas. */
export function parejo(puntos, cada = 1.5) {
  const r = [puntos[0]];
  for (let i = 1; i < puntos.length; i++) {
    const a = r[r.length - 1], b = puntos[i], d = kmEntre(a[0], a[1], b[0], b[1]);
    if (d < cada && i < puntos.length - 1) continue;
    for (let k = 1, n = Math.max(1, Math.round(d / cada)); k <= n; k++) r.push([a[0] + ((b[0] - a[0]) * k) / n, a[1] + ((b[1] - a[1]) * k) / n]);
  }
  return r;
}
const acumulado = (p) => { const a = [0]; for (let i = 1; i < p.length; i++) a.push(a[i - 1] + kmEntre(p[i - 1][0], p[i - 1][1], p[i][0], p[i][1])); return a; };

/** Los países del camino con sus km, y los pasos de frontera (como PaisesRuta.kt). */
export function paisesDelCamino(puntos, km) {
  if (puntos.length < 2 || km <= 0) return { tramos: [], pasos: [] };
  const p = parejo(puntos), ac = acumulado(p), esc = km / (ac[ac.length - 1] || 1), l = []; let ahora = null;
  p.forEach((x, i) => {
    const c = paisDe(x[0], x[1]) || ahora; if (!c) return;
    const paso = i ? (ac[i] - ac[i - 1]) * esc : 0;
    if (!l.length) l.push({ p: c, km: ac[i] * esc, x }); else if (c === ahora) l[l.length - 1].km += paso; else l.push({ p: c, km: paso, x });
    ahora = c;
  });
  const r = [];
  for (const t of l) {
    const u = r[r.length - 1];
    if (u && (t.p === u.p || t.km < 8)) u.km += t.km;
    else if (r.length === 1 && u.km < 8) r[0] = { p: t.p, km: t.km + u.km, x: u.x };
    else r.push(t);
  }
  const pasos = r.slice(1).map((b, i) => {
    const a = r[i];
    const c = D.pasos.filter(([, x, y]) => (x === a.p && y === b.p) || (x === b.p && y === a.p)).map((q) => [q[0], kmEntre(q[3], q[4], b.x[0], b.x[1])]).filter((q) => q[1] < 25).sort((q, w) => q[1] - w[1])[0];
    return c ? c[0] : `frontera con ${nombrePais(b.p === "AR" ? a.p : b.p)}`;
  });
  return { tramos: r.map((t) => ({ p: t.p, km: Math.round(t.km) })), pasos };
}

/* ---------- peajes y balsas sobre la ruta ---------- */
function aTramo(la, lo, a, b) {
  const kx = 111.32 * Math.cos(rad(la)), ky = 110.57, px = (lo - a[1]) * kx, py = (la - a[0]) * ky, bx = (b[1] - a[1]) * kx, by = (b[0] - a[0]) * ky;
  const l2 = bx * bx + by * by, t = l2 <= 0 ? 0 : Math.min(1, Math.max(0, (px * bx + py * by) / l2));
  return Math.hypot(px - t * bx, py - t * by);
}
const cruza = (puntos, la, lo, radio) => {
  for (let i = 0; i < puntos.length - 1; i++) {
    const a = puntos[i], b = puntos[i + 1];
    if (la > Math.max(a[0], b[0]) + 0.3 || la < Math.min(a[0], b[0]) - 0.3 || lo > Math.max(a[1], b[1]) + 0.3 || lo < Math.min(a[1], b[1]) - 0.3) continue;
    if (aTramo(la, lo, a, b) <= radio) return i;
  }
  return -1;
};
/** Las plazas por las que pasa: {n, r, m (null = sin tarifa), mon, ida, vuelta} (como PeajesRuta.deRuta). */
export function peajesDelCamino(puntos) {
  if (puntos.length < 2) return [];
  const sobre = (l, radio) => l.map((p) => [cruza(puntos, p[2], p[3], radio), p]).filter((x) => x[0] >= 0).sort((a, b) => a[0] - b[0]).map((x) => x[1]);
  const ar = sobre(D.ar, 4), cl = sobre(D.cl, 0.35);
  const g = cl.findIndex((p) => p[0] === "Guardia Vieja");
  if (g >= 0 && cl.some((p) => p[3] < -70.9)) cl.splice(g + 1, 0, D.panquehue);
  const r = ar.map((p) => ({ n: p[0], r: p[1], m: p[4], mon: "ARS", ida: true, vuelta: true }));
  if (g >= 0) r.push({ n: "Las Cuevas (Cristo Redentor)", r: "Ruta 7, Mendoza", m: D.cuevas, mon: "ARS", ida: true, vuelta: false });
  return r.concat(cl.map((p) => ({ n: p[0], r: p[1], m: p[4], mon: "CLP", ida: p[0] !== "Guardia Vieja", vuelta: true })));
}
export function balsasDelCamino(puntos, marcadas = []) {
  const cerca = (la, lo) => D.balsas.find((b) => kmEntre(la, lo, b[1], b[2]) <= 12);
  const r = [];
  for (const m of marcadas) {
    const c = cerca(m.la, m.lo);
    if (c && r.some((x) => x.n === c[0])) continue;
    r.push(c ? { n: c[0], m: c[3], mon: c[4] } : { n: m.n || "Balsa", m: null, mon: "USD" });
  }
  for (const c of D.balsas) if (!r.some((x) => x.n === c[0]) && cruza(puntos, c[1], c[2], 3) >= 0) r.push({ n: c[0], m: c[3], mon: c[4] });
  return r;
}

/** Lee la respuesta del mapa (OSRM con steps y polyline) → la ruta lista para guardar. null = no hay camino. */
export function leerRuta(js) {
  const r = js?.code === "Ok" && js.routes?.[0];
  if (!r || !(r.distance > 0)) return null;
  const km = Math.round(r.distance / 1000), puntos = decodificar(r.geometry, 1e5), marcadas = []; let seguida = false;
  for (const s of (r.legs || []).flatMap((l) => l.steps || [])) {
    if (s.mode !== "ferry") { seguida = false; continue; }
    if (!seguida) marcadas.push({ n: s.name, la: s.maneuver.location[1], lo: s.maneuver.location[0] });
    seguida = true;
  }
  const paso = Math.max(1, Math.floor(puntos.length / 120));
  return { km, horas: r.duration / 3600, est: false, ...paisesDelCamino(puntos, km), peajes: peajesDelCamino(puntos), balsas: balsasDelCamino(puntos, marcadas),
    dibujo: puntos.filter((_, i) => i % paso === 0 || i === puntos.length - 1).map(([a, b]) => [+a.toFixed(3), +b.toFixed(3)]) };
}
/** Sin internet: línea recta + 30%, a 80 km/h. Se avisa que es estimada y no lleva peajes. */
export function rutaEstimada(a, b) {
  const km = Math.round(kmEntre(a.la, a.lo, b.la, b.lo) * 1.3), t = paisesDelCamino([[a.la, a.lo], [b.la, b.lo]], km);
  return { km, horas: km / 80, est: true, tramos: t.tramos, pasos: [], peajes: [], balsas: [], dibujo: [[a.la, a.lo], [b.la, b.lo]] };
}

/* ---------- lo que sale ---------- */
export const enPatagonia = (la, lo) => la < -41 || (la < -40 && lo < -62.5) || (la < -37 && lo < -67.5);
export const vueloUsd = (km) => {
  for (let i = 1; i < VUELO.length; i++) if (km <= VUELO[i][0]) { const [a, x] = VUELO[i - 1], [b, y] = VUELO[i]; return Math.round((x + ((y - x) * (km - a)) / (b - a)) / 10) * 10; }
  return VUELO[VUELO.length - 1][1];
};
export const habitaciones = (n) => (n <= 2 ? 1 : 1 + (n - 2) * 0.25);   // un lugar más grande sale más, pero no el doble
export const conReferencia = (cc) => cc === "AR" || cc in DIA_CAD;
/** Lo que se estima por noche (todos) y por día (por persona), con su moneda. */
export function referencia(dest, nivel) {
  const cc = dest.cc;
  if (cc === "AR") {
    const pat = dest.la < 0 && enPatagonia(dest.la, dest.lo), [c, s] = D.guiaAr[nivel];
    return { aloj: { m: (pat ? ALOJ_PATAGONIA : ALOJ_AR)[nivel], mon: "USD" }, comida: { m: (pat ? Math.round((c * 1.1) / 500) * 500 : c) / 2, mon: "ARS" }, salidas: { m: s / 2, mon: "ARS" } };
  }
  const dia = (DIA_CAD[cc] || 150) * CAD, r5 = (x) => Math.max(5, Math.round(x / 5) * 5);
  const aloj = { m: r5(dia * 2 * PARTE.aloj * ESCALA.aloj[nivel]), mon: "USD" };
  if (cc === "CL") { const [c, s] = D.guiaCl[nivel]; return { aloj, comida: { m: c / 2, mon: "CLP" }, salidas: { m: s / 2, mon: "CLP" } }; }
  return { aloj, comida: { m: Math.round(dia * PARTE.comida * ESCALA.comida[nivel]), mon: "USD" }, salidas: { m: Math.round(dia * PARTE.salidas * ESCALA.salidas[nivel]), mon: "USD" } };
}

/** 1 unidad de [mon] en pesos argentinos, al oficial. 0 = no tengo ese cambio. */
export const enPesos = (cot, mon) => (mon === "ARS" ? 1 : mon === "USD" ? cot.oficial : cot.porDolar[mon] > 0 ? cot.oficial / cot.porDolar[mon] : 0);
export function litroEn(cc, s, cot) {
  if (cc === "AR") return s.litro || D.superAr;
  if (cc === "CL" && enPesos(cot, "CLP")) return D.bencina * enPesos(cot, "CLP");
  return (LITRO_USD[cc] || 1.4) * cot.oficial;
}
export const diasManejo = (horas, max = 8) => (horas > 0 ? Math.max(1, Math.ceil((horas * PARADAS) / max - 0.05)) : 0);

/** Toda la cuenta de una simulación. s.over = lo que Martin corrigió a mano: {aloj, comida, salidas, pasaje, nochePaso, peajes, balsas}, cada uno {m, mon}. */
export function calcular(s, cot) {
  const o = s.over || {}, n = Math.max(1, s.personas), noches = Math.max(1, s.noches), auto = s.medio === "auto", fuera = s.destino.cc !== "AR";
  const ref = referencia(s.destino, s.nivel), recargo = s.tarjeta ? 1 + PERCEPCION : 1;
  const pesos = (v, afuera) => { const u = enPesos(cot, v.mon) || cot.oficial; return v.m * u * (afuera && v.mon !== "ARS" ? recargo : 1); };
  const partes = [];
  const sumar = (id, icono, nombre, total, detalle, extra = {}) => partes.push({ id, icono, nombre, total: Math.round(total), detalle, mano: !!o[id], ...extra });
  const kmVuelo = kmEntre(s.desde.la, s.desde.lo, s.destino.la, s.destino.lo);

  let dias = 0, paso = 0; const avisos = [];
  if (auto && s.ruta) {
    const r = s.ruta, kml = s.kml || 12;
    dias = diasManejo(r.horas, s.horasMax || 8); paso = Math.max(0, dias - 1) * 2;
    const tramos = r.tramos.length ? r.tramos : [{ p: s.desde.cc || "AR", km: r.km }], porPais = {};
    tramos.forEach((t) => (porPais[t.p] = (porPais[t.p] || 0) + t.km));
    const nafta = Object.entries(porPais).map(([p, km]) => ({ p, km: km * 2, l: (km * 2) / kml, litro: litroEn(p, s, cot), t: ((km * 2) / kml) * litroEn(p, s, cot) * (p !== "AR" ? recargo : 1) }));
    sumar("nafta", "⛽", "Nafta", nafta.reduce((a, x) => a + x.t, 0), `${miles(r.km * 2)} km ida y vuelta · ${miles((r.km * 2) / kml)} litros`, { nafta, fijo: true });
    const veces = (p) => (p.ida ? 1 : 0) + (p.vuelta ? 1 : 0), sinP = r.peajes.filter((p) => p.m == null).length;
    const cant = r.peajes.reduce((a, p) => a + veces(p), 0);
    const tolls = r.peajes.reduce((a, p) => a + (p.m || 0) * enPesos(cot, p.mon) * veces(p), 0);
    const otros = Object.keys(porPais).filter((p) => !["AR", "CL"].includes(p));
    sumar("peajes", "🛣️", "Peajes", o.peajes ? pesos(o.peajes) : tolls, o.peajes ? "cargado a mano, ida y vuelta" : r.est ? "falta medir la ruta" : cant ? `${cant} pagos entre ida y vuelta` : "no encontré en esta ruta");
    if (!o.peajes && sinP) avisos.push(`Hay ${sinP} ${sinP > 1 ? "peajes sin tarifa: no están sumados" : "peaje sin tarifa: no está sumado"}.`);
    if (!o.peajes && otros.length) avisos.push(`No tengo los peajes de ${otros.map(nombrePais).join(" ni de ")}: tocá Peajes y cargalos.`);
    if (r.balsas.length) {
      const falta = r.balsas.some((b) => b.m == null);
      sumar("balsas", "⛴️", "Balsa", o.balsas ? pesos(o.balsas) : r.balsas.reduce((a, b) => a + (b.m || 0) * enPesos(cot, b.mon) * 2, 0), r.balsas.map((b) => b.n).join(" · ") + (falta && !o.balsas ? " · falta el precio" : ""));
      if (falta && !o.balsas) avisos.push("Hay una balsa en el camino y no sé cuánto sale: tocá Balsa y cargala.");
    }
    if (paso) {
      const v = o.nochePaso || { m: Math.round(NOCHE_PASO_USD * habitaciones(n)), mon: "USD" };
      sumar("nochePaso", "🛏️", "Dormir en el camino", pesos(v) * paso, `${paso} noches × ${plata(v.m, v.mon)}`);
    }
  } else if (!auto) {
    const v = o.pasaje || { m: vueloUsd(kmVuelo), mon: "USD" };
    sumar("pasaje", "✈️", "Pasajes", pesos(v, fuera) * n, `${n} × ${plata(v.m, v.mon)} ida y vuelta`);
  }
  const a = o.aloj || { m: Math.round(ref.aloj.m * habitaciones(n)), mon: ref.aloj.mon };
  sumar("aloj", "🏡", "Alojamiento", pesos(a, fuera) * noches, `${noches} ${noches > 1 ? "noches" : "noche"} × ${plata(a.m, a.mon)}`);
  const c = o.comida || { m: ref.comida.m * n, mon: ref.comida.mon }, dc = noches + paso;
  sumar("comida", "🍽️", "Comida", pesos(c, fuera) * dc, `${dc} ${dc > 1 ? "días" : "día"} × ${plata(c.m, c.mon)}${paso ? " (con los de ruta)" : ""}`);
  const p = o.salidas || { m: ref.salidas.m * n, mon: ref.salidas.mon };
  sumar("salidas", "🎡", "Paseos y salidas", pesos(p, fuera) * noches, `${noches} ${noches > 1 ? "días" : "día"} × ${plata(p.m, p.mon)}`);
  const sub = partes.reduce((x, y) => x + y.total, 0), imp = s.imprevistos ?? IMPREVISTOS;
  if (imp > 0) partes.push({ id: "imprevistos", icono: "🧯", nombre: "Imprevistos", total: Math.round((sub * imp) / 100), detalle: `${imp}% por las dudas` });
  if (!conReferencia(s.destino.cc) && !(o.aloj && o.comida && o.salidas)) avisos.push(`No tengo precios de ${nombrePais(s.destino.cc)}: usé un promedio. Conviene que cargues los tuyos.`);
  const total = partes.reduce((x, y) => x + y.total, 0), de = (...ids) => partes.filter((x) => ids.includes(x.id)).reduce((x, y) => x + y.total, 0);
  return { partes, total, dolares: total / cot.oficial, avisos, diasManejo: dias, nochesPaso: paso, kmVuelo: Math.round(kmVuelo), porPersona: total / n,
    viaje: de("nafta", "peajes", "balsas", "nochePaso", "pasaje"), aloj: de("aloj"), gastos: de("comida", "salidas"), valores: { aloj: a, comida: c, salidas: p } };
}
/** Cuánto juntar hasta la fecha. null = sin fecha, ya pasó o no falta nada. */
export function cuantoJuntar(fecha, falta, hoy = new Date()) {
  if (!/^\d{4}-\d\d-\d\d$/.test(fecha || "") || falta <= 0) return null;
  const [y, m, d] = fecha.split("-").map(Number), dias = Math.round((Date.UTC(y, m - 1, d) - Date.UTC(hoy.getFullYear(), hoy.getMonth(), hoy.getDate())) / 864e5);
  if (dias <= 0) return null;
  return dias >= 60 ? { cada: "por mes", veces: Math.floor(dias / 30), monto: Math.ceil(falta / Math.floor(dias / 30)) } : { cada: "por semana", veces: Math.ceil(dias / 7), monto: Math.ceil(falta / Math.ceil(dias / 7)) };
}
export function diasHasta(fecha, hoy = new Date()) {
  if (!/^\d{4}-\d\d-\d\d$/.test(fecha || "")) return null;
  const [y, m, d] = fecha.split("-").map(Number); return Math.round((Date.UTC(y, m - 1, d) - Date.UTC(hoy.getFullYear(), hoy.getMonth(), hoy.getDate())) / 864e5);
}
export const sumarDias = (f, n) => { const [y, m, d] = f.split("-").map(Number); return new Date(Date.UTC(y, m - 1, d + n)).toISOString().slice(0, 10); };
