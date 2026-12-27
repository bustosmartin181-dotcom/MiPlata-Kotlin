/* ⛽ ¿Dónde cargo? — la misma cuenta que la app (nucleo/DondeCargo.kt), para la página de Mariela.
   El mapa (estaciones con km, país y precio) y el tanque los manda la app de quien compartió:
   estado/mapa y estado/tanque. El 🚗 sale del GPS de ESTE teléfono (van en el mismo auto), así anda sin señal. */

export const RESERVA = 8, MINIMO = 4, CARGA_CHICA = 3, CORDILLERA = 1.15, KM_ULTIMA_AR = 95, KM_CORDILLERA_ALLA = 70, PASEO = 100;

export function km(la1, lo1, la2, lo2) {
  const r = 6371, dLa = ((la2 - la1) * Math.PI) / 180, dLo = ((lo2 - lo1) * Math.PI) / 180;
  const a = Math.sin(dLa / 2) ** 2 + Math.cos((la1 * Math.PI) / 180) * Math.cos((la2 * Math.PI) / 180) * Math.sin(dLo / 2) ** 2;
  return 2 * r * Math.asin(Math.min(1, Math.sqrt(a)));
}

/** Lee el JSON del mapa (Mapa.aJson de la app) y le agrega los km acumulados. */
export function leerMapa(o) {
  if (!o || !Array.isArray(o.p) || o.p.length < 2) return null;
  const p = o.p, acum = [0];
  for (let i = 1; i < p.length; i++) acum.push(acum[i - 1] + km(p[i - 1][0], p[i - 1][1], p[i][0], p[i][1]));
  const e = (o.e || []).map((x) => ({ nombre: x.n || "", lat: x.la, lon: x.lo, km: x.k, pais: x.pa, precio: x.$ || 0, fecha: x.fe || "", lugar: x.l || "" }));
  return { p, acum, total: acum[acum.length - 1], kf: o.kf || 0, e, desde: o.d || "", hasta: o.h || "", fecha: o.f || "", precios: o.pr || [] };
}

export const titulo = (e) => [...new Set([e.lugar, e.nombre].filter((x) => x))].join(" · ") || `Estación del km ${Math.round(e.km)}`;

export function ubicar(m, la, lo) {
  let mejor = 0, dist = Infinity;
  m.p.forEach(([a, b], i) => { const d = km(la, lo, a, b); if (d < dist) { dist = d; mejor = i; } });
  return [m.acum[mejor], dist];
}

/* ⛰️ El relieve del Cristo Redentor: igual que nucleo/Relieve.kt (ahí están las fuentes). [km desde la frontera, altura en m] */
const PASO = [-32.8226, -70.0717], SUBIDA = 0.2, BAJADA = 0.07, MINIMO_BAJANDO = 0.7;
const ALTURAS = [[-200, 900], [-138, 1380], [-95, 1930], [-33, 2374], [-17, 2720], [0, 3190], [5, 2955], [9, 2880], [18, 2250], [36, 1420], [70, 820], [105, 386], [190, 10]];
function altura(x) {
  if (x <= ALTURAS[0][0]) return ALTURAS[0][1];
  if (x >= ALTURAS[ALTURAS.length - 1][0]) return ALTURAS[ALTURAS.length - 1][1];
  const i = ALTURAS.findIndex((h) => h[0] >= x), [x0, h0] = ALTURAS[i - 1], [x1, h1] = ALTURAS[i];
  return h0 + ((h1 - h0) * (x - x0)) / (x1 - x0);
}
export function conRelieve(m) {
  if (m.relieve === undefined) { const i = m.kf > 0 ? m.acum.findIndex((a) => a >= m.kf) : -1; m.relieve = i >= 0 && km(m.p[i][0], m.p[i][1], PASO[0], PASO[1]) < 20; }
  return m.relieve;
}
/** Los km de llano que gastarían lo mismo que ir del km a al km b. El orden importa: subir gasta más y bajar menos. */
export function planos(m, a, b) {
  const lo = Math.min(a, b), hi = Math.max(a, b);
  if (conRelieve(m)) {
    const x0 = lo - m.kf, x1 = hi - m.kf, cortes = [x0, ...ALTURAS.map((h) => h[0]).filter((x) => x > x0 && x < x1), x1];
    let t = 0;
    for (let i = 1; i < cortes.length; i++) {
      const d = cortes[i] - cortes[i - 1]; if (d <= 0) continue;
      const p = ((altura(cortes[i]) - altura(cortes[i - 1])) * (b >= a ? 1 : -1)) / (d * 10);
      t += d * (p >= 0 ? 1 + SUBIDA * p : Math.max(MINIMO_BAJANDO, 1 + BAJADA * p));
    }
    return t;
  }
  let enCord = 0;
  if (m.kf > 0) enCord = Math.max(0, Math.min(hi, m.kf + KM_CORDILLERA_ALLA) - Math.max(lo, m.kf - KM_ULTIMA_AR));
  return hi - lo - enCord + enCord * CORDILLERA;
}
export const litros = (m, a, b, kml) => (kml <= 0 ? 0 : planos(m, a, b) / kml);

/** El viaje como una línea: ida (0 → total), paseo y vuelta (total → 0). */
function linea(m, idaYVuelta, paseo) {
  const t = m.total, p = idaYVuelta ? paseo : 0, largo = idaYVuelta ? 2 * t + p : t;
  const virt = (k, vuelta) => (vuelta ? 2 * t + p - k : k);
  const c = (kml) => (a, b) => {
    const lo = Math.min(a, b), hi = Math.max(a, b);
    let l = 0;
    if (lo < t) l += litros(m, lo, Math.min(hi, t), kml);
    const pl = Math.max(0, Math.min(hi, t + p) - Math.max(lo, t)); if (pl > 0 && kml > 0) l += pl / kml;
    if (hi > t + p) { const a2 = Math.max(lo, t + p); l += litros(m, 2 * t + p - a2, 2 * t + p - hi, kml); }
    return l;
  };
  return { t, p, largo, virt, c };
}

/** Cuánto le queda al tanque a este teléfono: lo que dijo la app en su km, menos lo gastado hasta acá. */
export function litrosAca(m, tq, kmAca, idaYVuelta = true, paseo = PASEO) {
  if (!tq || !(tq.l >= 0)) return null;
  if (!(tq.km >= 0) || kmAca == null) return tq.l;
  const L = linea(m, idaYVuelta, paseo), vuelta = !tq.ida && idaYVuelta;
  const a = L.virt(tq.km, vuelta), b = L.virt(kmAca, vuelta);
  return b > a ? Math.max(0, tq.l - L.c(tq.kml)(a, b)) : tq.l;
}

/** El consejo: igual que DondeCargo.aconsejar. enPesos(e) = el litro de esa estación en pesos argentinos. */
export function aconsejar(m, kmAhora, ida, lt, kml, tanque, enPesos, idaYVuelta = true, paseo = PASEO) {
  const L = linea(m, idaYVuelta, paseo), c = L.c(kml);
  const pos = L.virt(Math.min(Math.max(kmAhora, 0), L.t), !ida && idaYVuelta);
  const finTramo = ida || !idaYVuelta ? L.t : L.largo;
  const finNombre = (ida || !idaYVuelta ? m.hasta : m.desde) || (ida ? "destino" : "casa");
  const todas = m.e.map((e) => ({ e, v: L.virt(e.km, false), vuelta: false }))
    .concat(idaYVuelta ? m.e.map((e) => ({ e, v: L.virt(e.km, true), vuelta: true })) : []);
  const adelante = todas.filter((x) => x.v > pos + 0.3 && x.v <= L.largo).sort((a, b) => a.v - b.v);
  const otras = adelante.filter((x) => x.v <= finTramo).slice(0, 8).map((x) => ({ e: x.e, kmHasta: x.v - pos, llegasCon: lt - c(pos, x.v) }));
  const alFin = lt - c(pos, finTramo);
  const r = (x, l, lleno, porque, apurado = false) => ({ estacion: x ? x.e : null, litros: l, lleno, kmHasta: x ? x.v - pos : finTramo - pos,
    deVuelta: !!(x && x.vuelta && ida), porque, apurado, otras, alFin, fin: finNombre });
  const l1 = (x) => String(Math.round(Math.max(0, x)));
  if (!adelante.length) return r(null, 0, false, alFin >= MINIMO ? `No hay más estaciones guardadas en el camino, pero llegás a ${finNombre} con unos ${l1(alFin)} L.` : "No hay más estaciones guardadas en el camino. Cargá en la primera que veas.", alFin < MINIMO);
  let nafta = lt, antes = pos;
  for (let i = 0; i < adelante.length; i++) {
    const s = adelante[i];
    nafta -= c(antes, s.v); antes = s.v;
    const resto = adelante.slice(i + 1), ps = enPesos(s.e), prox = resto[0];
    const hastaProx = c(s.v, prox ? prox.v : L.largo);
    const igual = resto.find((x) => enPesos(x.e) <= ps * 1.01 && nafta - c(s.v, x.v) >= RESERVA);
    const alcanza = nafta - c(s.v, L.largo) >= RESERVA;
    if ((igual && nafta - hastaProx >= MINIMO) || alcanza) continue;
    const barata = resto.find((x) => enPesos(x.e) < ps * 0.98 && c(s.v, x.v) + RESERVA <= tanque);
    let meta = barata ? c(s.v, barata.v) + RESERVA : Math.min(tanque, c(s.v, L.largo) + RESERVA);
    meta = Math.min(tanque, Math.max(meta, hastaProx + MINIMO));
    const cargar = meta - nafta, hace = nafta - hastaProx < MINIMO;
    if (cargar < CARGA_CHICA && !hace) continue;
    const apurado = i === 0 && nafta < MINIMO, lleno = meta >= tanque - 0.5;
    const l = lleno ? Math.ceil(tanque - Math.max(0, nafta)) : Math.ceil(cargar);
    const gap = (prox ? prox.v : L.largo) - s.v;
    let cord = false;
    if (m.kf > 0) {
      const k2 = prox ? prox.e.km : s.vuelta || !idaYVuelta ? 0 : L.t;
      cord = Math.max(s.e.km, k2) > m.kf - KM_ULTIMA_AR && Math.min(s.e.km, k2) < m.kf + KM_CORDILLERA_ALLA && (!prox || prox.vuelta === s.vuelta);
    }
    const porque = apurado ? `Con lo que te queda llegás muy justo (unos ${l1(nafta)} L). Cargá ahí sin falta.`
      : barata && !lleno ? `Con ${l} L llegás a ${titulo(barata.e)} con ${RESERVA} L de reserva, y allá el litro sale más barato${barata.e.pais !== s.e.pais && barata.e.pais === "AR" ? " (en Argentina)." : "."}`
      : !prox ? `Es la última estación antes de llegar a ${m.desde || "casa"}.${lleno ? "" : ` Con ${l} L llegás con ${RESERVA} L de reserva.`}`
      : cord && gap >= 60 ? `Es la última estación antes de la cordillera: ${Math.round(gap)} km sin estaciones y con la subida, que gasta más (ya está contada).${lleno ? " Además allá la bencina sale más cara: mejor salir lleno." : ""}`
      : gap >= 80 ? `Es la última estación en ${Math.round(gap)} km.${lleno ? " Mejor salir lleno." : ` Con ${l} L llegás bien.`}`
      : lleno ? "Más adelante la bencina sale más cara: conviene llenar acá."
      : `Con lo que tenés no llegás con reserva a una estación más barata. Con ${l} L seguís tranquilo.`;
    return r(s, l, lleno, porque, apurado);
  }
  return r(null, 0, false, `No hace falta cargar por ahora: llegás a ${finNombre} con unos ${l1(alFin)} L.`);
}

/** Dibuja la ruta en un <canvas>: gris lo que falta, rosa lo hecho, puntitos las estaciones, verde la elegida, 🚗 este teléfono. */
export function dibujar(cv, m, kmAhora, pos, ida, elegida) {
  const dpr = window.devicePixelRatio || 1, w = cv.clientWidth, h = cv.clientHeight;
  cv.width = w * dpr; cv.height = h * dpr;
  const x = cv.getContext("2d"); x.scale(dpr, dpr); x.clearRect(0, 0, w, h);
  const oscuro = matchMedia("(prefers-color-scheme: dark)").matches;
  const texto = oscuro ? "#eef1f6" : "#1b2230", tarjeta = oscuro ? "#1c212b" : "#fff", verde = "#12a366", rosa = "#e8487e", violeta = "#8a4be0";
  const latMed = m.p.reduce((a, q) => a + q[0], 0) / m.p.length, c = Math.cos((latMed * Math.PI) / 180);
  const extra = pos && ubicar(m, pos[0], pos[1])[1] < 60 ? [pos] : [];
  const todos = m.p.concat(extra);
  const xs = todos.map((q) => q[1] * c), ys = todos.map((q) => -q[0]);
  const minX = Math.min(...xs), maxX = Math.max(...xs), minY = Math.min(...ys), maxY = Math.max(...ys), borde = 26;
  const esc = Math.min((w - 2 * borde) / Math.max(maxX - minX, 1e-6), (h - 2 * borde) / Math.max(maxY - minY, 1e-6));
  const ox = (w - (maxX - minX) * esc) / 2, oy = (h - (maxY - minY) * esc) / 2;
  const P = (la, lo) => [ox + (lo * c - minX) * esc, oy + (-la - minY) * esc];
  const trazo = (d, a, col, ancho) => { x.beginPath(); for (let i = d; i <= a; i++) { const [px, py] = P(m.p[i][0], m.p[i][1]); i === d ? x.moveTo(px, py) : x.lineTo(px, py); } x.strokeStyle = col; x.lineWidth = ancho; x.lineCap = x.lineJoin = "round"; x.stroke(); };
  trazo(0, m.p.length - 1, oscuro ? "#3a4256" : "#cfd5df", 9);
  if (kmAhora != null) {
    let i = m.acum.findIndex((a) => a >= kmAhora); if (i < 0) i = m.p.length - 1;
    if (ida && i > 0) trazo(0, i, rosa, 6);
    if (!ida && i < m.p.length - 1) trazo(i, m.p.length - 1, rosa, 6);
  }
  m.e.forEach((e) => { const [px, py] = P(e.lat, e.lon); x.beginPath(); x.arc(px, py, 3.6, 0, 7); x.fillStyle = tarjeta; x.fill(); x.lineWidth = 1.6; x.strokeStyle = texto; x.stroke(); });
  x.font = "bold 11px system-ui,sans-serif";
  const cartel = (t, [px, py], fondo = tarjeta, col = texto, arriba = true) => {
    const tw = x.measureText(t).width + 10, th = 17;
    const cx = Math.min(Math.max(px - tw / 2, 2), w - tw - 2), cy = Math.min(Math.max(arriba ? py - th - 8 : py + 8, 2), h - th - 2);
    x.fillStyle = fondo; x.beginPath(); x.roundRect ? x.roundRect(cx, cy, tw, th, 7) : x.rect(cx, cy, tw, th); x.fill();
    x.fillStyle = col; x.fillText(t, cx + 5, cy + 12.5);
  };
  if (m.kf > 0) { const i = m.acum.findIndex((a) => a >= m.kf); if (i >= 0) { const q = P(m.p[i][0], m.p[i][1]); x.setLineDash([5, 5]); x.strokeStyle = violeta; x.lineWidth = 3; x.beginPath(); x.moveTo(q[0], q[1] - 14); x.lineTo(q[0], q[1] + 14); x.stroke(); x.setLineDash([]); cartel("🇦🇷|🇨🇱", q, violeta, "#fff"); } }
  const ini = P(m.p[0][0], m.p[0][1]), fin = P(m.p[m.p.length - 1][0], m.p[m.p.length - 1][1]);
  x.fillStyle = texto; x.beginPath(); x.arc(ini[0], ini[1], 6, 0, 7); x.fill(); x.fillStyle = rosa; x.beginPath(); x.arc(fin[0], fin[1], 6, 0, 7); x.fill();
  cartel("🏠 " + (m.desde.split(",")[0] || "").slice(0, 18), ini, tarjeta, texto, false);
  cartel("🏖️ " + (m.hasta.split(",")[0] || "").slice(0, 18), fin);
  if (elegida) { const q = P(elegida.lat, elegida.lon); x.beginPath(); x.arc(q[0], q[1], 7, 0, 7); x.fillStyle = tarjeta; x.fill(); x.lineWidth = 3; x.strokeStyle = verde; x.stroke(); cartel("⛽ " + (elegida.lugar || elegida.nombre).slice(0, 18), q, verde, "#fff"); }
  if (pos) { const q = P(pos[0], pos[1]); if (q[0] >= 0 && q[0] <= w && q[1] >= 0 && q[1] <= h) {
    x.beginPath(); x.arc(q[0], q[1], 22, 0, 7); x.fillStyle = "rgba(232,72,126,.18)"; x.fill(); x.lineWidth = 1.5; x.strokeStyle = "rgba(232,72,126,.45)"; x.stroke();
    x.font = "22px system-ui,sans-serif"; x.fillStyle = "#000"; x.globalAlpha = 1; x.textAlign = "center"; x.textBaseline = "middle"; x.fillText("🚗", q[0], q[1]); x.textAlign = "start"; x.textBaseline = "alphabetic"; } }
}
