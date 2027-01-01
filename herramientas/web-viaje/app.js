/* 👫 Viajar de a dos — la página web (para quien no tiene la app Mis vacaciones).
   Se abre con el link que manda la app:  .../viaje/#CODIGO
   Lee y escribe lo mismo que la app (Sincro.kt): viajes/{código}/lista, /gastos, /estado/viaje y /gente.
   Cada registro va como texto JSON en "j", igual que en la app. Sin señal: Firebase lo guarda en el teléfono y lo manda después. */

import { initializeApp } from "firebase/app";
import { initializeAuth, indexedDBLocalPersistence, signInAnonymously, onAuthStateChanged } from "firebase/auth";
import {
  initializeFirestore, persistentLocalCache, persistentMultipleTabManager,
  collection, doc, onSnapshot, setDoc, deleteDoc, serverTimestamp,
} from "firebase/firestore";
import { leerMapa, aconsejar, ubicar, litrosAca, titulo, dibujar } from "./nafta.js";
import { REPARTIR, enAuto, calcular, paraElPlan, sellos, cambiosParaProbar } from "./dias.js";
import { adondeVa, inicio, elegidoAlAbrir, linea, ventanaComer, ventanaCosa, usd } from "./inicio.js";

const app = initializeApp({
  apiKey: "AIzaSyBoeZQ1niyZxlgQx3O4Kj_aNwQLEp_1QC8",
  authDomain: "mis-vacaciones-c570e.firebaseapp.com",
  projectId: "mis-vacaciones-c570e",
  appId: "1:363201645915:android:94447463f012fd2bf0de7e",
});
const db = initializeFirestore(app, { localCache: persistentLocalCache({ tabManager: persistentMultipleTabManager() }) });
const auth = initializeAuth(app, { persistence: indexedDBLocalPersistence }); // sin ventanas de Google: más liviano

/* ---------------- estado ---------------- */
const LETRAS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
const normalizar = (s) => { const c = (s || "").toUpperCase().replace(/0/g, "O").split("").filter((x) => LETRAS.includes(x)).join(""); return c.length === 6 ? c : ""; };
const mostrar = (c) => c.slice(0, 3) + "-" + c.slice(3);

let codigo = normalizar(decodeURIComponent(location.hash.slice(1))) || normalizar(localStorage.getItem("codigo"));
let yo = localStorage.getItem("yo") || "";
let pestana = localStorage.getItem("pestana2") || "gastos";
/** 🏔️ El inicio nuevo (la plata día por día) o una de las pantallas de adentro. El botón Atrás del teléfono vuelve al inicio. */
let enInicio = !history.state?.vista;
if (!enInicio) pestana = history.state.vista;
let diaElegido = null;
const E = { lista: new Map(), gastos: new Map(), viaje: null, cambio: null, volver: null, sacados: null, resumen: null, mapa: null, tanque: null, pos: null, gente: [], pend: { lista: new Set(), gastos: new Set() }, sinSenal: !navigator.onLine, listo: { lista: false, gastos: false }, ultimo: 0 };
const abiertos = JSON.parse(localStorage.getItem("abiertos") || "{}");

const TIPOS = [
  ["nafta", "⛽", "Nafta"], ["peaje", "🛣️", "Peaje"], ["comida", "🍽️", "Comida"],
  ["super", "🛒", "Súper"], ["salida", "🎡", "Salida"], ["otro", "🧾", "Otro"],
];
const tipoDe = (t) => TIPOS.find((x) => x[0] === t) || TIPOS[5];
/** Igual que EnElCamino.adivinar de la app: para lo anotado sin tipo. */
function adivinar(n) {
  n = (n || "").toLowerCase(); const hay = (...p) => p.some((x) => n.includes(x));
  if (hay("nafta", "bencina", "ypf", "copec", "shell", "axion", "petrobras", "combustible", "carga")) return "nafta";
  if (hay("peaje")) return "peaje";
  if (hay("jumbo", "lider", "líder", "unimarc", "tottus", "santa isabel", "súper", "super", "almac", "carrefour", "vea")) return "super";
  if (hay("cena", "almuerzo", "desayuno", "merienda", "comida", "resto", "café", "cafe", "helado", "empanada", "pizza", "parrilla")) return "comida";
  if (hay("entrada", "paseo", "excursi", "museo", "salida", "playa", "parque")) return "salida";
  return "otro";
}

const nuevoId = () => Date.now().toString(36).padStart(9, "0") + Array.from({ length: 5 }, () => "abcdefghijklmnopqrstuvwxyz0123456789"[Math.floor(Math.random() * 36)]).join("");
const hoy = () => { const d = new Date(); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`; };
const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const num = (s) => { s = String(s || "").trim().replace(/\s/g, ""); if (/,\d{1,2}$/.test(s)) s = s.replace(/\./g, "").replace(",", "."); else s = s.replace(/[.,]/g, ""); const n = parseFloat(s); return isFinite(n) ? n : 0; };
const miles = (n) => Math.round(n).toLocaleString("es-AR");
const monto = (m, mo) => (mo === "ARS" ? "$ " : mo === "USD" ? "US$ " : mo + " ") + miles(m);
const DIAS = ["dom", "lun", "mar", "mié", "jue", "vie", "sáb"];
const diaYMes = (f) => { const d = new Date(f + "T12:00:00"); return isNaN(d) ? "" : `${DIAS[d.getDay()]} ${d.getDate()}/${d.getMonth() + 1}`; };

/* 🙂 caritas: mismo color y mismas iniciales que en la app */
const COLORES = ["#3B7BE0", "#A24BE0", "#12A366", "#E8487E", "#FF7A45", "#0E9AA7"];
function hash(s) { let h = 0; for (let i = 0; i < s.length; i++) h = (Math.imul(31, h) + s.charCodeAt(i)) | 0; return h; } // = String.hashCode de Java
const colorDe = (n) => COLORES[((hash(n.trim().toLowerCase()) % COLORES.length) + COLORES.length) % COLORES.length];
function iniciales(n, todos) {
  n = n.trim(); if (!n) return "?";
  const otros = todos.map((x) => x.trim()).filter((x) => x);
  const choca = otros.some((x) => x.toLowerCase() !== n.toLowerCase() && x[0].toLowerCase() === n[0].toLowerCase());
  const largo = Math.max(0, ...otros.filter((x) => x[0].toLowerCase() === n[0].toLowerCase()).map((x) => x.length));
  return choca && n.length >= largo && n.length > 1 ? n[0].toUpperCase() + n[1] : n[0].toUpperCase();
}
const gente = () => [...new Set([...E.gente, yo].filter((x) => x))];
const carita = (n, chica) => n ? `<span class="av${chica ? " ch" : ""}" style="background:${colorDe(n)}">${esc(iniciales(n, gente()))}</span>` : "";

/* ---------------- Firebase ---------------- */
const raiz = () => doc(db, "viajes", codigo);
const registro = (j) => ({ j: JSON.stringify(j), u: serverTimestamp(), q: yo });
const parse = (t) => { try { return JSON.parse(t); } catch { return null; } };

let escuchando = false;
function escuchar() {
  if (escuchando) return; escuchando = true;
  const r = raiz();
  const leer = (clave) => (s) => {
    const m = new Map(); const p = new Set();
    s.forEach((d) => { const j = parse(d.get("j")); if (j) m.set(d.id, j); if (d.metadata.hasPendingWrites) p.add(d.id); });
    if (!(s.metadata.fromCache && s.empty && !E.listo[clave])) { E[clave] = m; E.listo[clave] = !s.metadata.fromCache || !s.empty; }
    E.pend[clave] = p; E.sinSenal = s.metadata.fromCache;
    if (s.docChanges().some((c) => !c.doc.metadata.hasPendingWrites)) E.ultimo = Date.now();
    pintar();
  };
  onSnapshot(collection(r, "lista"), { includeMetadataChanges: true }, leer("lista"), fallo);
  onSnapshot(collection(r, "gastos"), { includeMetadataChanges: true }, leer("gastos"), fallo);
  onSnapshot(doc(r, "estado", "viaje"), (d) => { E.viaje = parse(d.get("j")); pintar(); }, fallo);
  onSnapshot(doc(r, "estado", "resumen"), (d) => { E.resumen = parse(d.get("j")); pintarSiQuieto(); }, fallo);
  onSnapshot(doc(r, "estado", "volver"), (d) => { E.volver = parse(d.get("j")); pintarSiQuieto(); const s = $("#volverP"); if (s) s.innerHTML = paraVolverCard(false); }, fallo);
  onSnapshot(doc(r, "estado", "sacados"), (d) => { E.sacados = parse(d.get("j")); pintarSiQuieto(); }, fallo);
  onSnapshot(doc(r, "estado", "cambio"), (d) => { E.cambio = parse(d.get("j")); if (pestana === "cambio" && escribiendoCambio()) pintarResultado(); else pintarSiQuieto(); }, fallo);
  onSnapshot(doc(r, "estado", "mapa"), (d) => { E.mapa = leerMapa(parse(d.get("j"))); if (pestana === "nafta") pintarSiQuieto(); }, fallo);
  onSnapshot(doc(r, "estado", "tanque"), (d) => { E.tanque = parse(d.get("j")); E.tanqueQuien = d.get("q") || ""; if (pestana === "nafta") pintarSiQuieto(); }, fallo);
  onSnapshot(collection(r, "gente"), (s) => { E.gente = s.docs.map((d) => d.get("n")).filter((x) => x); pintar(); }, fallo);
}
function fallo(e) { console.warn(e); aviso("No pude leer el viaje. Fijate que el link esté completo."); }

function anotarme() {
  const u = auth.currentUser; if (!u || !yo) return;
  setDoc(doc(raiz(), "gente", u.uid), { n: yo, u: serverTimestamp(), web: true }).catch((e) => console.warn(e));
}

/* ---------------- 🧳 la lista ---------------- */
function grupos() {
  const gs = [...E.lista.entries()].filter(([, o]) => o.k === "g").sort((a, b) => (a[1].o || 0) - (b[1].o || 0)).map(([, o]) => ({ n: o.n, i: o.i || "📦", items: [] }));
  [...E.lista.entries()].filter(([, o]) => o.k === "i" && (o.t || "").trim())
    .sort((a, b) => (a[1].o || 0) - (b[1].o || 0) || (a[0] < b[0] ? -1 : 1))
    .forEach(([id, o]) => {
      let g = gs.find((x) => x.n === o.g);
      if (!g) { g = { n: o.g, i: o.gi || "📦", items: [] }; gs.push(g); }
      g.items.push({ id, ...o });
    });
  return gs;
}
function tildar(id) {
  const o = E.lista.get(id); if (!o) return;
  const n = { ...o }; if (o.h) { delete n.h; delete n.q; } else { n.h = true; n.q = yo; }
  E.lista.set(id, n); pintar();
  setDoc(doc(raiz(), "lista", id), registro(n)).catch((e) => console.warn(e));
  if (navigator.vibrate) navigator.vibrate(12);
}
function agregarItem(g, texto) {
  const t = texto.trim(); if (!t) return;
  const gr = grupos().find((x) => x.n === g.n);
  const o = { k: "i", g: g.n, gi: g.i, o: (gr ? gr.items.length : 0), t };
  const id = nuevoId(); E.lista.set(id, o); pintar();
  setDoc(doc(raiz(), "lista", id), registro(o)).catch((e) => console.warn(e));
}

/* ---------------- 🧾 los gastos ---------------- */
const gastos = () => [...E.gastos.entries()].map(([id, o]) => ({ id, ...o })).sort((a, b) => (a.id < b.id ? 1 : -1));
const monedas = () => [...new Set(["ARS", (E.viaje && E.viaje.mon) || "ARS", "USD"])];
function aPesos(m, mo) {
  if (mo === "ARS") return m;
  const v = E.viaje || {};
  if (mo === "USD") return v.dolar > 0 ? m * v.dolar : 0;
  return v.cambio > 0 ? m * v.cambio : 0; // 0 = la app lo pasa a pesos con su cotización
}
/** 🇦🇷 Lo mismo en pesos argentinos, abajo y en chiquito, con las cotizaciones de la app. "" = ya está en pesos o falta la cotización. */
const chiquito = (p) => (p ? `<small class="arg">🇦🇷 ${p < 0 ? "−" : ""}${pesos(Math.abs(Math.round(p)))}</small>` : "");
function enAr(n, mo) {
  if (!mo || mo === "ARS") return "";
  const c = E.cambio || {};
  return chiquito(mo === "USD" ? (c.oficial > 0 ? n * c.oficial : aPesos(n, mo)) : c.mon === mo && c.pesosAca > 0 ? n * c.pesosAca : aPesos(n, mo));
}
/** Un gasto anotado: con los pesos que ya guardó, si los tiene. */
const gastoEnAr = (g) => ((g.mo || "ARS") === "ARS" || !(g.m > 0) ? "" : g.p > 0 ? chiquito(g.p) : enAr(g.m, g.mo));
/* 💳 Lo que va con la tarjeta de Mariela: en pesos, lo de afuera es un estimado (oficial + 30%) hasta que llegue el resumen. */
const conTarjeta = (m, mo) => aPesos(m, mo) * (mo === "ARS" ? 1 : 1.3);
/** Cuándo se lo devuelven: el 30 de ese mes (en febrero, el último día); si ya pasó, el del mes que viene. */
function venceDe(f) {
  const [a, m, d] = f.split("-").map(Number); const treinta = (a, m) => Math.min(30, new Date(a, m, 0).getDate());
  const otro = d > treinta(a, m), a2 = otro && m === 12 ? a + 1 : a, m2 = otro ? (m % 12) + 1 : m;
  return `${a2}-${String(m2).padStart(2, "0")}-${String(treinta(a2, m2)).padStart(2, "0")}`;
}
function guardarGasto(g) {
  const f = g.f || hoy();
  const o = { n: g.n, m: g.m, mo: g.mo, p: Math.round(g.tm ? conTarjeta(g.m, g.mo) : aPesos(g.m, g.mo)), f };
  if (g.tm) { o.tm = true; o.ve = g.ve || venceDe(f); }
  if (g.t) o.t = g.t;
  if (g.l > 0) o.l = g.l;
  if (g.pa) o.pa = g.pa;
  o.id = g.id; o.q = g.q || yo;
  E.gastos.set(g.id, o); pintar();
  setDoc(doc(raiz(), "gastos", g.id), registro(o)).catch((e) => console.warn(e));
}
function borrarGasto(id) {
  E.gastos.delete(id); pintar();
  deleteDoc(doc(raiz(), "gastos", id)).catch((e) => console.warn(e));
}

/* ---------------- 🎨 pantalla ---------------- */
const $ = (s) => document.querySelector(s);
let avisoT;
function aviso(t) { const a = $("#aviso"); a.textContent = t; a.classList.add("on"); clearTimeout(avisoT); avisoT = setTimeout(() => a.classList.remove("on"), 2600); }

function cabecera() {
  const v = E.viaje || {};
  const destino = (v.destino || "").split(",")[0].trim() || "Nuestro viaje";
  let sub = "";
  if (v.ida) {
    const dias = Math.round((new Date(v.ida + "T12:00:00") - new Date(hoy() + "T12:00:00")) / 864e5);
    const total = (v.dias || 0) + 1;
    sub = dias > 1 ? `Salen en ${dias} días` : dias === 1 ? "Salen mañana" : dias === 0 ? "Salen hoy 🎉" : (-dias < total ? `Día ${1 - dias} de ${total}` : "");
  }
  return `<div class="pan"><div class="t">VIAJAR DE A DOS</div><div class="g">${esc(destino)}</div><div class="s">${esc(sub || "La lista para salir y lo que van gastando")}</div></div>`;
}

function cartel() {
  const esperando = E.pend.lista.size + E.pend.gastos.size;
  const otros = gente().filter((x) => x.toLowerCase() !== yo.toLowerCase());
  const con = otros.length ? "con " + otros.join(" y ") : "";
  const hace = E.ultimo ? Math.floor((Date.now() - E.ultimo) / 60000) : -1;
  const cuando = hace < 0 ? "" : hace < 1 ? " · recién" : hace < 60 ? ` · hace ${hace} min` : "";
  if (E.sinSenal) return `<div class="cartel nar">📴 <span><b>Sin señal.</b> ${esperando ? `${esperando === 1 ? "1 cambio esperando" : esperando + " cambios esperando"}: se ${esperando === 1 ? "manda solo" : "mandan solos"} cuando vuelva.` : "Anotá igual: se manda solo cuando vuelva."}</span></div>`;
  if (esperando) return `<div class="cartel nar">⏳ <span>Mandando ${esperando === 1 ? "1 cambio" : esperando + " cambios"}…</span></div>`;
  return `<div class="cartel ver">🟢 <span><b>Al día${con ? " " + esc(con) : ""}</b>${cuando}</span></div>`;
}

function pintarLista() {
  const gs = grupos();
  if (!E.listo.lista && !gs.length) return `<div class="vacio">Cargando la lista…</div>`;
  if (!gs.length) return `<div class="vacio">Todavía no hay lista. La arma quien compartió el viaje desde su app.</div>`;
  const total = gs.reduce((a, g) => a + g.items.length, 0), hechos = gs.reduce((a, g) => a + g.items.filter((x) => x.h).length, 0);
  let h = `<div class="prog"><b>${total && hechos === total ? "¡Todo listo! 🎉" : `${hechos} de ${total} listos`}</b><div class="bar"><i style="width:${total ? (100 * hechos) / total : 0}%"></i></div></div>`;
  gs.forEach((g, gi) => {
    const hech = g.items.filter((x) => x.h).length, completo = g.items.length > 0 && hech === g.items.length;
    const abierto = abiertos[g.n] ?? !completo;
    h += `<div class="card"><div class="gtit" data-g="${gi}"><span>${esc(g.i)} ${esc(g.n.toUpperCase())}</span><span class="${completo ? "verde" : "suave"}">${completo ? "✓ listo" : `${hech} de ${g.items.length}`} ${abierto ? "▴" : "▾"}</span></div>`;
    if (abierto) {
      g.items.forEach((it) => {
        const pend = E.pend.lista.has(it.id);
        h += `<div class="it${it.h ? " hecho" : ""}" data-id="${esc(it.id)}"><span class="ck">${it.h ? "✓" : ""}</span><div class="tx">${esc(it.t)}${it.no && !it.h ? `<small>${esc(it.no)}</small>` : ""}${pend ? `<small>⏳ esperando señal</small>` : ""}</div>${it.h ? carita(it.q || "", true) : ""}</div>`;
      });
      h += `<div class="mas" data-g="${gi}">＋ algo más</div>`;
    }
    h += `</div>`;
  });
  return h;
}

/* 📍 Las paradas del plan (peajes, cargas de nafta): las manda la app de quien compartió. Marcarla = anotar su gasto
   con un id FIJO ("pa~" + parada, igual que en la app): si la marcan los dos, aunque sea sin señal, queda uno solo. */
const idDeParada = (id) => "pa~" + id.replace(/\//g, "_");
let paradasAbiertas = localStorage.getItem("paradasAbiertas") !== "0";
function pintarParadas(lista) {
  const ps = (E.resumen && E.resumen.paradas) || []; if (!ps.length) return "";
  const pagada = (p) => lista.find((g) => g.pa === p.id);
  const hechas = ps.filter(pagada).length, proxima = ps.find((p) => !pagada(p));
  let h = `<div class="card"><div class="gtit" id="parT"><span>📍 LAS PARADAS DEL CAMINO</span><span class="${hechas === ps.length ? "verde" : "suave"}">${hechas} de ${ps.length} ${paradasAbiertas ? "▴" : "▾"}</span></div>`;
  if (paradasAbiertas) {
    let vuelta = null;
    ps.forEach((p) => {
      if (p.v !== vuelta) { vuelta = p.v; h += `<div class="lab mt">${p.v ? "DE VUELTA" : "DE IDA"}</div>`; }
      const g = pagada(p), t = tipoDe(p.t);
      h += `<div class="par${g ? " hecha" : ""}${p === proxima ? " prox" : ""}" data-par="${esc(p.id)}"><span class="pic">${g ? "✓" : t[1]}</span>
        <div class="tx">${esc(p.ti)}<small>${g ? `${g.q ? esc(g.q) + " · " : ""}${esc(diaYMes(g.f))}` : (p.m > 0 ? "plan: " + monto(p.m, p.mo) + enAr(p.m, p.mo) + (p.l > 0 ? ` · ${nro(p.l, 1)} L` : "") : esc(p.d))}</small></div>
        ${g ? `${carita(g.q || "", true)}<b>${monto(g.m, g.mo || "ARS")}${gastoEnAr(g)}</b>` : `<button class="pagar" data-pagar="${esc(p.id)}">✓ Pagado</button>`}</div>`;
    });
    h += `<p class="suave chico">Tocá ✓ cuando paguen: se anota con el precio del plan y se ve en los dos teléfonos. Si fue otro monto, tocá la parada y corregilo.</p>`;
  }
  return h + `</div>`;
}
function pagarParada(id) {
  const p = ((E.resumen && E.resumen.paradas) || []).find((x) => x.id === id); if (!p) return;
  const g = { id: idDeParada(p.id), n: p.ti, m: p.m, mo: p.mo, t: p.t, l: p.l, pa: p.id, tm: !!p.tm };
  if (!(p.m > 0)) return hoja({ ...g, nuevaParada: true });
  guardarGasto(g);
  if (navigator.vibrate) navigator.vibrate(15);
  aviso(`✓ ${p.ti}: ${monto(p.m, p.mo)}${E.sinSenal ? " · se manda cuando haya señal" : ""}`);
}
function abrirParada(id) {
  const p = ((E.resumen && E.resumen.paradas) || []).find((x) => x.id === id); if (!p) return;
  const [gid, g] = [...E.gastos.entries()].find(([, o]) => o.pa === id) || [];
  if (g) hoja({ ...g, id: gid }); else hoja({ id: idDeParada(p.id), n: p.ti, m: p.m, mo: p.mo, t: p.t, l: p.l, pa: p.id, tm: !!p.tm, nuevaParada: true });
}

function pintarGastos() {
  const lista = gastos();
  let h = `<div class="card"><div class="lab">ANOTAR UN GASTO</div><div class="tipos">${TIPOS.map(([c, i, n]) => `<button class="tipo" data-t="${c}"><b>${i}</b>${n}</button>`).join("")}</div></div>` + pintarParadas(lista);
  const suyos = lista.filter((g) => g.tm && g.m > 0), delViaje = lista.filter((g) => !g.tm);
  if (delViaje.length) {
    const porMoneda = {}; monedas().forEach((m) => delViaje.some((g) => (g.mo || "ARS") === m) && (porMoneda[m] = 0)); delViaje.forEach((g) => (porMoneda[g.mo || "ARS"] = (porMoneda[g.mo || "ARS"] || 0) + (g.m || 0)));
    h += `<div class="card"><div class="lab">LLEVAN GASTADO</div><div class="bols">${Object.entries(porMoneda).map(([mo, m]) => `<div>${mo === "ARS" ? "Pesos" : mo === "USD" ? "Dólares" : mo}<b>${monto(m, mo)}${enAr(m, mo)}</b></div>`).join("")}</div></div>`;
  }
  if (suyos.length) h += `<div class="card">${fila2("💳 Con la tarjeta de Mariela", "no sale de la plata del viaje: se devuelve cuando llega el resumen", pesos(suyos.reduce((a, g) => a + (g.p || conTarjeta(g.m, g.mo || "ARS")), 0)), "ptotal")}</div>`;
  h += `<div class="card"><div class="lab">LO ANOTADO</div>`;
  if (!lista.length) h += `<div class="vacio chico">${E.listo.gastos ? "Todavía no anotaron nada. Tocá un botón de arriba." : "Cargando…"}</div>`;
  lista.forEach((g) => {
    const t = tipoDe(g.t || adivinar(g.n));
    const pend = E.pend.gastos.has(g.id);
    h += `<div class="ren" data-id="${esc(g.id)}">${carita(g.q || "")}<div class="tx">${g.pa === "aloj" ? "🏡" : t[1]} ${esc(g.n)}<small>${esc(diaYMes(g.f))}${g.l > 0 ? ` · ${g.l} L` : ""}${g.tm ? " · 💳 Tarjeta de Mariela" : ""}${pend ? " · ⏳ esperando señal" : E.sinSenal ? "" : " · ✓ compartido"}</small></div><b>${g.m > 0 ? monto(g.m, g.mo || "ARS") + gastoEnAr(g) : "no hizo falta"}</b></div>`;
  });
  return h + `</div>`;
}

function pintar() {
  if (pestana === "cambio" && escribiendoCambio()) return pintarResultado();
  if (!codigo) return pintarSinCodigo();
  if (!yo) return pintarNombre();
  const plan = elPlan(), nuevo = !!plan && enInicio;
  document.body.classList.toggle("nuevo", nuevo);
  $('meta[name="theme-color"]').content = nuevo ? "#ffb469" : "#f7f8fb";
  if (nuevo) return pintarInicio(plan);
  if (plan) $("#app").innerHTML = `<div class="sec-bar"><button data-inicio>‹ Inicio</button><b>${{ gastos: "🧾 Gastos", cambio: "💱 Cambio", nafta: "⛽ Nafta", lista: "🧳 Lista para salir", cuentas: "📋 Cuánto sale el viaje" }[pestana] || ""}</b><span></span></div>` + cartel() +
    (pestana === "lista" ? pintarLista() : pestana === "nafta" ? pintarNafta() : pestana === "cambio" ? pintarCambio() : pestana === "cuentas" ? presupuesto(true) : pintarGastos());
  else $("#app").innerHTML = cabecera() + cartel() + paraVolverCard(true) + paraGastarCard() + accesos() +
    `<div class="tabs"><button class="${pestana === "gastos" ? "on" : ""}" data-p="gastos">🧾 Gastos</button><button class="${pestana === "cambio" ? "on" : ""}" data-p="cambio">💱 Cambio</button>${E.mapa ? `<button class="${pestana === "nafta" ? "on" : ""}" data-p="nafta">⛽ Nafta</button>` : ""}<button class="${pestana === "lista" ? "on" : ""}" data-p="lista">🧳 Lista</button></div>` +
    (pestana === "lista" ? pintarLista() : pestana === "gastos" ? pintarGastos() : pestana === "nafta" ? pintarNafta() : pintarCambio()) + presupuesto() +
    `<div class="pie">Viaje ${esc(mostrar(codigo))} · sos <b>${esc(yo)}</b> · <a href="#" id="cambiarNombre">cambiar</a></div>`;
  if (pestana === "cambio") { pintarResultado(); prepararCamara(); }
  if (pestana === "nafta") { seguirGps(); const cv = $("#mapita"); if (cv && E.mapa) dibujar(cv, E.mapa, E.naftaKm, E.pos, E.naftaIda, E.naftaElegida); }
}

/* ---------------- ⛽ ¿Dónde cargo? (la misma cuenta que la app) ----------------
   El mapa y el tanque los manda la app (estado/mapa y estado/tanque). El 🚗 es el GPS de este teléfono: anda sin señal. */
let gpsId = null;
function seguirGps() {
  if (gpsId !== null || !navigator.geolocation) return;
  gpsId = navigator.geolocation.watchPosition((p) => {
    const nuevo = [p.coords.latitude, p.coords.longitude];
    const antes = E.pos; E.pos = nuevo;
    if (pestana === "nafta" && (!antes || Math.abs(antes[0] - nuevo[0]) + Math.abs(antes[1] - nuevo[1]) > 0.002)) pintarSiQuieto();
  }, (e) => { console.warn(e); E.gpsError = e.code === 1 ? "permiso" : "gps"; if (pestana === "nafta") pintarSiQuieto(); }, { enableHighAccuracy: true, maximumAge: 15000, timeout: 30000 });
}
function pintarNafta() {
  const m = E.mapa, tq = E.tanque || {};
  if (!m) return `<div class="vacio">Todavía no hay mapa. Lo baja la app de quien compartió el viaje.</div>`;
  const ida = tq.ida !== false;
  const [kmAca, lejos] = E.pos ? ubicar(m, E.pos[0], E.pos[1]) : [null, Infinity];
  const kmUsar = kmAca != null ? kmAca : tq.km >= 0 ? tq.km : null;
  const lt = litrosAca(m, tq, kmUsar);
  const tanque = tq.tq || 45, kml = tq.kml || 17, mon = tq.mon || "CLP", ppl = tq.ppl || 0;
  const precio = (e) => e.precio > 0 ? e.precio : e.pais === "AR" ? tq.pAR || 0 : tq.pCL || 0;
  const enPesos = (e) => (e.pais === "AR" ? precio(e) : precio(e) * ppl);
  const plata = (e, n) => (e.pais === "AR" ? "$ " : mon + " ") + miles(n);
  const ptxt = (e) => (e.pais === "AR" ? "súper " : "93 a ") + plata(e, precio(e)) + (e.precio > 0 ? "" : " (plan)");
  const c = kmUsar != null && lt != null ? aconsejar(m, kmUsar, ida, lt, kml, tanque, enPesos) : null;
  E.naftaKm = kmUsar; E.naftaIda = ida; E.naftaElegida = c && c.estacion;
  const hace = tq.t ? Math.max(0, Math.round((Date.now() - tq.t) / 60000)) : -1;
  const f = lt != null ? Math.max(0, Math.min(1, lt / tanque)) : 0;
  let h = `<div class="card"><div class="lab">🗺️ DÓNDE VAN · ${ida ? "🚗 IDA" : "🏠 VUELTA"}</div><canvas id="mapita" class="mapita"></canvas>
    <div class="tq">⛽ Tanque<div class="b"><i style="width:${Math.round(f * 100)}%"></i></div><b>${lt != null ? "≈ " + Math.round(lt) + " L" : "¿?"}</b></div>
    <p class="chico suave">${lt != null ? `Lo calcula con lo que marcó la app${E.tanqueQuien ? " de " + esc(E.tanqueQuien) : ""}${hace >= 0 ? (hace < 1 ? " recién" : hace < 60 ? ` hace ${hace} min` : ` hace ${Math.round(hace / 60)} h`) : ""} y los km que hicieron desde ahí. El auto hace ${String(kml).replace(".", ",")} km/l en llano; subiendo se cuenta más gasto y bajando menos.` : "La app todavía no marcó cuánto tiene el tanque."}</p>
    ${!E.pos ? `<p class="chico" style="color:#c27a00">${E.gpsError === "permiso" ? "Para ver dónde están, dale permiso de ubicación a esta página." : "📡 Buscando el GPS…"}</p>` : lejos > 30 ? `<p class="chico" style="color:#c27a00">Estás a ${Math.round(lejos)} km de la ruta guardada.</p>` : ""}</div>`;
  if (c && c.estacion) {
    const e = c.estacion;
    h += `<div class="card cons${c.apurado ? " rojo" : ""}"><div class="lab" style="color:${c.apurado ? "#e5484d" : "var(--verde)"}">${c.apurado ? "⚠️ CARGUEN YA EN" : "✅ LES CONVIENE CARGAR EN"}</div>
      <div class="ctit">${esc(titulo(e))}</div><p class="suave">${c.deVuelta ? "a la vuelta" : `a ${Math.round(c.kmHasta)} km · unos ${Math.round((c.kmHasta / 75) * 60)} minutos`} · ${esc(ptxt(e))}</p>
      <div class="bols"><div>Cargar<b>${c.lleno ? "lleno" : Math.round(c.litros) + " L"}</b>${c.lleno ? "unos " + Math.round(c.litros) + " L" : "no más"}</div><div>Sale más o menos<b>${plata(e, c.litros * precio(e))}</b>en efectivo</div></div>
      <div class="porque">💡 ${esc(c.porque)}</div>
      <a class="fuerte llevame" href="https://www.google.com/maps/dir/?api=1&destination=${e.lat},${e.lon}" target="_blank" rel="noopener">🧭 Llevame</a></div>`;
  } else if (c) h += `<div class="card cons"><div class="lab" style="color:var(--verde)">✅ POR AHORA NO HACE FALTA</div><div class="ctit" style="font-size:17px">${esc(c.porque)}</div></div>`;
  if (c && c.otras.length) {
    h += `<div class="card"><div class="lab">OTRAS ESTACIONES ADELANTE</div>`;
    c.otras.slice(0, 6).forEach((o) => { h += `<a class="cot" href="https://www.google.com/maps/dir/?api=1&destination=${o.e.lat},${o.e.lon}" target="_blank" rel="noopener"><span>⛽ ${esc(titulo(o.e))}<small class="suave" style="display:block;font-size:12px">a ${Math.round(o.kmHasta)} km · ${esc(ptxt(o.e))} · ${o.llegasCon >= 4 ? "llegan con ≈ " + Math.round(o.llegasCon) + " L" : "no llegan"}</small></span><b style="color:${o.e === c.estacion ? "var(--verde)" : o.llegasCon >= 4 ? "var(--suave)" : "#e5484d"}">${o.e === c.estacion ? "✓" : o.llegasCon >= 4 ? "›" : "✕"}</b></a>`; });
    h += `</div>`;
  }
  return h + `<p class="chico suave" style="text-align:center">${m.e.length} estaciones guardadas · precios: Argentina ${m.precios.includes("AR") ? "de cada estación" : "del plan"}, Chile ${m.precios.includes("CL") ? "de cada estación" : "del plan"}</p>`;
}

function pintarSinCodigo() {
  $("#app").innerHTML = `<div class="pan"><div class="t">VIAJAR DE A DOS</div><div class="g">Mis vacaciones</div><div class="s">Para entrar, abrí el link que te mandaron por WhatsApp.</div></div>
    <div class="card"><div class="lab">¿TENÉS EL CÓDIGO?</div><input id="cod" placeholder="Ej: K7Q-4M2" autocapitalize="characters" maxlength="8"><button class="fuerte" id="entrarCod">Entrar</button></div>`;
}
function pintarNombre() {
  $("#app").innerHTML = cabecera() + `<div class="card"><div class="lab">¿CÓMO TE LLAMÁS?</div><p class="suave">Así el otro sabe quién tildó o anotó cada cosa.</p><input id="nom" placeholder="Tu nombre" autocapitalize="words" value="${esc(yo)}"><button class="fuerte" id="entrarNom">Listo</button></div>`;
  setTimeout(() => $("#nom") && $("#nom").focus(), 50);
}

/* ---------------- 💱 el cambio ----------------
   Las cotizaciones las manda la app de quien compartió (Sincro.subirCambio → estado/cambio):
   { mon, oficial, porDolarAlla, pesosAca, acaEstimado, hora }. Solo efectivo, igual que la app:
   💵 llevando dólares: lo de allá ÷ porDolarAlla = dólares; cada dólar cuesta "oficial" pesos.
   🏦 comprados acá: lo de allá × pesosAca (lo que cobra una casa de cambio de Mendoza por cada uno). */
const PAISES = { CLP: ["Chile", "pesos chilenos", "🇨🇱"], UYU: ["Uruguay", "pesos uruguayos", "🇺🇾"], BRL: ["Brasil", "reales", "🇧🇷"], PYG: ["Paraguay", "guaraníes", "🇵🇾"], BOB: ["Bolivia", "bolivianos", "🇧🇴"], PEN: ["Perú", "soles", "🇵🇪"], EUR: ["Europa", "euros", "🇪🇺"], USD: ["Estados Unidos", "dólares", "🇺🇸"] };
const pais = (mo) => PAISES[mo] || ["allá", mo, "🌎"];
let cTexto = localStorage.getItem("cTexto") || "";
/** En qué se escribe: "alla" (CLP), "usd" (dólares → cuántos chilenos son) o "ars" (pesos argentinos). */
let modo = localStorage.getItem("cModo") || "alla";
/** ¿Está escribiendo en alguno de los tres renglones? (no hay que redibujar: se cerraría el teclado) */
const escribiendoCambio = () => !!document.activeElement?.dataset?.cn;
/** Dólares escritos con coma o con punto: 1,5 y 1.5 son uno y medio; 1.500 son mil quinientos. */
const numUsd = (s) => (/^\s*\d+\.\d{1,2}\s*$/.test(s) ? parseFloat(s) : num(s));

/** Números con coma y los decimales justos: 1,62 · 48,4 · 930 */
function nro(n, dec) {
  if (!isFinite(n)) return "0";
  if (dec === undefined) dec = Math.abs(n) >= 100 ? 0 : Math.abs(n) >= 10 ? 1 : 2;
  return n.toLocaleString("es-AR", { minimumFractionDigits: 0, maximumFractionDigits: dec });
}
const pesos = (n) => "$ " + miles(n);
const dolares = (n) => "US$ " + nro(n, n >= 100 ? 0 : 1);
const enMon = (n, mo) => mo + " " + miles(n);

/** Las cuentas de un monto de allá (los pesos argentinos van en dePesos). */
function cuentas(n, c) {
  const mo = c.mon;
  if (mo === "USD") return { alla: n, usd: n, porDolares: n * c.oficial, porAca: 0 };
  const alla = n;
  const usd = c.porDolarAlla > 0 ? alla / c.porDolarAlla : 0;
  return { alla, usd, porDolares: usd * c.oficial, porAca: c.pesosAca > 0 ? alla * c.pesosAca : 0 };
}
/** Al revés: tengo N pesos, ¿cuánto de allá me dan? */
function dePesos(p, c) {
  const viaDol = c.oficial > 0 ? (p / c.oficial) * (c.mon === "USD" ? 1 : c.porDolarAlla) : 0;
  const viaAca = c.pesosAca > 0 && c.mon !== "USD" ? p / c.pesosAca : 0;
  return { viaDol, viaAca, usd: c.oficial > 0 ? p / c.oficial : 0 };
}

function cambioListo() {
  const c = E.cambio;
  return c && c.oficial > 0 && (c.mon === "USD" || c.porDolarAlla > 0 || c.pesosAca > 0) ? c : null;
}

function pintarCambio() {
  const c = cambioListo();
  if (!c) return `<div class="card"><div class="lab">💱 EL CAMBIO</div><p class="suave">Todavía no llegaron las cotizaciones. Se mandan solas cuando ${esc(otroNombre())} abre su app Mis vacaciones con internet.</p></div>` + bloqueCamara(null);
  const [, nombreMon, bandera] = pais(c.mon);
  if (modo === "alla" && c.mon === "USD") modo = "usd";
  const renglones = [["usd", "🇺🇸", "USD", "Dólar"], ...(c.mon === "USD" ? [] : [["alla", bandera, c.mon, nombreMon[0].toUpperCase() + nombreMon.slice(1)]]), ["ars", "🇦🇷", "ARS", "Pesos argentinos"]];
  const unoAllaUsd = c.mon === "USD" ? "" : c.porDolarAlla > 0 ? `<b>${enMon(c.porDolarAlla, c.mon)}</b>` : "";
  let h = `<div class="card"><div class="lab">ESCRIBÍ EN CUALQUIERA <span class="i" data-i="tres">i</span></div>
    ${renglones.map(([q, b, cod, nom]) => `<label class="tresr"><span class="tb">${b}</span><span class="tn"><b>${esc(cod)}</b><small>${esc(nom)}</small></span><input data-cn="${q}" class="grande" inputmode="decimal" aria-label="${esc(nom)}" autocomplete="off"></label>`).join("")}
    <p class="suave chico">1 dólar = ${c.mon !== "USD" && c.porDolarAlla > 0 ? enMon(c.porDolarAlla, c.mon) + " = " : ""}🇦🇷 ${pesos(c.oficial)}</p>
    <div id="cres"></div></div>`;
  h += `<div id="ctabla"></div>`;
  h += bloqueCamara(c);
  // 📖 la explicación con los números de hoy
  const [nomPais] = pais(c.mon);
  if (c.mon !== "USD") {
    h += `<div class="card"><div class="lab">📖 PARA ENTENDER EL CAMBIO (1 MINUTO)</div><ol class="pasos">
      <li>En ${esc(nomPais)} todo está en <b>${esc(nombreMon)} (${esc(c.mon)})</b>.${c.porDolarAlla > 300 ? ` Los números son grandes: <b>${enMon(c.porDolarAlla >= 500 ? Math.round(c.porDolarAlla / 1000) * 1000 : Math.round(c.porDolarAlla / 100) * 100, c.mon)}</b> es más o menos <b>1 dólar</b>.` : ""}</li>
      ${c.porDolarAlla > 0 ? `<li>Llevamos <b>dólares</b> y los cambiamos allá en una casa de cambio. Por cada dólar nos dan unos ${unoAllaUsd}.</li>
      <li>Para saber cuánto es en plata nuestra: lo de allá <b>÷ ${nro(c.porDolarAlla)}</b> = dólares, y cada dólar nos costó <b>${pesos(c.oficial)}</b> en el banco.</li>` : ""}
      ${c.pesosAca > 0 ? `<li>Otra forma: comprar ${esc(nombreMon)} acá, en una casa de cambio de Mendoza. Cada uno sale <b>$ ${nro(c.pesosAca, 2)}</b>.</li>` : ""}
      <li>Pagamos <b>solo en efectivo</b>: nada de tarjeta.</li></ol></div>`;
  } else {
    h += `<div class="card"><div class="lab">📖 PARA ENTENDER EL CAMBIO</div><ol class="pasos"><li>Allá se paga en <b>dólares</b>.</li><li>Cada dólar nos costó <b>${pesos(c.oficial)}</b> en el banco.</li><li>Pagamos <b>solo en efectivo</b>.</li></ol></div>`;
  }
  // las cotizaciones (solo para ver: las carga la app)
  h += `<div class="card"><div class="lab">LAS COTIZACIONES QUE USA ${esc(otroNombre().toUpperCase())}</div>
    <div class="cot"><span>🇺🇸 Dólar en el banco</span><b>${pesos(c.oficial)}</b></div>
    ${c.mon !== "USD" && c.porDolarAlla > 0 ? `<div class="cot"><span>${pais(c.mon)[2]} 1 dólar allá (casa de cambio)</span><b>${enMon(c.porDolarAlla, c.mon)}</b></div>` : ""}
    ${c.mon !== "USD" && c.pesosAca > 0 ? `<div class="cot"><span>🏦 1 ${esc(c.mon)} en Mendoza${c.acaEstimado ? " (estimado)" : ""}</span><b>$ ${nro(c.pesosAca, 2)}</b></div>` : ""}
    <p class="suave chico">Las actualiza la app de ${esc(otroNombre())}${c.hora ? " · " + esc(c.hora) : ""}. Si cambian, te llegan solas.</p></div>`;
  return h;
}

function otroNombre() {
  const otros = gente().filter((x) => x.toLowerCase() !== yo.toLowerCase());
  return otros[0] || "quien compartió el viaje";
}

/** El mismo valor en las tres monedas (igual que Divisas.tres de la app): todo pasa por el dólar. null = falta esa cotización. */
function tres(n, en, c) {
  const r = c.mon === "USD" ? 0 : c.porDolarAlla, u = en === "usd" ? n : en === "ars" ? n / c.oficial : r > 0 ? n / r : null;
  return { usd: u, alla: en === "alla" ? n : u !== null && r > 0 ? u * r : null, ars: en === "ars" ? n : u !== null ? u * c.oficial : null };
}
const escritoCambio = () => (modo === "usd" ? numUsd(cTexto) : num(cTexto));
/** Pone los tres montos sin tocar el renglón en el que se está escribiendo. Sin nada escrito, un ejemplo clarito. */
function pintarTres(c) {
  const n = escritoCambio(), t = tres(n || (modo === "usd" ? 10 : 10000), modo, c);
  document.querySelectorAll("[data-cn]").forEach((i) => {
    const q = i.dataset.cn, v = t[q], txt = v === null ? "—" : q === "usd" ? nro(v, v < 1000 ? 2 : 0) : miles(v);
    i.placeholder = txt; i.classList.toggle("larga", txt.length > 10);
    if (i !== document.activeElement) i.value = n > 0 ? txt : "";
  });
}

/** Solo la parte que cambia al escribir (así el teclado no se cierra). */
function pintarResultado() {
  const c = cambioListo(), r = $("#cres"), tb = $("#ctabla"); if (!c || !r) return;
  pintarTres(c);
  const escrito = escritoCambio(), n = modo === "usd" ? tres(escrito, "usd", c).alla || 0 : escrito;
  if (c.mon === "USD") r.innerHTML = ""; // el dólar y los pesos ya están arriba
  else if (modo === "ars") {
    const d = dePesos(n, c);
    const filas = [];
    {
      if (d.viaDol > 0) filas.push(["💵 Llevando dólares", `${dolares(d.usd)}, cambiados allá`, enMon(d.viaDol, c.mon), false]);
      if (d.viaAca > 0) filas.push(["🏦 Comprados acá", "en una casa de cambio de Mendoza", enMon(d.viaAca, c.mon), false]);
      const mejor = filas.reduce((a, f) => (a && num(a[2].replace(/\D/g, "")) >= num(f[2].replace(/\D/g, "")) ? a : f), null);
      if (mejor && filas.length > 1) mejor[3] = true;
    }
    r.innerHTML = n > 0 && filas.length > 1 ? `<div class="lab mt">TE DAN ALLÁ <span class="i" data-i="reves">i</span></div>` + filas.map(fila).join("") + (filas.length > 1 ? pastilla(filas) : "") : "";
  } else {
    const k = cuentas(n, c);
    const filas = [];
    {
      if (k.porDolares > 0) filas.push(["💵 Llevando dólares", "dólares del banco, cambiados allá", pesos(k.porDolares), false]);
      if (k.porAca > 0) filas.push([`🏦 ${esc(c.mon)} comprados acá`, `en una casa de cambio de Mendoza${c.acaEstimado ? " (estimado)" : ""}`, pesos(k.porAca), false]);
      if (filas.length > 1) (k.porDolares <= k.porAca ? filas[0] : filas[1])[3] = true; else if (filas.length) filas[0][3] = true;
    }
    r.innerHTML = n > 0 && filas.length ? `<div class="lab mt">FORMAS DE PAGARLO (EFECTIVO) <span class="i" data-i="pesos">i</span></div>` + filas.map(fila).join("") + (filas.length > 1 ? pastilla(filas) : "") : "";
  }
  if (tb) tb.innerHTML = modo === "ars" ? "" : tablita(c);
}
const fila = ([t, s, m, mejor]) => `<div class="cren${mejor ? " mejor" : ""}"><div class="tx">${t}<small>${s}</small></div><b>${m}</b></div>`;
function pastilla(filas) {
  const m = filas.find((f) => f[3]); if (!m) return "";
  return `<div class="pasti">✓ Lo más barato: ${m[0].includes("dólares") ? "llevar dólares y cambiarlos allá" : "comprarlos acá con pesos"}</div>`;
}
function tablita(c) {
  if (c.mon === "USD") return "";
  const base = c.porDolarAlla > 300 ? [1000, 10000, 50000, 100000] : c.porDolarAlla > 30 ? [100, 1000, 5000, 10000] : [10, 50, 100, 500];
  const rows = base.map((v) => { const k = cuentas(v, c); return `<tr><td>${enMon(v, c.mon)}</td><td>${k.usd > 0 ? dolares(k.usd) : "—"}</td><td><b>${pesos(Math.min(...[k.porDolares, k.porAca].filter((x) => x > 0)))}</b></td></tr>`; }).join("");
  const k1 = cuentas(base[1], c);
  const truco = k1.porDolares > 0 ? `<p class="suave chico">💡 Truco: ${enMon(base[1], c.mon)} ≈ ${pesos(Math.min(...[k1.porDolares, k1.porAca].filter((x) => x > 0)))}</p>` : "";
  return `<div class="card"><div class="lab">TABLITA PARA TENER A MANO <span class="i" data-i="tabla">i</span></div><table class="tabla"><tr><th>Allá</th><th>Dólares</th><th>Pesos</th></tr>${rows}</table>${truco}</div>`;
}

/** ⓘ: la cuenta con los números de ese momento. */
function explicar(que) {
  const c = cambioListo(); if (!c) return;
  const t3 = tres(escritoCambio() || (modo === "usd" ? 10 : 10000), modo, c), n = (c.mon === "USD" ? t3.usd : t3.alla) || 0;
  const k = cuentas(n, c);
  let t = "";
  if (que === "tres") t = `<p>Es la misma plata en ${c.mon === "USD" ? "las dos" : "las tres"} monedas. Tocá la que quieras, escribí, y las otras se calculan solas.</p>` +
    (c.mon !== "USD" && c.porDolarAlla > 0 ? `<p>${pais(c.mon)[2]} Por cada dólar, una casa de cambio de allá da <b>${enMon(c.porDolarAlla, c.mon)}</b>.</p>` : "") + `<p>🇦🇷 Cada dólar cuesta <b>${pesos(c.oficial)}</b> en el banco.</p>`;
  else if (que === "pesos") {
    t = `<p>Lo mismo que cuesta allá, pagado de ${c.mon === "USD" || !k.porAca ? "esta forma" : "dos formas"}:</p>`;
    if (k.porDolares > 0) t += `<p>💵 <b>Llevando dólares:</b> ${c.mon === "USD" ? "" : `${enMon(n, c.mon)} ÷ ${nro(c.porDolarAlla)} = ${dolares(k.usd)}. `}Cada dólar nos costó ${pesos(c.oficial)} → <b>${pesos(k.porDolares)}</b>.</p>`;
    if (k.porAca > 0) t += `<p>🏦 <b>Comprados acá:</b> ${enMon(n, c.mon)} × $ ${nro(c.pesosAca, 2)} = <b>${pesos(k.porAca)}</b>.${c.acaEstimado ? " (El precio de Mendoza es estimado: el dólar del banco cruzado + 8%.)" : ""}</p>`;
    if (k.porDolares > 0 && k.porAca > 0) t += `<p>En verde, la más barata.</p>`;
  } else if (que === "reves") {
    const p = num(cTexto) || 100000, d = dePesos(p, c);
    t = `<p>💵 ${pesos(p)} ÷ ${pesos(c.oficial)} = ${dolares(d.usd)}${c.mon === "USD" ? "" : `; × ${nro(c.porDolarAlla)} = <b>${enMon(d.viaDol, c.mon)}</b>`}.</p>` + (d.viaAca > 0 ? `<p>🏦 ${pesos(p)} ÷ $ ${nro(c.pesosAca, 2)} = <b>${enMon(d.viaAca, c.mon)}</b>.</p>` : "");
  } else if (que === "tabla") t = `<p>Cada fila es la misma cuenta de arriba. En "Pesos" va la forma más barata (en efectivo).</p>`;
  modal("💡 La cuenta", t);
}
function modal(tit, html) {
  const f = document.createElement("div"); f.className = "fondo";
  f.innerHTML = `<div class="hoja"><div class="htit">${tit}</div><div class="expl">${html}</div><button class="fuerte" id="mok">Entendido</button></div>`;
  document.body.appendChild(f);
  f.addEventListener("click", (e) => { if (e.target === f || e.target.id === "mok") f.remove(); });
}

/* ---------------- 📷 la camarita ---------------- */
function bloqueCamara(c) {
  const lista = localStorage.getItem("camLista") === "1";
  return `<div class="card"><button class="cam" id="ccam"${c ? "" : " disabled"}>📷 Leer un precio con la cámara</button>
    <p class="suave chico">Apuntá a un cartel, un menú o la pantalla de un alquiler: los precios se marcan con lo que salen en pesos. Tocá uno para ver la cuenta. Lee la foto en el teléfono, sin internet${lista ? " · ✓ lista para usar sin señal" : ". La primera vez baja el lector (unos 7 MB, mejor con wifi)"}.</p>
    <input type="file" id="cfoto" accept="image/*" capture="environment" hidden></div>`;
}
let camMod = null;
const camara = () => camMod || (camMod = import(new URL("camara.js", location.href).href).catch((e) => { camMod = null; throw e; }));

/** Con wifi, deja el lector bajado de antemano para poder usarlo en la cordillera. */
function prepararCamara() {
  if (localStorage.getItem("camLista") === "1" || !navigator.onLine) return;
  const con = navigator.connection; if (con && (con.saveData || con.type === "cellular")) return;
  setTimeout(() => camara().then((m) => m.preparar()).then(() => { localStorage.setItem("camLista", "1"); if (pestana === "cambio") pintarSiQuieto(); }).catch((e) => console.warn(e)), 1500);
}

/** 📷 Cámara en vivo dentro de la página: apuntás y los precios aparecen marcados con lo que salen en pesos.
    Si el teléfono no deja usar la cámara acá, cae en sacar una foto (leerFoto). */
async function camaraEnVivo() {
  const c = cambioListo(); if (!c) return;
  if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) return $("#cfoto").click();
  let flujo;
  try { flujo = await navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: "environment" }, width: { ideal: 1920 }, height: { ideal: 1080 } }, audio: false }); }
  catch (e) { console.warn(e); aviso("No me dejó usar la cámara: sacá una foto"); return $("#cfoto").click(); }
  const f = document.createElement("div"); f.className = "fondo cam-f";
  f.innerHTML = `<div class="cam-hoja"><div class="cam-bar"><button id="kx">✕</button><span id="kest">Preparando…</span><button id="kfoto">🖼️ foto</button></div>
    <div class="cam-img"><video id="kvid" playsinline muted autoplay></video><div id="kcajas"></div></div><div id="kres"></div></div>`;
  document.body.appendChild(f);
  const vid = f.querySelector("#kvid"), est = f.querySelector("#kest"), cajas = f.querySelector("#kcajas");
  vid.srcObject = flujo;
  let vivo = true, quieto = false, precios = [], ancho = 1, alto = 1;
  const cerrar = () => { vivo = false; flujo.getTracks().forEach((t) => t.stop()); f.remove(); };
  f.querySelector("#kx").addEventListener("click", cerrar);
  f.querySelector("#kfoto").addEventListener("click", () => { cerrar(); $("#cfoto").click(); });
  const mejorPesos = (n) => { const k = cuentas(n, c); const v = [k.porDolares, k.porAca].filter((x) => x > 0); return v.length ? Math.min(...v) : 0; };
  const pintarCajas = () => {
    cajas.innerHTML = precios.map((p, i) => `<button class="caja" data-k="${i}" style="left:${(100 * p.x) / ancho}%;top:${(100 * p.y) / alto}%;width:${(100 * p.w) / ancho}%;height:${(100 * p.h) / alto}%"><span class="etq">${pesos(mejorPesos(p.n))}</span></button>`).join("");
  };
  const seguir = () => { quieto = false; vid.play().catch(() => {}); f.querySelector("#kres").innerHTML = ""; est.textContent = "Apuntá a un precio"; };
  cajas.addEventListener("click", (e) => {
    const b = e.target.closest(".caja"); if (!b) return;
    quieto = true; vid.pause();
    cajas.querySelectorAll(".caja").forEach((x) => x.classList.toggle("on", x === b));
    est.textContent = "Tocá ▶ para seguir";
    f.querySelector("#kres").innerHTML = `<button class="rev" id="kseguir" style="color:#fff;border-color:#ffffff66">▶ Seguir apuntando</button>` + resultadoFoto(precios[+b.dataset.k].n, c);
    f.querySelector("#kseguir").addEventListener("click", seguir);
    conectarResultado(f, c);
  });
  await new Promise((ok) => (vid.readyState >= 2 ? ok() : vid.addEventListener("loadeddata", ok, { once: true })));
  let m;
  try { m = await camara(); }
  catch (e) { console.warn(e); est.textContent = navigator.onLine ? "No pude cargar el lector" : "Sin señal: la primera vez hace falta internet"; return; }
  const cv = document.createElement("canvas");
  est.textContent = localStorage.getItem("camLista") === "1" ? "Apuntá a un precio" : "Bajando el lector (una sola vez)…";
  while (vivo) {
    if (quieto || vid.readyState < 2) { await new Promise((r) => setTimeout(r, 250)); continue; }
    const esc3 = Math.min(1, 1280 / Math.max(vid.videoWidth, vid.videoHeight));
    ancho = cv.width = Math.round(vid.videoWidth * esc3); alto = cv.height = Math.round(vid.videoHeight * esc3);
    cv.getContext("2d").drawImage(vid, 0, 0, cv.width, cv.height);
    try {
      const r = await m.leerPrecios(cv, (st, p) => { if (st.includes("load") || st.includes("initializ")) est.textContent = `Bajando el lector… ${Math.round(p * 100)}%`; });
      localStorage.setItem("camLista", "1");
      if (!vivo || quieto) continue;
      precios = r; pintarCajas();
      est.textContent = r.length ? "Tocá un precio" : "Apuntá a un precio";
    } catch (e) { console.warn(e); await new Promise((r) => setTimeout(r, 1000)); }
    await new Promise((r) => setTimeout(r, 300));
  }
}

async function leerFoto(archivo) {
  const c = cambioListo(); if (!c) return;
  const img = await new Promise((ok, mal) => { const i = new Image(); i.onload = () => ok(i); i.onerror = mal; i.src = URL.createObjectURL(archivo); });
  const esc2 = Math.min(1, 1800 / Math.max(img.naturalWidth, img.naturalHeight));
  const cv = document.createElement("canvas"); cv.width = Math.round(img.naturalWidth * esc2); cv.height = Math.round(img.naturalHeight * esc2);
  cv.getContext("2d").drawImage(img, 0, 0, cv.width, cv.height);
  const f = document.createElement("div"); f.className = "fondo cam-f";
  f.innerHTML = `<div class="cam-hoja"><div class="cam-bar"><button id="kx">✕</button><span id="kest">Leyendo la foto…</span><button id="kotra">📸 otra</button></div>
    <div class="cam-img"><img src="${cv.toDataURL("image/jpeg", 0.85)}"><div id="kcajas"></div></div><div id="kres"></div></div>`;
  document.body.appendChild(f);
  const est = f.querySelector("#kest");
  f.querySelector("#kx").addEventListener("click", () => f.remove());
  f.querySelector("#kotra").addEventListener("click", () => { f.remove(); $("#cfoto").click(); });
  let precios = [];
  try {
    const m = await camara();
    precios = await m.leerPrecios(cv, (st, p) => { est.textContent = st.includes("load") || st.includes("initializ") ? `Preparando el lector… ${Math.round(p * 100)}%` : `Leyendo la foto… ${Math.round(p * 100)}%`; });
    localStorage.setItem("camLista", "1");
  } catch (e) {
    console.warn(e);
    est.textContent = navigator.onLine ? "No pude leer la foto" : "Sin señal: la primera vez hace falta internet";
    f.querySelector("#kres").innerHTML = resultadoFoto(0, c);
    conectarResultado(f, c);
    return;
  }
  est.textContent = precios.length ? "Tocá un precio" : "No encontré precios: escribilo abajo";
  f.querySelector("#kcajas").innerHTML = precios.map((p, i) => `<button class="caja" data-k="${i}" style="left:${(100 * p.x) / cv.width}%;top:${(100 * p.y) / cv.height}%;width:${(100 * p.w) / cv.width}%;height:${(100 * p.h) / cv.height}%"></button>`).join("");
  f.querySelectorAll(".caja").forEach((b) => b.addEventListener("click", () => {
    f.querySelectorAll(".caja").forEach((x) => x.classList.toggle("on", x === b));
    f.querySelector("#kres").innerHTML = resultadoFoto(precios[+b.dataset.k].n, c); conectarResultado(f, c);
  }));
  if (!precios.length) { f.querySelector("#kres").innerHTML = resultadoFoto(0, c); conectarResultado(f, c); }
}
function resultadoFoto(n, c) {
  return `<div class="kcard"><div class="cfila"><span class="cmon">${esc(c.mon)}</span><input id="kn" class="grande" inputmode="decimal" placeholder="0" value="${n ? esc(String(n).replace(".", ",")) : ""}"></div><div id="kcuenta"></div>
    <div class="lab mt">ANOTARLO EN GASTOS COMO</div><div class="tipos">${TIPOS.map(([t, i, nom]) => `<button class="tipo" data-kt="${t}"><b>${i}</b>${nom}</button>`).join("")}</div></div>`;
}
function conectarResultado(f, c) {
  const inp = f.querySelector("#kn"), out = f.querySelector("#kcuenta");
  const cuenta = () => {
    const k = cuentas(num(inp.value), c);
    out.innerHTML = !num(inp.value) ? `<p class="suave chico">Tocá un precio de la foto o escribilo.</p>` :
      (k.porDolares > 0 ? fila(["💵 Llevando dólares", c.mon === "USD" ? "dólares del banco" : `${dolares(k.usd)}, cambiados allá`, pesos(k.porDolares), !k.porAca || k.porDolares <= k.porAca]) : "") +
      (k.porAca > 0 ? fila([`🏦 Con ${esc(c.mon)} comprados acá`, c.acaEstimado ? "estimado" : "casa de cambio de Mendoza", pesos(k.porAca), !k.porDolares || k.porAca < k.porDolares]) : "");
  };
  inp.addEventListener("input", cuenta); cuenta();
  f.querySelectorAll("[data-kt]").forEach((b) => b.addEventListener("click", () => {
    const m = num(inp.value); if (m <= 0) return inp.focus();
    f.remove(); pestana = "gastos"; localStorage.setItem("pestana2", pestana); pintar();
    hoja({ t: b.dataset.kt, m, mo: c.mon });
  }));
}

/* ---------------- 💰 el presupuesto (los mismos números del panel de la app) ---------------- */
let presAbierto = localStorage.getItem("presAbierto2") === "1";
function presupuesto(abierto) {
  const r = E.resumen; if (!r || !(r.total > 0)) return "";
  const sobra = (r.fondo || 0) - r.total;
  const pct = r.fondo > 0 ? Math.min(100, (100 * r.fondo) / r.total) : 0;
  const quedan = r.fondo > 0 ? (sobra >= 0 ? `<span class="verde">Les sobran <b>${pesos(sobra)}</b></span>` : `<span class="rojo">Faltan juntar <b>${pesos(-sobra)}</b></span>`) : `<span class="suave">Todavía no cargaron el fondo</span>`;
  let h = `<div class="card pres"><div class="gtit" id="presT"><span>🧳 ANTES DE SALIR Y LAS CUENTAS</span><span class="suave">${presAbierto ? "▴" : "▾"}</span></div>`;
  if (abierto) h = `<div class="card pres">`; else if (!presAbierto) return h + `</div>`;
  /* a otro país, la plata va arriba separada por para qué sirve: acá solo lo que sale el viaje, sin mezclar con el fondo */
  const afuera = conMoneda(r), pg = paraGastar(r);
  if (afuera) h += `<div class="ptot"><div><small>Todo el viaje, según el plan</small><b>${pesos(r.total)}</b></div></div>`;
  else h += `<div class="ptot"><div><small>Todo el viaje</small><b>${pesos(r.total)}</b></div><div class="der"><small>Fondo${r.aportes ? ` · ${r.aportes} aporte${r.aportes > 1 ? "s" : ""}` : ""}</small><b>${r.fondo > 0 ? pesos(r.fondo) : "—"}</b></div></div>
    <div class="bar"><i style="width:${pct}%;${sobra < 0 ? "background:#e8487e" : ""}"></i></div><div class="pqueda">${quedan}${r.fondo > 0 && sobra >= 0 ? " al final del viaje" : ""}</div>`;
  {
    const mos = (ic, col, tit, m, sub, sec) => `<div class="mos" data-sec="${sec}"><span class="mi" style="background:${col}22">${ic}</span><small>${tit}</small><b>${m > 0 ? pesos(m) : "—"}</b><em>${esc(sub)}</em><span class="ver">Ver ›</span></div>`;
    h += `<div class="mosg">` +
      (r.auto ? mos("🗺️", "#3B82F6", "La ruta", r.viaje, [r.km > 0 ? miles(r.km) + " km" : "", r.peajes > 0 ? r.peajes + " peajes" : ""].filter((x) => x).join(" · "), "ruta") : mos("✈️", "#3B82F6", "El viaje", r.viaje, "pasajes", "ruta")) +
      mos("🏠", "#F59E0B", "Alojamiento", r.aloj, [r.alojPag ? "✓ pagado" : "", r.alojNom, r.noches ? r.noches + " noches" : ""].filter((x) => x).join(" · "), "aloj") +
      mos("🧾", "#D946EF", "Gastos allá", r.gastos, [r.nivel, r.dias ? r.dias + " días" : ""].filter((x) => x).join(" · "), "gastos") +
      (afuera ? `<div class="mos" data-sec="plata"><span class="mi" style="background:#10B98122">💰</span><small>La plata</small><b>${pg ? dolares(pg.usd) + enAr(pg.usd, "USD") : "—"}</b><em>${pg ? "lo que tienen" : "falta cargarla"}</em><span class="ver">Ver ›</span></div></div>` :
      `<div class="mos" data-sec="plata"><span class="mi" style="background:#10B98122">💰</span><small>La plata</small><b class="${sobra >= 0 ? "verde" : "rojo"}">${r.fondo > 0 ? (sobra >= 0 ? "+" : "−") + pesos(Math.abs(sobra)) : "—"}</b><em>${r.fondo > 0 ? (sobra >= 0 ? "les sobra" : "falta juntar") : "falta el fondo"}</em><span class="ver">Ver ›</span></div></div>`) + `${(r.paseos || []).length ? `<div class="bolsa" data-sec="paseos"><div class="btit"><span>🎡 Paseos y playa</span><b>Ver ›</b></div></div>` : ""}
      ${(r.partes || []).length ? `<div class="lab mt">EN QUÉ SE VA LA PLATA</div>` + r.partes.map((x) => `<div class="cot"><span>${esc(x.i)} ${esc(x.n)}<small class="pdet">${esc(x.d || "")}</small></span><b>${pesos(x.m)}</b></div>`).join("") + `<div class="cot ptotal"><span>Todo el viaje</span><b>${pesos(r.total)}</b></div>` : ""}
      <p class="suave chico">Son los mismos números que ve ${esc(otroNombre())} en su app (en efectivo). Si cambia algo, se actualiza solo.</p>`;
  }
  return h + `</div>`;
}

/** Lo que se anotó DESPUÉS de que la app mandó su resumen, por moneda: así, si marcan algo con la otra app cerrada,
    los números de esta página se mueven igual. Si se borra algo, da negativo y la plata vuelve. */
function despues(r) {
  if (!r.sueltos || !E.listo.gastos) return {};
  const d = {};
  E.gastos.forEach((g) => { if (!g.tm && g.m > 0 && g.pa !== "aloj") d[g.mo || "ARS"] = (d[g.mo || "ARS"] || 0) + g.m; });
  Object.entries(r.sueltos).forEach(([m, n]) => { d[m] = (d[m] || 0) - n; });
  return d;
}
function quedaAhora(r) {
  const q = r.queda; if (!q) return q;
  const d = despues(r), m = (q.m || []).map((x) => { const n = x.q - (d[x.c] || 0); return { ...x, q: n, p: Math.round(n * x.a) }; });
  Object.entries(d).forEach(([c, n]) => { if (Math.abs(n) > 0.001 && !m.some((x) => x.c === c)) { const a = c === "ARS" ? 1 : aPesos(1, c); m.push({ c, q: -n, p: Math.round(-n * a), a, compraron: 0, pagaron: 0 }); } });
  return { ...q, m, total: m.reduce((t, x) => t + x.p, 0) };
}

/** 🏖️ Para gastar allá: la misma cuenta que la app (nucleo/ParaGastar.kt), en la moneda de allá y con lo que tienen de verdad. */
function paraGastar(r) {
  const p = r && r.pg; if (!p || !(p.r > 0)) return null;
  const d = despues(r), usd = p.usd - (d.USD || 0), loc = p.loc - (d[p.mon] || 0);
  const hechas = new Set([...E.gastos.values()].map((g) => g.pa).filter((x) => x));
  const falta = (vuelta) => (r.paradas || []).filter((x) => !!x.v === vuelta && x.mo === p.mon && !hechas.has(x.id)).reduce((a, x) => a + x.m, 0);
  const ida = falta(false), vuelta = falta(true), sale = (E.viaje || {}).ida, total = r.dias || 1;
  let dia = sale ? Math.round((new Date(hoy() + "T12:00:00") - new Date(sale + "T12:00:00")) / 864e5) + 1 : 1;
  const viajando = sale && dia >= 1; if (dia < 1 || dia > total + 1) dia = 1;
  const dias = Math.max(1, total - dia + 1), t = usd * p.r + loc - ida - vuelta - (p.aloj || 0);
  /* 🛒 lo que falta comprar no cuenta hasta que tocan "Ya compré" en la app (con una app vieja no viene: null) */
  const comprar = viajando || !p.falta ? null : p.falta;
  return { mon: p.mon, usd, loc, r: p.r, comprar, prex: p.prex || 0, alla: !!p.alla, donde: p.donde || "", viajando, ida, vuelta, aloj: p.aloj || 0, total: t, dias, porDia: Math.max(0, t) / dias };
}
/** 🛣️ Los últimos días: cuánto guardar para los peajes y la bencina de la vuelta (la misma cuenta que nucleo/ParaVolver.kt). */
function paraVolver() {
  const r = E.resumen, v = E.viaje || {}; if (!r || !conMoneda(r)) return null;
  const vuelve = r.vuelve; if (!vuelve) return null;
  const quedan = Math.round((new Date(vuelve + "T12:00:00") - new Date(hoy() + "T12:00:00")) / 864e5);
  if (quedan > 2 || quedan < 0 || (v.ida && hoy() < v.ida)) return null;
  const hechas = new Set([...E.gastos.values()].map((g) => g.pa).filter((x) => x));
  const l = (r.paradas || []).filter((x) => x.v && x.mo === r.mon && x.m > 0 && !hechas.has(x.id)); if (!l.length) return null;
  const n = l.reduce((a, x) => a + x.m, 0), paso = n >= 5000 ? 5000 : n >= 500 ? 500 : 10;
  return { monto: Math.ceil(n / paso - 1e-9) * paso, mon: r.mon, vuelve, listo: !!(E.volver && E.volver.ok && E.volver.f === vuelve),
    cuando: quedan === 0 ? "hoy" : quedan === 1 ? "mañana" : "el " + ["domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado"][new Date(vuelve + "T12:00:00").getDay()],
    para: [l.some((x) => x.t === "peaje") ? "los peajes" : "", l.some((x) => x.t === "nafta") ? "la bencina" : ""].filter((x) => x).join(" y ") };
}
/** En el inicio (corta) desaparece con "Ya los tengo"; en La plata queda un renglón para volver atrás. */
function paraVolverCard(corta) {
  const a = paraVolver(); if (!a) return "";
  const m = enMon(a.monto, a.mon), p = paraGastar(E.resumen);
  if (a.listo) return corta ? "" : `<div class="card volverok"><b>✓ Ya tienen ${m} para volver</b><button data-volver="0">Todavía no</button></div>`;
  return `<div class="card volver"><small>🛣️ PARA VOLVER ${a.cuando.toUpperCase()}</small><b class="gran">Guarden ${m}</b>${p ? enArDe(p)(a.monto) : enAr(a.monto, a.mon)}
    <p>En efectivo, para ${a.para} de ${esc(pais(a.mon)[0])}.${corta ? "" : " Ya están separados de lo que gastan por día."}</p><button data-volver="1">✓ Ya los tengo</button></div>`;
}
function volverListo(ok) {
  const a = paraVolver(); if (!a) return;
  E.volver = { f: a.vuelve, ok }; pintar(); const s = $("#volverP"); if (s) s.innerHTML = paraVolverCard(false);
  setDoc(doc(raiz(), "estado", "volver"), registro(E.volver)).catch((e) => console.warn(e));
  aviso(ok ? "✓ Listo, no se los recuerdo más" : "Se los vuelvo a recordar");
}
/** ⛽ Nafta y peajes de acá sin pagar, con margen (igual que PlataDelViaje.rutaDeAca). */
function rutaDeAca(r) {
  const hechas = new Set([...E.gastos.values()].map((g) => g.pa).filter((x) => x));
  const n = (r.paradas || []).filter((x) => x.mo === "ARS" && !x.tm && !hechas.has(x.id)).reduce((a, x) => a + x.m, 0);
  return n > 0 ? Math.ceil((n * 1.05) / 1e4 - 1e-9) * 1e4 : 0;
}
/** 💱 El botón "CLP | US$": en qué se ven los montos de allá. Queda guardado en este teléfono. */
let verUsd = localStorage.getItem("verUsd") === "1";
const enQue = (p) => (n) => { if (!verUsd) return enMon(p.r >= 100 ? Math.round(n / 100) * 100 : n, p.mon); return "US$ " + miles(Math.round(n / p.r)); };
/** 🇦🇷 Un monto de "Para gastar" en pesos argentinos: sale de los dólares, así que va al dólar oficial y al cambio de esa cuenta (igual que enArDe en la app). */
const enArDe = (p) => (n) => { const o = (E.cambio || {}).oficial || aPesos(1, "USD"); return o > 0 ? chiquito(Math.round((n / p.r) * o / 100) * 100) : ""; };
const botonMoneda = (p) => `<div class="vermon"><button data-ver="0" class="${verUsd ? "" : "on"}">${esc(p.mon)}</button><button data-ver="1" class="${verUsd ? "on" : ""}">US$</button></div>`;
/** La app todavía no sabe cuánta plata tienen: se dice eso, no el plan como si fuera lo que hay. */
const faltaPlata = (r) => `<div class="card"><div class="lab">🏖️ PARA GASTAR EN ${esc(pais(r.mon)[0].toUpperCase())}</div><b>Falta cargar cuánta plata tienen</b><p class="suave chico">Se carga desde la app de ${esc(otroNombre())}, en La plata.</p></div>`;
const conMoneda = (r) => r.mon && r.mon !== "ARS" && r.mon !== "USD";
function paraGastarCard() {
  const r = E.resumen; if (!r) return "";
  const p = paraGastar(r); if (!p) return conMoneda(r) ? faltaPlata(r) : r.disp && r.disp.total > 0 ? `<div class="card">${disponible(r)}</div>` : "";
  return `<div class="card gastar" data-sec="plata"><strong class="tengo">🏦 Tienen ${tienenTxt(p)}</strong>${porDia(p)}
    ${p.comprar && p.comprar.length ? `<em class="falta">🛒 Falta comprar ${p.comprar.map((c) => plata(c.m, c.c)).join(" y ")}</em>` : ""}</div>`;
}
/** 📅 Cuánto da por día allá, igual que CajaPorDia en la app. El botón CLP | US$ cambia solo esto. */
function porDia(p) {
  const m = enQue(p);
  return `<div class="gcab"><small>📅 PARA GASTAR POR DÍA</small>${botonMoneda(p)}</div>` + (p.total < 0 ? `<b class="gran rojo">No alcanza: faltan ${m(-p.total)}</b>` :
    `<b class="gran">${m(p.porDia)}</b>${enArDe(p)(p.porDia)}<strong>para los dos, en ${esc(pais(p.mon)[0])}, ${dias(p)}</strong>`);
}
const pesosQueTienen = () => { const q = quedaAhora(E.resumen); return q && q.cargado ? q.m.find((x) => x.c === "ARS") : null; };
function tienenTxt(p) {
  const ars = pesosQueTienen(), l = [p.usd !== 0 ? dolares(p.usd) : "", p.loc > 0 ? plata(p.loc, p.mon) : "", ars && ars.q ? pesos(ars.q) : ""].filter((x) => x);
  return l.length < 2 ? l.join("") : l.slice(0, -1).join(", ") + " y " + l[l.length - 1];
}
const dias = (p) => `${p.dias} día${p.dias > 1 ? "s" : ""}`;
/** La plata, igual que en la app: lo que tienen (como en el banco), cómo lo llevan y cuánto da por día. */
function detalleGastar(p) {
  const r = E.resumen, f = pais(p.mon)[2], m = enQue(p), P = esc(pais(p.mon)[0]), nom = p.mon === "CLP" ? "Chilenos" : esc(p.mon), ars = pesosQueTienen();
  const ren = (izq, sub, n, mo) => fila2(izq, sub, `<span class="tengo">${plata(n, mo)}</span>${enAr(n, mo)}`);
  let h = `<div class="card tenes"><div class="lab">🏦 LO QUE TIENEN</div>${ren(`🇺🇸 Dólares${infoPlata("USD")}`, "", p.usd, "USD")}${ars ? ren(`🇦🇷 Argentinos${infoPlata("ARS")}`, "", ars.q, "ARS") : ""}
    ${ren(`${f} ${nom}${infoPlata(p.mon)}`, p.loc < 0 ? "ya pagado allá, con dólares o tarjeta" : "", p.loc, p.mon)}
    ${(p.comprar || []).map((c) => `<div class="falta2"><small>🛒 Falta comprar</small><b>${plata(c.m, c.c)}</b><span>${[c.p > 0 ? `🇦🇷 ${pesos(c.p)}` : "", c.c === "USD" ? "" : "para los peajes de ida"].filter((x) => x).join(", ")}</span></div>`).join("")}
    ${p.alla && p.comprar ? `<p class="suave chico">Los ${nom.toLowerCase()} los sacan cambiando dólares al cruzar.</p>` : ""}
    <p class="suave chico">Si un número no es ese, ${esc(otroNombre())} lo corrige en su app.</p></div>`;
  const pl = elPlan();
  const separa = [p.ida + p.vuelta > 0 ? `${m(p.ida + p.vuelta)} para ${p.vuelta > 0 ? `peajes y bencina de ${P}` : `peajes de ${P}`}` : "", p.aloj > 0 ? `${m(p.aloj)} del alojamiento sin pagar` : ""].filter((x) => x);
  if (pl) h += `<div class="card gastar2"><b class="gran${pl.alcanza ? "" : " rojo"}">${pl.alcanza ? "🏔️ Alcanza para todo" : `Faltan ${usd(-pl.enDolares(pl.sobra))}`}</b>${fila2("Gastan en todo el viaje", "peajes, comida, micro, paseos y la vuelta", enMon(pl.gastan, pl.mon))}${pl.alcanza ? fila2("🛟 Para imprevistos", "si no pasa nada, vuelven con esto", usd(pl.enDolares(pl.sobra)), "ptotal") : ""}</div>`;
  else h += `<div class="card gastar2">${porDia(p)}${separa.length ? `<p class="suave chico">Ya separé ${separa.join(" y ")}.</p>` : ""}</div>`;
  if (ars) {
    const comprar = (p.comprar || []).reduce((a, c) => a + c.p, 0), nafta = rutaDeAca(r), sin = ars.q - comprar - nafta;
    h += `<details class="card"><summary>🇦🇷 Para qué son los pesos argentinos</summary>
      ${comprar > 0 ? fila2("🛒 Para comprar lo que falta", "", pesos(comprar)) : ""}${nafta > 0 ? fila2("⛽ Nafta y peaje de acá", p.viajando ? "lo que falta pagar, con un margen" : "ida y vuelta, con un margen", pesos(nafta)) : ""}
      ${sin >= 0 ? fila2("🔒 Sin tocar", "su respaldo", `<span class="verde">${pesos(sin)}</span>`, "ptotal") : fila2("⚠️ No alcanza", "para todo lo de arriba", `<span class="rojo">faltan ${pesos(-sin)}</span>`, "ptotal")}</details>`;
  }
  return `<div id="detG"><div id="volverP">${paraVolverCard(false)}</div>${h}</div>`;
}
/** ⓘ Para qué sirve cada plata: lo mismo que dice la app (paraQueSirve en PlataAlla.kt). */
const infoPlata = (mo) => ` <span class="i" data-plata="${esc(mo)}">i</span>`;
function paraQueSirve(mo) {
  const p = paraGastar(E.resumen); if (!p) return;
  const lugar = esc(pais(p.mon)[0]), nom = p.mon === "CLP" ? "chilenos" : esc(p.mon);
  if (mo === "USD") modal("🇺🇸 ¿Para qué sirven los dólares?", `<p>Son la plata para gastar en ${lugar}.</p><p>💵 Van en billetes y se cambian allá.</p>`);
  else if (mo === "ARS") modal("🇦🇷 ¿Para qué sirven los argentinos?", `<p>⛽ Para la nafta y el peaje de este lado.</p><p>🇺🇸 Para comprar dólares. Con los dólares, allá sacan los ${nom}.</p><p>🔒 El resto queda de respaldo${p.donde ? ` en ${esc(p.donde)}` : ""}.</p><p>En ${lugar} no sirven.</p>`);
  else modal(`${pais(p.mon)[2]} ¿Para qué sirven los ${nom}?`, `<p>🛣️ Para los peajes de ida, que se pagan en efectivo.</p><p>💵 Conviene sacarlos cambiando dólares.</p><p>🛒 Con pesos argentinos salen más caros: si comprás, que sean esos pocos.</p>`);
}
/* ---------------- 🏔️ el inicio: la plata día por día ---------------- */
function elPlan() {
  const r = E.resumen, p = r && r.dpd && E.listo.gastos ? paraGastar(r) : null;
  return p && calcular(r.dpd, p, r.paradas || [], paraElPlan([...E.gastos.values()]), hoy(), losSacados());
}
/** ✕ Lo que sacaron del plan de este viaje. dpd.x = la app de Martin ya entiende la ✕. */
const losSacados = () => { const r = E.resumen, s = E.sacados; return new Set(r && r.dpd && r.dpd.x && s && s.f === r.dpd.dias[0].f ? s.l || [] : []); };
function guardarSacados(l) {
  E.sacados = { f: E.resumen.dpd.dias[0].f, l: [...l].sort() };
  setDoc(doc(raiz(), "estado", "sacados"), registro(E.sacados)).catch((e) => console.warn(e));
  const p = elPlan(); if (p && enInicio) pintarInicio(p);
}
/** Los toques de "¿a dónde va?": devuelve true si era uno de esos. */
function tocoAdonde(t) {
  const b = t.closest("[data-rep]"); if (!b) return false;
  const l = losSacados(); if (b.dataset.rep === "1") l.add(REPARTIR); else l.delete(REPARTIR);
  guardarSacados(l); return true;
}
/** La ventanita de la comida o los paseos: se vuelve a dibujar con cada ✕, sin cerrarse. */
function ventanaDelDia(fecha, tipo) {
  let abierta = null;
  const que = () => { const p = elPlan(), d = p && p.dias.find((x) => x.f === fecha), c = d && d.cosas.find((x) => x.tipo === tipo);
    return c && ventanaCosa(c, (n) => enMon(n, p.mon), { f: fecha, p, sacados: losSacados(), saca: !!E.resumen.dpd.x, abierta }); };
  const v = que(); if (!v) return;
  const f = ventana(...v);
  f.addEventListener("click", (e) => {
    const b = e.target.closest("[data-abre],[data-saca],[data-pone],[data-rep]"); if (!b) return;
    const l = losSacados();
    if (b.dataset.abre) abierta = abierta === b.dataset.abre ? null : b.dataset.abre;
    else if (b.dataset.saca) { abierta = null; l.add(b.dataset.saca); guardarSacados(l); }
    else if (b.dataset.pone) { l.delete(b.dataset.pone); l.delete(b.dataset.pone2); guardarSacados(l); }
    else tocoAdonde(e.target);
    const n = que(); if (n) f.querySelector(".cuerpo").innerHTML = n[2]; else f.remove();
  });
}
const items = () => [...E.lista.values()].filter((o) => o.k === "i");
const lasHechas = () => new Set([...E.gastos.values()].map((g) => g.pa).filter((x) => x));
function pintarInicio(p) {
  const corrido = $(".sellos")?.scrollLeft || 0;
  if (diaElegido === null || !p.dias[diaElegido]) diaElegido = elegidoAlAbrir(p);
  const alerta = E.sinSenal || E.pend.lista.size + E.pend.gastos.size > 0;
  $("#app").innerHTML = inicio({ p, sel: diaElegido, hoy: hoy(), yo, plata: (n) => enMon(n, p.mon), saca: !!E.resumen.dpd.x, sellos: sellos(E.resumen, items(), lasHechas()), alojamiento: linkAlojamiento(),
    arriba: alerta ? cartel() : "", volver: paraVolverCard(true), abajo: (alerta ? "" : cartel()) + `<div class="pie">Viaje ${esc(mostrar(codigo))} · sos <b>${esc(yo)}</b> · <a href="#" id="cambiarNombre">cambiar</a></div>` });
  $(".sellos").scrollLeft = corrido;
}
function irA(v) { pestana = v; enInicio = false; history.pushState({ vista: v }, "", location.href); pintar(); scrollTo(0, 0); }
function ventana(tit, sub, html, boton) {
  const f = document.createElement("div"); f.className = "fondo medio";
  f.innerHTML = `<div class="vent" role="dialog" aria-label="${esc(tit)}"><h3>${esc(tit)}</h3>${sub ? `<p>${esc(sub)}</p>` : ""}<div class="cuerpo">${html}</div>${boton ? `<button class="ok2">${esc(boton[0])}</button>` : ""}<button class="ok">Listo</button></div>`;
  document.body.appendChild(f);
  f.addEventListener("click", (e) => { if (e.target === f || e.target.closest("button.ok, [data-cierra]")) f.remove(); });
  if (boton) f.querySelector(".ok2").addEventListener("click", () => { f.remove(); boton[1](); });
  return f;
}
/** Abre la ventanita de lo que tocaron. */
function abrirVentana(que) {
  const p = elPlan(); if (!p) return;
  const r = E.resumen, d = p.dias[diaElegido], m = (n) => enMon(n, p.mon), signo = (ok) => (ok ? "ok" : "mal");
  if (que === "gasto") ventana("¿Qué pagaron?", "", `<div class="tipos">${TIPOS.map(([c, i, n]) => `<button class="tipo" data-cierra data-t="${c}"><b>${i}</b>${n}</button>`).join("")}</div>`);
  else if (que === "mas") ventana("Todo lo demás", "", `<div class="men">${[["🧾", "Gastos y paradas", `data-ir="gastos"`], (r.paseos || []).length ? ["🎡", "Paseos y playa", `data-sec="paseos"`] : null, ["💰", "La plata", `data-sec="plata"`],
    E.mapa ? ["⛽", "Nafta", `data-ir="nafta"`] : null, ["🏠", "Alojamiento", `data-sec="aloj"`], ["🗺️", "La ruta", `data-sec="ruta"`], ["📋", "Cuánto sale el viaje", `data-ir="cuentas"`]].filter((x) => x).map(([i, n, a]) => `<button data-cierra ${a}><i>${i}</i>${n}</button>`).join("")}</div>`);
  else if (que === "real") { const de = d.plan - d.real; ventana("Lo que anotaron ese día", "", linea("Gastaron", m(d.real)) + linea("El plan era", m(d.plan)) + linea(de >= 0 ? "Gastaron menos" : "Se pasaron", m(Math.abs(de)), "", signo(de >= 0)), ["Ver los gastos", () => irA("gastos")]); }
  else if (que.startsWith("cosa")) { const c = d.cosas[+que.slice(4)]; if (c) ventanaDelDia(d.f, c.tipo); }
  else if (que === "comer") ventana(...ventanaComer(r.destino, p.dias.some((y) => y.cuando === "hoy")));
  else if (que === "sobra") {
    const probar = cambiosParaProbar(p.r), cuerpo = (x) => { const p = elPlan(), s = p.sobraA(x);
      return (p.ahorro > 0 ? linea("Sobra del viaje", m(p.sobra - p.ahorro)) + linea("Lo que sacaron", "+ " + m(p.ahorro)) : "") + linea("Tienen", usd(p.enDolares(p.sobra)), m(p.sobra), "ok") + adondeVa(losSacados()) + `<h4>¿Y si pagan menos por el dólar?</h4><div class="op">${probar.map((y, i) => `<button data-c="${y}" aria-pressed="${y === x}">${miles(y)}<small>${["ahora", "si baja", "si baja más"][i]}</small></button>`).join("")}</div>` + linea("Tienen", m(p.gastan + s)) + linea("Gastan en todo el viaje", m(p.gastan)) +
        linea(s >= 0 ? "Les sobran" : "Les faltan", m(Math.abs(s)), "unos " + usd(Math.floor(Math.abs(s) / x + 1e-6)), signo(s >= 0)) + (p.cambioMinimo > 0 ? `<p>Alcanza mientras paguen ${m(p.cambioMinimo)} o más.</p>` : ""); };
    const f = ventana("Para imprevistos", "Es lo que sobra después de pagar todo. Si no pasa nada, vuelven con esta plata.", cuerpo(p.r));
    f.addEventListener("click", (e) => { if (tocoAdonde(e.target)) f.querySelector(".cuerpo").innerHTML = cuerpo(p.r); const b = e.target.closest("[data-c]"); if (b) f.querySelector(".cuerpo").innerHTML = cuerpo(+b.dataset.c); });
  } else if (que.startsWith("sello-")) {
    const s = sellos(r, items(), lasHechas()).find((x) => "sello-" + x.clave === que); if (!s) return;
    if (s.clave === "aloj") ventana("Alojamiento", `${r.noches} noches${r.alojNom ? ", " + r.alojNom : ""}.`, linea(r.alojPag ? "Ya pagado" : "Falta pagar", r.alojNoche > 0 ? plata(r.alojNoche * r.noches, r.alojMon) : pesos(r.aloj), "", signo(r.alojPag)), ["Ver el alojamiento", () => seccion("aloj")]);
    else if (s.clave === "tanque") { const t = r.paradas.find((x) => x.id === "salida");
      ventana("Primer tanque", t.tm ? "Va con la tarjeta de Mariela. No toca los dólares ni los pesos: después se le devuelve." : "Sale de los pesos argentinos.", linea(s.falta ? "Falta cargarlo" : "Ya cargado", pesos(t.m), s.falta ? "antes de salir, calculado" : "calculado", "ok"), ["Ver las paradas", () => irA("gastos")]); }
    else if (s.clave === "pesos") {
      const h = lasHechas(), l = r.paradas.filter((x) => x.mo === "ARS" && !x.tm && x.m > 0 && !h.has(x.id)), ruta = rutaDeAca(r), ars = pesosQueTienen(), margen = ruta - l.reduce((a, x) => a + x.m, 0);
      const comprar = (paraGastar(r).comprar || []).reduce((a, c) => a + c.p, 0), q = ars ? ars.q - ruta - comprar : 0;
      ventana(s.n, "Nafta y peaje de acá. Sale de los pesos de la cuenta.", (ars ? linea("Tienen", pesos(ars.q)) : "") + l.map((x) => linea(esc(x.ti), pesos(x.m), x.ti.includes("vuelta") ? "" : x.v ? "a la vuelta" : "a la ida")).join("") + (margen > 0.5 ? linea("Margen, por si sube", pesos(margen)) : "") +
        (comprar > 0 ? linea("Para comprar lo que falta", pesos(comprar)) : "") + (ars ? linea(q >= 0 ? "Quedan" : "Faltan", pesos(Math.abs(q)), "", signo(q >= 0)) : ""), ["Ver las paradas", () => irA("gastos")]);
    } else ventana(s.n, s.clave === "soapex" ? "El seguro para entrar a Chile con el auto." : "Para salir con el auto en condiciones.", linea(s.falta ? "Todavía falta" : s.clave === "soapex" ? "Ya pagado" : "Listo", s.falta ? "" : "✓", "", signo(!s.falta)), ["Abrir la lista", () => irA("lista")]);
  }
}
function linkAlojamiento() {
  const r = E.resumen || {}, ciudad = (r.destino || "").split(",")[0].trim();
  const q = r.alojDir ? (r.alojDir.toLowerCase().includes(ciudad.toLowerCase()) ? r.alojDir : `${r.alojDir}, ${ciudad}`) : r.alojLat ? `${r.alojLat},${r.alojLon}` : "";
  return q ? "https://www.google.com/maps/search/?api=1&query=" + encodeURIComponent(q) : "";
}

/** Lo que se busca apurado: cómo llegar y qué hacer. */
function accesos() {
  const r = E.resumen; if (!r) return "";
  const q = linkAlojamiento();
  const h = (q ? `<a target="_blank" rel="noopener" href="${q}"><i>🏠</i>Ir al alojamiento</a>` : "") +
    ((r.paseos || []).length ? `<button data-sec="paseos"><i>🎡</i>Paseos y playa</button>` : "");
  return h ? `<div class="accesos">${h}</div>` : "";
}

/** 🏖️ La plata para gastar allá: comida, salidas y lo que quedó libre (sin imprevistos, o el tanque con la tarjeta). */
function disponible(r, detalle) {
  const d = r.disp; if (!d || !(d.total > 0)) return "";
  const allaTxt = d.alla > 0 ? `≈ ${enMon(d.alla, r.mon)} · ` : "";
  const porque = [d.impr > 0 ? `imprevistos ${pesos(d.impr)}` : "", d.tanque > 0 ? `primer tanque ${pesos(d.tanque)}` : ""].filter((x) => x).join(" + ");
  return `<div class="disp"${detalle ? "" : ` data-sec="plata"`}><small>🏖️ Plata para gastar allá</small><b>${pesos(d.total)}</b><em>${allaTxt}unos ${pesos(d.porDia)} por día para los dos</em>${!detalle && d.libre > 0 ? `<em>Incluye ${pesos(d.libre)} de plata libre</em>` : ""}
    ${d.falta > 0 ? `<em class="rojo">⚠️ Al fondo todavía le faltan ${pesos(d.falta)} para cubrir todo el viaje</em>` : ""}</div>` +
    (detalle ? (d.comida > 0 ? fila2("🍽️ Comida y súper", "", pesos(d.comida)) : "") + (d.salidas > 0 ? fila2("🎡 Salidas", "", pesos(d.salidas)) : "") + (d.otros > 0 ? fila2("🧾 Otros gastos", "", pesos(d.otros)) : "") +
      (porque ? fila2("🎉 Plata libre", porque, `<span class="verde">${pesos(d.libre)}</span>`) : "") + `<p class="suave chico">El alojamiento, la nafta y los peajes van aparte: no están contados acá.</p>` : "");
}

/* ---------------- 🔎 las secciones (igual que en la app, solo para mirar) ---------------- */
const plata = (n, mo) => (!mo || mo === "ARS" ? pesos(n) : mo === "USD" ? dolares(n) : enMon(n, mo));
const fila2 = (izq, sub, der, cls) => `<div class="cot${cls ? " " + cls : ""}"><span>${izq}${sub ? `<small class="pdet">${sub}</small>` : ""}</span><b>${der}</b></div>`;
const esDe = (x, ...pal) => pal.some((p) => (x.n || "").toLowerCase().startsWith(p));
function seccion(sec) {
  const r = E.resumen; if (!r) return;
  const partes = r.partes || [];
  let tit = "", h = "";
  if (sec === "ruta") {
    tit = r.auto ? "🗺️ La ruta" : "✈️ El viaje";
    const hs = r.horas > 0 ? `${Math.floor(r.horas)} h ${String(Math.round((r.horas % 1) * 60)).padStart(2, "0")} min de manejo` : "";
    h += `<div class="card"><div class="ptot"><div><small>${esc(r.desde || "Salida")} → ${esc(r.destino || "")}</small><b>${r.km > 0 ? miles(r.km) + " km" : "—"}</b></div><div class="der"><small>${r.idaYVuelta ? "ida y vuelta" : "solo ida"}</small><b>${pesos(r.viaje)}</b></div></div>${hs ? `<p class="suave chico">🕐 ${hs} (de ida, sin paradas)</p>` : ""}
      ${r.desde && r.destino ? `<a class="mapa" target="_blank" rel="noopener" href="https://www.google.com/maps/dir/?api=1&origin=${encodeURIComponent(r.desde)}&destination=${encodeURIComponent(r.destino)}&travelmode=driving">📍 Ver el camino en Google Maps</a>` : ""}</div>`;
    const naf = partes.filter((x) => x.i === "⛽" || esDe(x, "noches en el camino"));
    if (naf.length) h += `<div class="card"><div class="lab">NAFTA Y PARADAS</div>${naf.map((x) => fila2(`${esc(x.i)} ${esc(x.n)}`, esc(x.d), pesos(x.m))).join("")}
      ${r.plan ? `<p class="suave chico">⛽ Salen con el tanque lleno y llenan en <b>${esc(r.plan.ultima)}</b>.${r.plan.alla > 0 ? ` Allá cargan unos <b>${r.plan.alla} L</b>.` : " Con eso alcanza para ir y volver."}</p>` : ""}</div>`;
    const pj = r.peajesL || [];
    if (pj.length) {
      const grupo = (t, l) => l.length ? `<div class="lab mt">${t}</div>` + l.map((x) => fila2(`🛣️ ${esc(x.n)}`, esc(x.d || ""), x.sp ? "sin precio" : plata(x.m, x.mo) + enAr(x.m, x.mo))).join("") : "";
      h += `<div class="card"><div class="lab">PEAJES (EN EFECTIVO)</div>${grupo("DE IDA", pj.filter((x) => x.s !== "VUELTA"))}${r.idaYVuelta ? grupo("DE VUELTA", pj.filter((x) => x.s !== "IDA")) : ""}
        ${partes.filter((x) => esDe(x, "peajes")).map((x) => fila2("Total peajes", "", pesos(x.m), "ptotal")).join("")}</div>`;
    }
  } else if (sec === "aloj") {
    tit = "🏠 Alojamiento";
    h += `<div class="card"><div class="ptot"><div><small>${r.noches || 0} noches${r.alojNoche > 0 ? ` · ${plata(r.alojNoche, r.alojMon)} la noche${enAr(r.alojNoche, r.alojMon)}` : ""}</small><b>${esc(r.alojNom || "Alojamiento")}</b></div><div class="der"><small>Total</small><b>${r.aloj > 0 ? pesos(r.aloj) : "—"}</b></div></div>
      ${r.alojPag ? `<p class="verde"><b>✅ Ya está pagado</b>: no hay que llevar esa plata.</p>` : ""}${r.alojDir ? `<p>📍 ${esc(r.alojDir)}</p>` : ""}
      ${r.alojLink ? `<a class="mapa" target="_blank" rel="noopener" href="${esc(r.alojLink)}">🔗 Ver el anuncio</a>` : `<p class="suave chico">Todavía no cargaron el link del alojamiento.</p>`}
      ${r.alojDir || r.alojLat ? `<a class="mapa" target="_blank" rel="noopener" href="https://www.google.com/maps?q=${r.alojDir ? encodeURIComponent(`${r.alojDir}, ${(r.destino || "").split(",")[0]}`) : `${r.alojLat},${r.alojLon}`}">📍 Dónde queda</a>` : ""}</div>`;
    const al = partes.filter((x) => esDe(x, "alojamiento"));
    if (al.length) h += `<div class="card"><div class="lab">LA CUENTA</div>${al.map((x) => fila2(`${esc(x.i)} ${esc(x.n)}`, esc(x.d), pesos(x.m))).join("")}</div>`;
  } else if (sec === "gastos") {
    tit = "🧾 Gastos allá";
    const gs = partes.filter((x) => x.i !== "⛽" && !esDe(x, "peajes", "alojamiento", "pasajes", "noches en el camino"));
    h += `<div class="card"><div class="ptot"><div><small>${esc(r.nivel || "")}${r.dias ? ` · ${r.dias} días` : ""}</small><b>Lo planeado</b></div><div class="der"><small>Total</small><b>${pesos(gs.reduce((a, x) => a + x.m, 0))}</b></div></div>
      ${gs.map((x) => fila2(`${esc(x.i)} ${esc(x.n)}`, esc(x.d), pesos(x.m))).join("")}</div>
      <div class="card"><p class="suave chico" style="margin:0">🧾 Lo que ya gastaron está en la pestaña <b>Gastos</b>, y lo podés anotar vos también.</p></div>`;
  } else if (sec === "paseos") {
    tit = "🎡 Paseos y playa";
    h += `<div class="card"><p class="suave chico" style="margin:0">Ideas para cada día: nada es obligatorio y no está sumado en los gastos. Tocá un lugar para ver el camino. Los precios son por persona.</p></div>`;
    const ida = (E.viaje || {}).ida, SEM = ["Domingo", "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado"];
    [...new Set((r.paseos || []).map((x) => x.dia))].forEach((n) => {
      const f = n > 0 && ida ? new Date(ida + "T12:00:00") : null;
      if (f) f.setDate(f.getDate() + n - 1);
      /* 🚗 si ese día van en auto, x.a trae lo que cambia (consejo, plata y camino) */
      const dd = n > 0 && r.dpd ? r.dpd.dias[n - 1] : null, conAuto = !!dd && losSacados().has(enAuto(dd.f));
      const l = r.paseos.filter((x) => x.dia === n).map((x) => (conAuto && x.a ? { ...x, ...x.a } : x));
      h += `<div class="card"><div class="lab">${f && !isNaN(f) ? `${SEM[f.getDay()]} ${f.getDate()}/${f.getMonth() + 1} · ` : n > 0 ? `Día ${n} · ` : ""}${esc(l[0].t)}</div>${l[0].c ? `<p class="suave chico">${esc(l[0].c)}</p>` : ""}
        ${l.map((x) => `<a class="cot" target="_blank" rel="noopener" href="${esc(x.l)}"><span>${esc(x.i)} ${esc(x.n)}<small class="pdet">🕐 ${esc(x.h)}<br>${esc(x.d)}</small></span><b${x.p === "Gratis" ? ` class="verde"` : ""}>${esc(x.p)}${/^CLP [\d.]+$/.test(x.p) ? enAr(+x.p.replace(/\D/g, ""), "CLP") : ""}</b></a>`).join("")}
        ${n > 0 ? `<p class="chico"><b>${l[0].s > 0 ? `Para los dos: ${enMon(l[0].s, "CLP")}${l[0].q ? `. Incluye ${esc(l[0].q)}.` : ""}${enAr(l[0].s, "CLP")}` : "Todo gratis"}</b></p>` : ""}</div>`;
    });
  } else if (sec === "plata") {
    tit = "💰 La plata";
    const pg = paraGastar(r);
    if (pg) h += detalleGastar(pg);
    else if (conMoneda(r)) h += faltaPlata(r);
    else {
      const sobra = (r.fondo || 0) - r.total;
      if (r.disp && r.disp.total > 0) h += `<div class="card">${disponible(r, true)}</div>`;
      h += `<div class="card"><div class="lab">EL FONDO DEL VIAJE</div>${(r.aportesL || []).map((a) => fila2(`💵 ${esc(a.n)}`, "", pesos(a.m))).join("")}${fila2("Juntaron", "", pesos(r.fondo || 0), "ptotal")}
      ${fila2("Sale todo el viaje", "", pesos(r.total))}${fila2(sobra >= 0 ? "Les sobra" : "Falta juntar", "", `<span class="${sobra >= 0 ? "verde" : "rojo"}">${pesos(Math.abs(sobra))}</span>`, "ptotal")}</div>`;
    }
  }
  h += `<p class="suave chico" style="text-align:center">Lo arma la app de ${esc(otroNombre())}. Si cambia algo allá, acá se actualiza solo.</p>`;
  const f = document.createElement("div"); f.className = "fondo sec-f";
  f.innerHTML = `<div class="sec-hoja"><div class="sec-bar"><button id="sx">‹ Volver</button><b>${tit}</b><span></span></div>${h}</div>`;
  document.body.appendChild(f);
  f.querySelector("#sx").addEventListener("click", () => { history.back(); });
  history.pushState({ sec }, "", location.href);
  const cerrar = () => { f.remove(); removeEventListener("popstate", cerrar); };
  addEventListener("popstate", cerrar);
}

/* ---------------- la hojita para anotar un gasto ---------------- */
function hoja(g) {
  const nuevo = !g.id || !!g.nuevaParada;
  const t = tipoDe(g.t || adivinar(g.n || ""));
  const mons = monedas();
  let tm = !!g.tm;
  let mo = g.mo || (t[0] === "nafta" ? "ARS" : mons[1] || "ARS");
  const fondo = document.createElement("div"); fondo.className = "fondo";
  fondo.innerHTML = `<div class="hoja"><div class="htit">${t[1]} ${nuevo ? t[2] : "Lo anotado"}</div>
    <input id="hn" placeholder="${esc(t[2])} (¿dónde?)" value="${esc(g.n && !nuevo ? g.n : "")}">
    <input id="hm" class="grande" inputmode="decimal" placeholder="0" value="${g.m ? esc(String(g.m).replace(".", ",")) : ""}">
    <div class="mons">${mons.map((m) => `<button data-m="${m}" class="${m === mo ? "on" : ""}">${m === "ARS" ? "Pesos" : m === "USD" ? "Dólares" : m}</button>`).join("")}</div>
    ${t[0] === "nafta" ? `<input id="hl" inputmode="decimal" placeholder="Litros (opcional)" value="${g.l > 0 ? esc(String(g.l).replace(".", ",")) : ""}">` : ""}
    <div class="hpago"><small>¿Con qué se pagó?</small><div class="pago"><button data-tm="0" class="${tm ? "" : "on"}">👛 Plata del viaje</button><button data-tm="1" class="${tm ? "on" : ""}">💳 Tarjeta de Mariela</button></div>
    <label id="hvl" ${tm ? "" : "hidden"}>Se devuelve el <input id="hv" type="date" value="${esc(g.ve || venceDe(g.f || hoy()))}"></label></div>
    <button class="fuerte" id="hg">Guardar</button>
    <div class="hfila">${nuevo ? "" : `<button class="rojo" id="hb">Borrar</button>`}<button class="suave" id="hc">Cancelar</button></div></div>`;
  document.body.appendChild(fondo);
  const cerrar = () => fondo.remove();
  fondo.addEventListener("click", (e) => { if (e.target === fondo) cerrar(); });
  fondo.querySelectorAll(".mons button").forEach((b) => b.addEventListener("click", () => { mo = b.dataset.m; fondo.querySelectorAll(".mons button").forEach((x) => x.classList.toggle("on", x === b)); }));
  fondo.querySelectorAll(".pago button").forEach((b) => b.addEventListener("click", () => { tm = b.dataset.tm === "1"; fondo.querySelectorAll(".pago button").forEach((x) => x.classList.toggle("on", x === b)); fondo.querySelector("#hvl").hidden = !tm; }));
  fondo.querySelector("#hc").addEventListener("click", cerrar);
  fondo.querySelector("#hb")?.addEventListener("click", () => { if (confirm("¿Borrar este gasto?")) { borrarGasto(g.id); cerrar(); aviso("Borrado"); } });
  fondo.querySelector("#hg").addEventListener("click", () => {
    const m = num(fondo.querySelector("#hm").value);
    if (m <= 0) { fondo.querySelector("#hm").focus(); return; }
    const n = fondo.querySelector("#hn").value.trim() || t[2];
    const l = fondo.querySelector("#hl") ? num(fondo.querySelector("#hl").value) : 0;
    guardarGasto({ ...g, id: g.id || nuevoId(), n, m, mo, t: t[0], l, tm, ve: tm ? fondo.querySelector("#hv").value : "" });
    cerrar(); aviso(E.sinSenal ? "✓ Anotado · se manda cuando haya señal" : "✓ Anotado");
  });
  setTimeout(() => fondo.querySelector(nuevo ? "#hm" : "#hn").focus(), 60);
}

/* ---------------- toques ---------------- */
document.addEventListener("click", (e) => {
  const el = (s) => e.target.closest(s);
  let x;
  if (el("[data-inicio]")) history.state?.vista ? history.back() : ((enInicio = true), pintar());
  else if ((x = el("[data-dia]"))) { diaElegido = +x.dataset.dia; pintar(); }
  else if ((x = el("[data-auto]"))) { const l = losSacados(); if (x.dataset.auto === "1") l.add(enAuto(x.dataset.f)); else l.delete(enAuto(x.dataset.f)); guardarSacados(l); }
  else if ((x = el("[data-v]"))) abrirVentana(x.dataset.v);
  else if ((x = el("[data-ir]"))) irA(x.dataset.ir);
  else if ((x = el(".tabs button"))) { pestana = x.dataset.p; localStorage.setItem("pestana2", pestana); pintar(); scrollTo(0, 0); }
  else if ((x = el(".it"))) tildar(x.dataset.id);
  else if ((x = el("[data-pagar]"))) pagarParada(x.dataset.pagar);
  else if ((x = el(".par[data-par]"))) abrirParada(x.dataset.par);
  else if (el("#parT")) { paradasAbiertas = !paradasAbiertas; localStorage.setItem("paradasAbiertas", paradasAbiertas ? "1" : "0"); pintar(); }
  else if ((x = el("[data-volver]"))) volverListo(x.dataset.volver === "1");
  else if ((x = el("[data-ver]"))) {
    verUsd = x.dataset.ver === "1"; localStorage.setItem("verUsd", verUsd ? "1" : "0"); pintar();
    const d = $("#detG"), p = d && paraGastar(E.resumen); if (p) d.outerHTML = detalleGastar(p);
  }
  else if ((x = el(".mos[data-sec], .bolsa[data-sec], .disp[data-sec], .gastar[data-sec], .accesos [data-sec], .dock [data-sec], .men [data-sec]"))) seccion(x.dataset.sec);
  else if (el("#presT")) { presAbierto = !presAbierto; localStorage.setItem("presAbierto2", presAbierto ? "1" : "0"); pintar(); }
  else if ((x = el(".gtit"))) { const g = grupos()[+x.dataset.g]; const comp = g.items.length && g.items.every((i) => i.h); abiertos[g.n] = !(abiertos[g.n] ?? !comp); localStorage.setItem("abiertos", JSON.stringify(abiertos)); pintar(); }
  else if ((x = el(".mas"))) { const g = grupos()[+x.dataset.g]; const t = prompt(`Agregar a ${g.n}:`); if (t) agregarItem(g, t); }
  else if ((x = el(".tipo[data-t]"))) hoja({ t: x.dataset.t });
  else if ((x = el(".ren"))) { const g = E.gastos.get(x.dataset.id); if (g) hoja({ ...g, id: x.dataset.id }); }
  else if ((x = el("[data-plata]"))) paraQueSirve(x.dataset.plata);
  else if ((x = el(".i[data-i]"))) explicar(x.dataset.i);
  else if (el("#ccam")) camaraEnVivo().catch((x) => { console.warn(x); $("#cfoto").click(); });
  else if (el("#entrarCod")) { const c = normalizar($("#cod").value); if (!c) return aviso("El código tiene 6 letras y números"); location.hash = c; }
  else if (el("#entrarNom")) { const n = $("#nom").value.trim(); if (!n) return; yo = n; localStorage.setItem("yo", yo); anotarme(); pintar(); }
  else if (el("#cambiarNombre")) { e.preventDefault(); pintarNombre(); }
});
document.addEventListener("input", (e) => { const q = e.target.dataset?.cn; if (q) { modo = q; cTexto = e.target.value; localStorage.setItem("cModo", modo); localStorage.setItem("cTexto", cTexto); pintarResultado(); } });
/* al tocar un renglón queda vacío para escribir (con lo que valía, clarito); si no se escribe nada, vuelve a como estaba */
document.addEventListener("focusin", (e) => { const q = e.target.dataset?.cn; if (q) e.target.value = q === modo ? cTexto : ""; });
document.addEventListener("focusout", (e) => { if (e.target.dataset?.cn) setTimeout(() => { const c = cambioListo(); if (c) pintarTres(c); }); });
document.addEventListener("change", (e) => { if (e.target.id === "cfoto" && e.target.files[0]) { leerFoto(e.target.files[0]).catch((x) => { console.warn(x); aviso("No pude abrir la foto"); }); e.target.value = ""; } });
document.addEventListener("keydown", (e) => { if (e.key === "Enter" && e.target.id === "nom") $("#entrarNom").click(); if (e.key === "Enter" && e.target.id === "cod") $("#entrarCod").click(); });
addEventListener("popstate", (e) => { if (e.state?.sec) return; enInicio = !e.state?.vista; if (!enInicio) pestana = e.state.vista; pintar(); if (enInicio) scrollTo(0, 0); });
addEventListener("hashchange", () => location.reload());
addEventListener("online", () => { E.sinSenal = false; pintar(); });
addEventListener("offline", () => { E.sinSenal = true; pintar(); });
setInterval(() => codigo && yo && pintarSiQuieto(), 30000);
function pintarSiQuieto() { if (!document.querySelector(".fondo")) pintar(); }

/* ---------------- arrancar ---------------- */
pintar();
if (codigo) {
  localStorage.setItem("codigo", codigo);
  onAuthStateChanged(auth, (u) => {
    if (u) { escuchar(); anotarme(); return; }
    signInAnonymously(auth).catch((e) => { console.warn(e); aviso(navigator.onLine ? "No pude entrar al viaje" : "Sin señal: abrilo una vez con internet"); });
  });
}
if ("serviceWorker" in navigator) navigator.serviceWorker.register("sw.js").catch(() => {});
