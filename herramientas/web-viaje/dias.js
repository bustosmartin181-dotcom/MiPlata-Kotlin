/* 🏔️ La plata del viaje día por día: la misma cuenta que la app (nucleo/DiaPorDia.kt), con lo que manda en resumen.dpd.
   Sin nada de pantalla, para poder probarla sola (node --test prueba-dias.mjs). */
const mil = (n) => Math.ceil(n / 1000 - 1e-9) * 1000;
const redondear = (n) => { const p = n >= 5000 ? 5000 : n >= 500 ? 500 : 10; return Math.ceil(n / p - 1e-9) * p; };
const suma = (l, f) => l.reduce((a, x) => a + f(x), 0);

/** Lo anotado, para la cuenta. Lo que pagó Mariela con su tarjeta (o "no hizo falta") cumple la parada sin sacar plata. */
export const paraElPlan = (gastos) => gastos.map((g) => (g.tm || !(g.m > 0) ? { m: 0, mo: g.mo || "ARS", f: "", pa: g.pa || "" } : { m: g.m, mo: g.mo || "ARS", f: g.f, pa: g.pa || "" }));

/** @param pg { mon, usd, loc, r, aloj } @param paradas las del resumen { id, t, ti, m, mo, v }. null = no se puede calcular. */
export function calcular(dpd, pg, paradas, gastos, hoy) {
  if (!dpd || !(dpd.dias || []).length || !pg || !(pg.r > 0)) return null;
  const sale = dpd.dias[0].f, ultimo = dpd.dias[dpd.dias.length - 1].f;
  const enLocal = (g) => (g.mo === pg.mon ? g.m : g.mo === "USD" ? g.m * pg.r : 0);
  const alla = gastos.filter((g) => g.m > 0 && g.pa !== "aloj" && g.f >= sale && g.f <= hoy);
  const arranca = pg.usd * pg.r + pg.loc + suma(alla, enLocal);
  let queda = arranca;
  const dias = dpd.dias.map((d) => {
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
    const real = suma(alla.filter((g) => g.f === d.f), enLocal), plan = suma(cosas, (c) => c.m);
    const cuesta = cuando === "paso" ? real : cuando === "hoy" ? Math.max(plan, real) : plan;
    queda -= cuesta;
    return { f: d.f, t: d.t, cuando, cosas, real, plan, cuesta, queda };
  });
  const sobra = queda, usd = pg.usd, r = pg.r;
  return { arranca, r, mon: pg.mon, usd, dias, sobra, alcanza: sobra >= 0, gastan: arranca - sobra,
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
