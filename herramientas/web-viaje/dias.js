/* 🏔️ La plata del viaje día por día: la misma cuenta que la app (nucleo/DiaPorDia.kt), con lo que manda en resumen.dpd.
   Sin nada de pantalla, para poder probarla sola (node --test prueba-dias.mjs). */
const mil = (n) => Math.ceil(n / 1000 - 1e-9) * 1000;
const redondear = (n) => { const p = n >= 5000 ? 5000 : n >= 500 ? 500 : 10; return Math.ceil(n / p - 1e-9) * p; };
const suma = (l, f) => l.reduce((a, x) => a + f(x), 0);

/** Lo anotado, para la cuenta. Lo que pagó Mariela con su tarjeta (o "no hizo falta") cumple la parada sin sacar plata. */
export const paraElPlan = (gastos) => gastos.map((g) => (g.tm || !(g.m > 0) ? { m: 0, mo: g.mo || "ARS", f: "", pa: g.pa || "" } : { m: g.m, mo: g.mo || "ARS", f: g.f, pa: g.pa || "" }));

/** ✕ Lo que se puede sacar si no lo gastan, de a uno: cada producto de la comida y cada paseo. Se guarda "2027-01-05|com|Fideos" o "todos|com|Café". */
export const TODOS = "todos", REPARTIR = "repartir"; // 🛟 lo que sacan queda para imprevistos (lo que sobra); con la marca "repartir" se reparte en los días
export const sePuedeSacar = (c, l) => l.m > 0 && (c.tipo === "com" || c.tipo === "pas");
export const enAuto = (f) => "auto|" + f; // 🚗 la marca de "ese día vamos en auto", va junto con lo que sacaron
export const hayAlgoSacado = (s) => [...s].some((k) => k !== REPARTIR && !k.startsWith("auto|"));
export const playas = (d) => d.cosas.flatMap((c) => c.l).filter((l) => l.h && l.n.startsWith("Playa"));
export const clave = (f, c, l) => f + "|" + c.tipo + "|" + l.n;
const SEMANA = ["domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado"];

/** @param pg { mon, usd, loc, r, aloj } @param paradas las del resumen { id, t, ti, m, mo, v }. null = no se puede calcular. */
export function calcular(dpd, pg, paradas, gastos, hoy, sacados = new Set()) {
  if (!dpd || !(dpd.dias || []).length || !pg || !(pg.r > 0)) return null;
  const sale = dpd.dias[0].f, ultimo = dpd.dias[dpd.dias.length - 1].f;
  const enLocal = (g) => (g.mo === pg.mon ? g.m : g.mo === "USD" ? g.m * pg.r : 0);
  const alla = gastos.filter((g) => g.m > 0 && g.pa !== "aloj" && g.f >= sale && g.f <= hoy);
  const arranca = pg.usd * pg.r + pg.loc + suma(alla, enLocal);
  const armados = dpd.dias.map((g) => {
    /* 🚗 si ese día van en auto, la bencina y el estacionamiento van en lugar de la micro */
    const esMicro = (l) => l.n === "Para moverse", a = g.a || [], micro = suma((g.l || []).filter(esMicro), (l) => l.m), auto = suma(a, (l) => l.m);
    const conAuto = a.length > 0 && sacados.has(enAuto(g.f));
    const d = conAuto ? { ...g, l: g.l.filter((l) => !esMicro(l)).concat(a), p: g.p - micro + auto } : g;
    const cuando = d.f < hoy ? "paso" : d.f === hoy ? "hoy" : "falta";
    const faltan = (vuelta) => paradas.filter((p) => p.mo === pg.mon && !!p.v === vuelta && p.m > 0 && !gastos.some((g) => g.pa === p.id && g.f !== d.f));
    const lineas = (l) => l.map((p) => ({ i: p.t === "nafta" ? "⛽" : "🛣️", n: p.ti, m: p.m, s: "" }));
    const cosas = [];
    if (d.f === sale) {
      const l = faltan(false); if (l.length) cosas.push({ tipo: "ida", i: "🛣️", n: "Peajes hasta allá", m: mil(suma(l, (p) => p.m) * dpd.margen), l: lineas(l) });
      if (pg.aloj > 0) cosas.push({ tipo: "aloj", i: "🏠", n: "Alojamiento sin pagar", m: pg.aloj, l: [] });
    }
    if (d.come) cosas.push({ tipo: "com", i: "🍽️", n: "Comida y micro", m: dpd.com, l: dpd.comL || [] });
    if (d.f === ultimo) { const l = faltan(true); if (l.length) cosas.push({ tipo: "vue", i: "🛣️", n: l.some((p) => p.t === "nafta") ? "Peajes y bencina" : "Peajes", m: redondear(suma(l, (p) => p.m)), l: lineas(l) }); }
    if ((d.l || []).length) cosas.push({ tipo: "pas", i: d.l[0].i, n: d.f === ultimo ? d.l[0].n + ", si hay tiempo" : "Paseos del día", m: d.p, l: d.l });
    const real = suma(alla.filter((g) => g.f === d.f), enLocal);
    const van = cosas.map((c) => {
      const sale = (l) => sePuedeSacar(c, l) && (sacados.has(clave(TODOS, c, l)) || sacados.has(clave(d.f, c, l)));
      const fuera = c.l.filter(sale); if (!fuera.length) return { ...c, sacadas: [] };
      const l = c.l.filter((x) => !sale(x));
      return { ...c, l, sacadas: fuera, m: l.some((x) => x.m > 0) ? Math.max(0, c.m - suma(fuera, (x) => x.m)) : 0 };
    });
    return { f: d.f, t: d.t, cuando, cosas: van, real, moverse: a.length ? { enAuto: conAuto, micro, auto } : null };
  });
  /* si eligen repartirlo: lo de todos los días queda para un gusto cada día; lo de un solo día se reparte entre los días de comida que siguen (igual que la app) */
  const deTodos = (c, l) => sacados.has(clave(TODOS, c, l));
  const extra = armados.map((d) => d.cosas.flatMap((c) => c.sacadas.filter((l) => deTodos(c, l)).map((l) => ({ i: "✨", n: l.n, m: l.m, s: "no lo gastan ningún día" }))));
  const fijo = extra.map((x) => suma(x, (l) => l.m));
  armados.forEach((d, i) => {
    const deHoy = suma(d.cosas, (c) => suma(c.sacadas.filter((l) => !deTodos(c, l)), (l) => l.m));
    const ahorro = deHoy - Math.max(0, d.real - suma(d.cosas, (c) => c.m) - fijo[i]);
    const siguen = armados.map((_, j) => j).filter((j) => j > i && armados[j].cosas.some((c) => c.tipo === "com" && c.m > 0));
    const parte = ahorro <= 0 || !siguen.length ? 0 : Math.floor(ahorro / siguen.length / 100 + 1e-9) * 100;
    if (parte > 0) siguen.forEach((j) => extra[j].push({ i: "✨", n: "Lo que no gastaron", m: parte, s: "el " + SEMANA[new Date(d.f + "T12:00:00").getDay()] }));
  });
  let queda;
  const cerrar = (con) => { queda = arranca; return armados.map((d, i) => {
    const cosas = con && extra[i].length ? [...d.cosas, { tipo: "ext", i: "✨", n: "Extra para un gusto", m: suma(extra[i], (l) => l.m), l: extra[i], sacadas: [] }] : d.cosas;
    const plan = suma(cosas, (c) => c.m), cuesta = d.cuando === "paso" ? d.real : d.cuando === "hoy" ? Math.max(plan, d.real) : plan;
    queda -= cuesta;
    return { ...d, cosas, plan, cuesta, queda };
  }); };
  /* 🛟 si no lo reparten, queda en lo que sobra. Y si no alcanza, primero tapa lo que falta */
  let reparte = sacados.has(REPARTIR), dias = cerrar(reparte); if (reparte && queda < 0) { reparte = false; dias = cerrar(false); }
  const ahorro = reparte ? 0 : suma(dias.filter((d) => d.cuando !== "paso"), (d) => suma(d.cosas, (c) => suma(c.sacadas, (l) => l.m)));
  const sobra = queda, usd = pg.usd, r = pg.r;
  return { arranca, r, mon: pg.mon, usd, dias, sobra, ahorro, alcanza: sobra >= 0, gastan: arranca - sobra,
    enDolares: (n) => Math.floor(n / r + 1e-6), sobraA: (otro) => sobra + usd * (otro - r),
    cambioMinimo: usd <= 0 ? 0 : Math.max(0, Math.ceil((r - sobra / usd) / 10 - 1e-9)) * 10 };
}

/** Los precios del dólar para jugar en "¿y si baja?". */
export const cambiosParaProbar = (r) => [r, Math.round(r * 0.095) * 10, Math.round(r * 0.09) * 10];

const DE_LA_LISTA = [["soapex", "📄", "SOAPEX", "pagado"], ["matafuego", "🧯", "Matafuegos", "listo"], ["balanceo", "🛞", "Balanceo", "listo"]];
/** 🏷️ Lo que no sale de los dólares. @param items los de la Lista para salir { t, h }. */
export function sellos(r, items, hechas) {
  const ps = r.paradas || [], l = [], sello = (clave, i, n, e, falta) => l.push({ clave, i, n, e, falta });
  if (r.aloj > 0) sello("aloj", "🏠", "Alojamiento", r.alojPag ? "pagado" : "falta pagar", !r.alojPag);
  DE_LA_LISTA.forEach(([busca, i, n, e]) => { const x = items.filter((o) => (o.t || "").toLowerCase().includes(busca)); if (x.length) { const ok = x.some((o) => o.h); sello(busca, i, n, ok ? e : "falta", !ok); } });
  const t = ps.find((p) => p.id === "salida" && p.m > 0);
  if (t) sello("tanque", t.tm ? "💳" : "⛽", "Primer tanque", hechas.has("salida") ? "cargado" : t.tm ? "con tarjeta" : "de los pesos", !hechas.has("salida"));
  const ars = ps.filter((p) => p.mo === "ARS" && p.id !== "salida" && p.m > 0);
  if (ars.length) { const falta = ars.some((p) => !hechas.has(p.id)); sello("pesos", "🇦🇷", ((r.plan || {}).ultima || "").includes("Uspallata") ? "Uspallata" : "Ruta de acá", falta ? "de los pesos" : "pagado", falta); }
  return l;
}
