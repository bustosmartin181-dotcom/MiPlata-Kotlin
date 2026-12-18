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
let pestana = localStorage.getItem("pestana") || "lista";
const E = { lista: new Map(), gastos: new Map(), viaje: null, gente: [], pend: { lista: new Set(), gastos: new Set() }, sinSenal: !navigator.onLine, listo: { lista: false, gastos: false }, ultimo: 0 };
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
function guardarGasto(g) {
  const o = { n: g.n, m: g.m, mo: g.mo, p: Math.round(aPesos(g.m, g.mo)), f: g.f || hoy() };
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

function pintarGastos() {
  const lista = gastos();
  let h = `<div class="card"><div class="lab">ANOTAR UN GASTO</div><div class="tipos">${TIPOS.map(([c, i, n]) => `<button class="tipo" data-t="${c}"><b>${i}</b>${n}</button>`).join("")}</div></div>`;
  if (lista.length) {
    const porMoneda = {}; monedas().forEach((m) => lista.some((g) => (g.mo || "ARS") === m) && (porMoneda[m] = 0)); lista.forEach((g) => (porMoneda[g.mo || "ARS"] = (porMoneda[g.mo || "ARS"] || 0) + (g.m || 0)));
    h += `<div class="card"><div class="lab">LLEVAN GASTADO</div><div class="bols">${Object.entries(porMoneda).map(([mo, m]) => `<div>${mo === "ARS" ? "Pesos" : mo === "USD" ? "Dólares" : mo}<b>${monto(m, mo)}</b></div>`).join("")}</div></div>`;
  }
  h += `<div class="card"><div class="lab">LO ANOTADO</div>`;
  if (!lista.length) h += `<div class="vacio chico">${E.listo.gastos ? "Todavía no anotaron nada. Tocá un botón de arriba." : "Cargando…"}</div>`;
  lista.forEach((g) => {
    const t = tipoDe(g.t || adivinar(g.n));
    const pend = E.pend.gastos.has(g.id);
    h += `<div class="ren" data-id="${esc(g.id)}">${carita(g.q || "")}<div class="tx">${t[1]} ${esc(g.n)}<small>${esc(diaYMes(g.f))}${g.l > 0 ? ` · ${g.l} L` : ""}${pend ? " · ⏳ esperando señal" : E.sinSenal ? "" : " · ✓ compartido"}</small></div><b>${g.m > 0 ? monto(g.m, g.mo || "ARS") : "no hizo falta"}</b></div>`;
  });
  return h + `</div>`;
}

function pintar() {
  if (!codigo) return pintarSinCodigo();
  if (!yo) return pintarNombre();
  $("#app").innerHTML = cabecera() + cartel() +
    `<div class="tabs"><button class="${pestana === "lista" ? "on" : ""}" data-p="lista">🧳 Lista para salir</button><button class="${pestana === "gastos" ? "on" : ""}" data-p="gastos">🧾 Gastos</button></div>` +
    (pestana === "lista" ? pintarLista() : pintarGastos()) +
    `<div class="pie">Viaje ${esc(mostrar(codigo))} · sos <b>${esc(yo)}</b> · <a href="#" id="cambiarNombre">cambiar</a></div>`;
}

function pintarSinCodigo() {
  $("#app").innerHTML = `<div class="pan"><div class="t">VIAJAR DE A DOS</div><div class="g">Mis vacaciones</div><div class="s">Para entrar, abrí el link que te mandaron por WhatsApp.</div></div>
    <div class="card"><div class="lab">¿TENÉS EL CÓDIGO?</div><input id="cod" placeholder="Ej: K7Q-4M2" autocapitalize="characters" maxlength="8"><button class="fuerte" id="entrarCod">Entrar</button></div>`;
}
function pintarNombre() {
  $("#app").innerHTML = cabecera() + `<div class="card"><div class="lab">¿CÓMO TE LLAMÁS?</div><p class="suave">Así el otro sabe quién tildó o anotó cada cosa.</p><input id="nom" placeholder="Tu nombre" autocapitalize="words" value="${esc(yo)}"><button class="fuerte" id="entrarNom">Listo</button></div>`;
  setTimeout(() => $("#nom") && $("#nom").focus(), 50);
}

/* ---------------- la hojita para anotar un gasto ---------------- */
function hoja(g) {
  const nuevo = !g.id;
  const t = tipoDe(g.t || adivinar(g.n || ""));
  const mons = monedas();
  let mo = g.mo || (t[0] === "nafta" ? "ARS" : mons[1] || "ARS");
  const fondo = document.createElement("div"); fondo.className = "fondo";
  fondo.innerHTML = `<div class="hoja"><div class="htit">${t[1]} ${nuevo ? t[2] : "Lo anotado"}</div>
    <input id="hn" placeholder="${esc(t[2])} (¿dónde?)" value="${esc(g.n && !nuevo ? g.n : "")}">
    <input id="hm" class="grande" inputmode="decimal" placeholder="0" value="${g.m ? esc(String(g.m).replace(".", ",")) : ""}">
    <div class="mons">${mons.map((m) => `<button data-m="${m}" class="${m === mo ? "on" : ""}">${m === "ARS" ? "Pesos" : m === "USD" ? "Dólares" : m}</button>`).join("")}</div>
    ${t[0] === "nafta" ? `<input id="hl" inputmode="decimal" placeholder="Litros (opcional)" value="${g.l > 0 ? esc(String(g.l).replace(".", ",")) : ""}">` : ""}
    <button class="fuerte" id="hg">Guardar</button>
    <div class="hfila">${nuevo ? "" : `<button class="rojo" id="hb">Borrar</button>`}<button class="suave" id="hc">Cancelar</button></div></div>`;
  document.body.appendChild(fondo);
  const cerrar = () => fondo.remove();
  fondo.addEventListener("click", (e) => { if (e.target === fondo) cerrar(); });
  fondo.querySelectorAll(".mons button").forEach((b) => b.addEventListener("click", () => { mo = b.dataset.m; fondo.querySelectorAll(".mons button").forEach((x) => x.classList.toggle("on", x === b)); }));
  fondo.querySelector("#hc").addEventListener("click", cerrar);
  fondo.querySelector("#hb")?.addEventListener("click", () => { if (confirm("¿Borrar este gasto?")) { borrarGasto(g.id); cerrar(); aviso("Borrado"); } });
  fondo.querySelector("#hg").addEventListener("click", () => {
    const m = num(fondo.querySelector("#hm").value);
    if (m <= 0) { fondo.querySelector("#hm").focus(); return; }
    const n = fondo.querySelector("#hn").value.trim() || t[2];
    const l = fondo.querySelector("#hl") ? num(fondo.querySelector("#hl").value) : 0;
    guardarGasto({ ...g, id: g.id || nuevoId(), n, m, mo, t: t[0], l });
    cerrar(); aviso(E.sinSenal ? "✓ Anotado · se manda cuando haya señal" : "✓ Anotado");
  });
  setTimeout(() => fondo.querySelector(nuevo ? "#hm" : "#hn").focus(), 60);
}

/* ---------------- toques ---------------- */
document.addEventListener("click", (e) => {
  const el = (s) => e.target.closest(s);
  let x;
  if ((x = el(".tabs button"))) { pestana = x.dataset.p; localStorage.setItem("pestana", pestana); pintar(); scrollTo(0, 0); }
  else if ((x = el(".it"))) tildar(x.dataset.id);
  else if ((x = el(".gtit"))) { const g = grupos()[+x.dataset.g]; const comp = g.items.length && g.items.every((i) => i.h); abiertos[g.n] = !(abiertos[g.n] ?? !comp); localStorage.setItem("abiertos", JSON.stringify(abiertos)); pintar(); }
  else if ((x = el(".mas"))) { const g = grupos()[+x.dataset.g]; const t = prompt(`Agregar a ${g.n}:`); if (t) agregarItem(g, t); }
  else if ((x = el(".tipo"))) hoja({ t: x.dataset.t });
  else if ((x = el(".ren"))) { const g = E.gastos.get(x.dataset.id); if (g) hoja({ ...g, id: x.dataset.id }); }
  else if (el("#entrarCod")) { const c = normalizar($("#cod").value); if (!c) return aviso("El código tiene 6 letras y números"); location.hash = c; }
  else if (el("#entrarNom")) { const n = $("#nom").value.trim(); if (!n) return; yo = n; localStorage.setItem("yo", yo); anotarme(); pintar(); }
  else if (el("#cambiarNombre")) { e.preventDefault(); pintarNombre(); }
});
document.addEventListener("keydown", (e) => { if (e.key === "Enter" && e.target.id === "nom") $("#entrarNom").click(); if (e.key === "Enter" && e.target.id === "cod") $("#entrarCod").click(); });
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
