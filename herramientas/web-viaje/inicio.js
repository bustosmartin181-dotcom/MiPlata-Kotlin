/* 🏔️ El inicio de la página: dibuja lo mismo que PantallaInicio.kt de la app. Solo arma el HTML; los toques los maneja app.js. */
const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
import { sePuedeSacar, clave, TODOS, REPARTIR, hayAlgoSacado, playas } from "./dias.js";
export const usd = (n) => "US$\u00A0" + n;
const SEM = ["Dom", "Lun", "Mar", "Mié", "Jue", "Vie", "Sáb"], SEMANA = ["domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado"];
const dia = (f) => new Date(f + "T12:00:00");

export const elegidoAlAbrir = (p) => { const h = p.dias.findIndex((d) => d.cuando === "hoy"); return h >= 0 ? h : p.dias.every((d) => d.cuando === "paso") ? p.dias.length - 1 : 0; };

/** La cordillera: una cumbre por noche (la primera, con lo que salen), que baja hasta el mar. */
function cordillera(S, sel) {
  const n = S.length, paso = 352 / (n - 1), base = 244, alto = 170, techo = Math.max(1, ...S);
  const X = (i) => 24 + i * paso, Y = (i) => base - alto * (Math.max(0, S[i]) / techo), f = (x) => x.toFixed(1);
  let p = `M-20 ${f(Y(0) + 8)}`;
  S.forEach((_, i) => { p += ` L${f(X(i))} ${f(Y(i))}`; if (i < n - 1) { const y = Math.max(Y(i), Y(i + 1)); p += ` L${f(X(i) + paso * 0.38)} ${f(y + 9)} L${f(X(i) + paso * 0.58)} ${f(y + 3)} L${f(X(i) + paso * 0.72)} ${f(y + 10)}`; } });
  const nieve = [0, 1, 2].filter((i) => i < n && S[i] > techo / 2).map((i) => `<path fill="#fff" d="M${f(X(i))} ${f(Y(i))}l${i ? -7 : -20} 9 6 -1 4 7 5 -6 5 8 3 -7 6 3z"/>`).join("");
  const cumbre = (v, i) => { const on = i === sel + 1;
    return `<g data-dia="${Math.max(0, i - 1)}"><rect x="${f(X(i) - paso / 2)}" y="${f(Y(i) - 36)}" width="${f(paso)}" height="${f(298 - Y(i))}" fill="transparent"/>${on ? `<path d="M${f(X(i))} ${f(Y(i))}V250" stroke="#ffcf5c" stroke-width="2" stroke-dasharray="3 4"/>` : ""}<circle cx="${f(X(i))}" cy="${f(Y(i))}" r="${on ? 7 : 4.5}" fill="${on ? "#ffcf5c" : "#fffaf0"}" stroke="#13283a" stroke-width="2"/><text${on ? ` class="on"` : ""} x="${f(X(i))}" y="${f(Y(i) - 12)}" text-anchor="middle">${i && !on ? v : "$" + v}</text></g>`; };
  return `<svg class="cord" viewBox="0 0 400 262" role="img" aria-label="Dólares que quedan cada noche: ${S.join(", ")}"><circle cx="322" cy="66" r="31" fill="#fff3c9"/><path fill="#e9a878" d="M-20 140L40 84 78 118 120 74 170 132 214 108 262 158 316 146 372 196 430 210V270H-20z"/>
    <path fill="#24566b" d="${p} L430 ${f(Math.min(base, Y(n - 1) + 14))} V270 H-20z"/>${nieve}<path fill="#0a4a5a" d="M-20 250q22 -9 44 0t44 0 44 0 44 0 44 0 44 0 44 0 44 0 44 0 44 0V272H-20z"/>${S.map(cumbre).join("")}</svg>`;
}

/** 🏖️ A qué hora y a qué playa van ese día, y si van en micro o en auto. */
function playa(d, saca) {
  const l = playas(d), v = d.cuando !== "paso" && saca && d.moverse, k = d.cosas.findIndex((c) => c.tipo === "pas");
  const op = (auto, t, m) => `<button data-auto="${auto ? 1 : 0}" data-f="${d.f}" aria-pressed="${v.enAuto === auto}">${t}<small>CLP ${m.toLocaleString("es-AR")}</small></button>`;
  return (l.length ? `<button class="playa" data-v="cosa${k}"><b>🏖️ Este día hay playa</b>${l.map((y) => `<span><b>${esc(y.h)}</b>${esc(y.n)}</span>`).join("")}</button>` : "") +
    (v ? `<p class="como">¿Cómo van?</p><div class="op">${op(false, "🚌 En micro", v.micro)}${op(true, "🚗 En auto", v.auto)}</div>` : "");
}
/** @param x { p: la cuenta, sel: día elegido, sellos, hoy, plata, yo, arriba, volver, abajo, alojamiento: link, nafta } */
export function inicio(x) {
  const { p, sel, plata } = x, d = p.dias[sel], S = [p.arranca, ...p.dias.map((y) => y.queda)].map(p.enDolares);
  const enViaje = p.dias.some((y) => y.cuando === "hoy"), termino = p.dias.every((y) => y.cuando === "paso");
  const faltan = Math.round((dia(p.dias[0].f) - dia(x.hoy)) / 864e5);
  const tit = !p.alcanza ? `Faltan ${usd(-p.enDolares(p.sobra))}` : termino ? "La plata alcanzó para todo" : enViaje ? "Van bien, la plata alcanza" : `Con ${usd(p.enDolares(p.arranca))} alcanza para todo`;
  const ren = (que, i, n, m, s) => `<button class="g" data-v="${que}"><i>${esc(i)}</i><span>${esc(n)}${s ? `<small>${esc(s)}</small>` : ""}</span><b${m === "Gratis" ? ` class="lib"` : ""}>${m}</b></button>`;
  return `<div class="ini"><div class="cielo">${x.arriba}<div class="top"><span>Hola, ${esc(x.yo)}</span><span>${enViaje ? "Hoy, " + SEMANA[dia(x.hoy).getDay()] : termino ? "Ya volvieron" : faltan === 1 ? "¡Mañana salen!" : `Faltan ${faltan} días`}</span></div>
    <h1>${tit}</h1>${p.alcanza ? `<button class="vuelve" data-v="sobra"><span>${termino ? "Volvieron con" : "🛟 Para imprevistos"}</span><b>${usd(p.enDolares(p.sobra))}</b>${termino ? "" : "<u>ver</u>"}</button>` : ""}${cordillera(S, sel)}</div>
    <div class="dias">${p.dias.map((y, i) => `<button data-dia="${i}" aria-pressed="${i === sel}">${SEM[dia(y.f).getDay()]}<b>${dia(y.f).getDate()}</b><i>${playas(y).length ? "🏖️" : ""}</i></button>`).join("")}</div>
    <section class="dia"><h2>${esc(d.t)}</h2>${playa(d, x.saca)}${d.cuando !== "falta" && (d.real > 0 || d.cuando === "paso") ? ren("real", "🧾", d.cuando === "hoy" ? "Ya anotaron hoy" : "Lo que anotaron ese día", d.real > 0 ? plata(d.real) : "Nada") : ""}
      ${d.cuando === "paso" ? "" : d.cosas.map((c, i) => ren("cosa" + i, c.i, c.n, c.m > 0 ? plata(c.m) : c.sacadas.length ? "Nada" : "Gratis", !x.saca ? "" : c.sacadas.length === 1 ? "sacaron: " + c.sacadas[0].n.toLowerCase() : c.sacadas.length ? `sacaron ${c.sacadas.length} cosas` : c.tipo === "com" ? "tocá para sacar algo" : "")).join("")}
      <div class="noche"><span>${sel === p.dias.length - 1 ? (d.queda >= 0 ? "Llegan a casa con" : "Les faltan") : d.queda >= 0 ? "Esa noche les quedan" : "Ese día ya les faltan"}</span><b>${usd(Math.abs(S[sel + 1]))}</b></div></section>
    ${termino ? "" : `<div class="hueco"><button class="comer" data-v="comer"><i>🍽️</i><span>Comer cerca<small>Mariscos, menú del día y más, en Google Maps</small></span><b>›</b></button></div>`}
    ${x.volver ? `<div class="hueco">${x.volver}</div>` : ""}
    <section class="sec"><h2>Esto no sale de los dólares</h2><p>Tocá un sello para ver el detalle.</p><div class="sellos">${x.sellos.map((s) => `<button class="sello${s.falta ? " c" : ""}" data-v="sello-${s.clave}"><i>${s.i}</i>${esc(s.n)}<small>${esc(s.e)}</small></button>`).join("")}</div></section>
    <div class="hueco">${x.abajo}</div>
    <nav class="dock"><button data-ir="cambio"><i>💱</i>Cambio</button>${x.alojamiento ? `<a target="_blank" rel="noopener" href="${esc(x.alojamiento)}"><i>🏠</i>Volver</a>` : `<button data-sec="aloj"><i>🏠</i>Volver</button>`}<button class="mas2" data-v="gasto">＋ Gasto</button><button data-ir="lista"><i>🧳</i>Lista</button><button data-v="mas"><i>☰</i>Más</button></nav></div>`;
}

/* 🍽️ Las mismas búsquedas que nucleo/ComerCerca.kt: de viaje, donde está el teléfono; antes de salir, en la ciudad a la que van. */
const COMER = [["🦐", "Mariscos y pescado", "restaurante de mariscos"], ["🍛", "Menú del día", "restaurante menú del día"], ["🥟", "Empanadas", "empanadas"], ["☕", "Café y algo dulce", "cafetería"]];
export function ventanaComer(destino, enViaje) {
  const ciudad = String(destino || "").split(",")[0].trim();
  const link = (q) => "https://www.google.com/maps/search/?api=1&query=" + encodeURIComponent(enViaje || !ciudad ? q : `${q} en ${ciudad}`);
  return ["¿Qué tienen ganas?", enViaje ? "Se abre Google Maps con lo que hay cerca de ustedes." : `Por ahora busca en ${ciudad || "Google Maps"}. Durante el viaje, cerca de donde estén.`,
    COMER.map(([i, n, q]) => `<a class="g" target="_blank" rel="noopener" href="${esc(link(q))}"><i>${i}</i><span>${n}</span><b>Ver ›</b></a>`).join("") + `<p class="va">Los precios de Maps son orientativos: miren la carta antes de sentarse.</p>`];
}
export const linea = (n, m, sub, cls) => `<div class="f${cls ? " t " + cls : ""}"><span>${n}${sub ? `<small>${sub}</small>` : ""}</span><b>${m}</b></div>`;
/** 🛟 A dónde va lo que sacan con la ✕: a imprevistos (de fábrica) o repartido en los días. */
export function adondeVa(sacados) {
  if (!hayAlgoSacado(sacados)) return "";
  const r = sacados.has(REPARTIR);
  return `<p class="va">Lo que sacan con la ✕ va:</p><div class="op"><button data-rep="0" aria-pressed="${!r}">🛟 A imprevistos</button><button data-rep="1" aria-pressed="${r}">✨ A cada día</button></div>`;
}
/** Lo de ese día, con una ✕ en cada producto o paseo. @param x { f: fecha, p: la cuenta, sacados, saca: ¿la app ya entiende la ✕?, abierta: el renglón que pregunta } */
export function ventanaCosa(c, plata, x) {
  const suma = c.l.reduce((a, l) => a + Math.max(0, l.m), 0), justo = Math.abs(suma - c.m) < 1, f = dia(x.f), hoy = SEMANA[f.getDay()] + " " + f.getDate();
  const puede = (l) => x.saca && sePuedeSacar(c, l);
  const sub = { com: x.saca ? `El ${hoy}, para los dos. Tocá la ✕ en lo que llevan de casa o no van a gastar.` : "Un día, para los dos.", ida: "En efectivo. Van con margen, por si toca el horario más caro.", vue: "No se toca hasta ese día.",
    pas: c.l.some(puede) ? "Para los dos. Tocá la ✕ en lo que no van a hacer." : "Para los dos.", ext: "De lo que sacaron con la ✕." }[c.tipo];
  let grupo = "";
  const h = c.l.map((l) => {
    let g = ""; if ((l.g || "") !== grupo) { grupo = l.g || ""; g = `<h4>${esc(grupo)}</h4>`; }
    if (!puede(l)) return g + linea(`${esc(l.i)} ${esc(l.n)}`, l.m > 0 ? plata(l.m) : l.m < 0 ? "Comida" : "Gratis", esc(l.s));
    const k = esc(clave(x.f, c, l));
    return g + `<div class="f sq"><span>${esc(l.i)} ${esc(l.n)}${l.s ? `<small>${esc(l.s)}</small>` : ""}</span><b>${plata(l.m)}</b><button class="equis" data-${c.tipo === "com" ? "abre" : "saca"}="${k}" aria-label="Sacar ${esc(l.n)}">✕</button></div>` +
      (x.abierta === clave(x.f, c, l) ? `<div class="op"><button data-saca="${k}">Solo el ${hoy}</button><button data-saca="${esc(clave(TODOS, c, l))}" aria-pressed="true">Todos los días</button></div>` : "");
  }).join("") + (c.m > 0 ? linea(c.tipo === "pas" || justo ? "Total" : "Separamos", plata(c.m), justo ? "" : "redondeado para arriba", "ok") : "");
  const fuera = x.saca && c.sacadas.length ? `<h4 class="ve">Lo que sacaron</h4>` + c.sacadas.map((l) => `<button class="f vuelta" data-pone="${esc(clave(x.f, c, l))}" data-pone2="${esc(clave(TODOS, c, l))}"><span><s>${esc(l.i)} ${esc(l.n)}</s><small>${plata(l.m)}, ${x.sacados.has(clave(TODOS, c, l)) ? "todos los días" : "solo este día"}</small></span><b>↩ Volver a poner</b></button>`).join("") +
    adondeVa(x.sacados) + (!x.sacados.has(REPARTIR) && x.p.alcanza ? linea("🛟 Para imprevistos", usd(x.p.enDolares(x.p.sobra)), "", "ok") : "") : "";
  return [c.n, sub, h + fuera];
}
