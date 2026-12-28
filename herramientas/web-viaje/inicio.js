/* 🏔️ El inicio de la página: dibuja lo mismo que PantallaInicio.kt de la app. Solo arma el HTML; los toques los maneja app.js. */
const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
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

/** @param x { p: la cuenta, sel: día elegido, sellos, hoy, plata, yo, arriba, volver, abajo, alojamiento: link, nafta } */
export function inicio(x) {
  const { p, sel, plata } = x, d = p.dias[sel], S = [p.arranca, ...p.dias.map((y) => y.queda)].map(p.enDolares);
  const enViaje = p.dias.some((y) => y.cuando === "hoy"), termino = p.dias.every((y) => y.cuando === "paso");
  const faltan = Math.round((dia(p.dias[0].f) - dia(x.hoy)) / 864e5);
  const tit = !p.alcanza ? `Faltan ${usd(-p.enDolares(p.sobra))}` : termino ? "La plata alcanzó para todo" : enViaje ? "Van bien, la plata alcanza" : `Con ${usd(p.enDolares(p.arranca))} alcanza para todo`;
  const ren = (que, i, n, m) => `<button class="g" data-v="${que}"><i>${esc(i)}</i><span>${esc(n)}</span><b${m === "Gratis" ? ` class="lib"` : ""}>${m}</b></button>`;
  return `<div class="ini"><div class="cielo">${x.arriba}<div class="top"><span>Hola, ${esc(x.yo)}</span><span>${enViaje ? "Hoy, " + SEMANA[dia(x.hoy).getDay()] : termino ? "Ya volvieron" : faltan === 1 ? "¡Mañana salen!" : `Faltan ${faltan} días`}</span></div>
    <h1>${tit}</h1>${p.alcanza ? `<button class="vuelve" data-v="sobra"><span>${termino ? "Volvieron con" : "Vuelven con"}</span><b>${usd(p.enDolares(p.sobra))}</b>${termino ? "" : "<u>¿y si baja?</u>"}</button>` : ""}${cordillera(S, sel)}</div>
    <div class="dias">${p.dias.map((y, i) => `<button data-dia="${i}" aria-pressed="${i === sel}">${SEM[dia(y.f).getDay()]}<b>${dia(y.f).getDate()}</b></button>`).join("")}</div>
    <section class="dia"><h2>${esc(d.t)}</h2>${d.cuando !== "falta" && (d.real > 0 || d.cuando === "paso") ? ren("real", "🧾", d.cuando === "hoy" ? "Ya anotaron hoy" : "Lo que anotaron ese día", d.real > 0 ? plata(d.real) : "Nada") : ""}
      ${d.cuando === "paso" ? "" : d.cosas.map((c, i) => ren("cosa" + i, c.i, c.n, c.m > 0 ? plata(c.m) : "Gratis")).join("")}
      <div class="noche"><span>${sel === p.dias.length - 1 ? (d.queda >= 0 ? "Llegan a casa con" : "Les faltan") : d.queda >= 0 ? "Esa noche les quedan" : "Ese día ya les faltan"}</span><b>${usd(Math.abs(S[sel + 1]))}</b></div></section>
    ${x.volver ? `<div class="hueco">${x.volver}</div>` : ""}
    <section class="sec"><h2>Esto no sale de los dólares</h2><p>Tocá un sello para ver el detalle.</p><div class="sellos">${x.sellos.map((s) => `<button class="sello${s.falta ? " c" : ""}" data-v="sello-${s.clave}"><i>${s.i}</i>${esc(s.n)}<small>${esc(s.e)}</small></button>`).join("")}</div></section>
    <div class="hueco">${x.abajo}</div>
    <nav class="dock"><button data-ir="cambio"><i>💱</i>Cambio</button>${x.alojamiento ? `<a target="_blank" rel="noopener" href="${esc(x.alojamiento)}"><i>🏠</i>Volver</a>` : `<button data-sec="aloj"><i>🏠</i>Volver</button>`}<button class="mas2" data-v="gasto">＋ Gasto</button><button data-ir="lista"><i>🧳</i>Lista</button><button data-v="mas"><i>☰</i>Más</button></nav></div>`;
}

export const linea = (n, m, sub, cls) => `<div class="f${cls ? " t " + cls : ""}"><span>${n}${sub ? `<small>${sub}</small>` : ""}</span><b>${m}</b></div>`;
export function ventanaCosa(c, plata) {
  const suma = c.l.reduce((a, l) => a + Math.max(0, l.m), 0), justo = Math.abs(suma - c.m) < 1;
  const sub = { com: "Un día, para los dos.", ida: "En efectivo. Van con margen, por si toca el horario más caro.", vue: "No se toca hasta ese día.", pas: "Para los dos." }[c.tipo];
  return [c.n, sub, c.l.map((l) => linea(`${esc(l.i)} ${esc(l.n)}`, l.m > 0 ? plata(l.m) : l.m < 0 ? "Comida" : "Gratis", esc(l.s))).join("") +
    (c.m > 0 ? linea(c.tipo === "pas" || justo ? "Total" : "Separamos", plata(c.m), justo ? "" : "redondeado para arriba", "ok") : "")];
}
