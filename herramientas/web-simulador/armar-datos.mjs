/* Arma docs/simulador/datos.js con los MISMOS datos que usa la app (peajes, contornos de países, pasos, balsas y guía de gastos),
   leyéndolos de los archivos Kotlin. Si cambia una tarifa en la app: node herramientas/web-simulador/armar-datos.mjs */
import { readFileSync, writeFileSync } from "node:fs";
const raiz = new URL("../../", import.meta.url);
const leer = (n) => readFileSync(new URL(`app/src/main/java/com/miplata/kotlin/nucleo/${n}.kt`, raiz), "utf8");
const num = (t) => (t === "null" ? null : Number(t.replace(/_/g, "")));
const cadena = (t) => JSON.parse(`"${t.replace(/\\\$/g, "$")}"`);
const N = "(-?[\\d_.]+|null)";

const plazas = (txt) => [...txt.matchAll(new RegExp(`Plaza\\("([^"]+)", "([^"]+)", ${N}, ${N}, ${N}`, "g"))]
  .map((m) => [m[1], m[2], num(m[3]), num(m[4]), num(m[5])]);
const ar = plazas(leer("PeajesArgentina"));
const chile = leer("PeajesChile");
const cl = plazas(chile.slice(0, chile.indexOf("val PANQUEHUE")));
const panquehue = plazas(chile.slice(chile.indexOf("val PANQUEHUE")))[0];

const ruta = leer("PeajesRuta");
const cuevas = num(ruta.match(/val LAS_CUEVAS = Peaje\("[^"]+", "[^"]+", ([\d_.]+)/)[1]);
const bencina = num(ruta.match(/BENCINA_CL = ([\d_.]+)/)[1]);
const superAr = num(leer("Vacaciones").match(/SUPER_ESTIMADA = ([\d_.]+)/)[1]);

const paises = leer("PaisesRuta");
const pasos = [...paises.matchAll(new RegExp(`Paso\\("([^"]+)", "(\\w\\w)", "(\\w\\w)", ${N}, ${N}\\)`, "g"))].map((m) => [m[1], m[2], m[3], num(m[4]), num(m[5])]);
const balsas = [...leer("Balsas").matchAll(new RegExp(`Conocida\\("([^"]+)", ${N}, ${N}, ${N}, "(\\w+)",\\s*"([^"]+)"`, "g"))]
  .map((m) => [m[1], num(m[2]), num(m[3]), num(m[4]), m[5], m[6]]);

const guia = leer("GuiaGastos");
const nivel = (a, b) => [...guia.slice(guia.indexOf(a), guia.indexOf(b)).matchAll(new RegExp(`Nivel\\("[^"]+", "[^"]+", ${N}, ${N}`, "g"))].map((m) => [num(m[1]), num(m[2])]);
const guiaCl = nivel("val CHILE", "val ARGENTINA"), guiaAr = nivel("val ARGENTINA", "const val FUENTE");

/* los contornos: cada país es una lista de textos partidos en renglones con + */
const cont = leer("ContornosPaises"); const contornos = {};
const partes = cont.slice(cont.indexOf("mapOf(")).split(/^ {8}"([A-Z]{2})" to listOf\(/m);
for (let i = 1; i < partes.length; i += 2)
  contornos[partes[i]] = [...partes[i + 1].matchAll(/"((?:[^"\\]|\\.)*)"(?:\s*\+\s*"((?:[^"\\]|\\.)*)")*/g)]
    .map((m) => [...m[0].matchAll(/"((?:[^"\\]|\\.)*)"/g)].map((x) => cadena(x[1])).join(""));

const ok = ar.length > 40 && cl.length > 40 && panquehue && pasos.length > 20 && balsas.length === 2 && guiaCl.length === 3 && guiaAr.length === 3 && Object.keys(contornos).length === 7;
if (!ok) throw new Error(`Cambió la forma de los archivos Kotlin: ${[ar.length, cl.length, pasos.length, balsas.length, guiaCl.length, guiaAr.length, Object.keys(contornos)]}`);
writeFileSync(new URL("docs/simulador/datos.js", raiz),
  `/* ARCHIVO GENERADO: no tocar a mano. Sale de los datos de la app con herramientas/web-simulador/armar-datos.mjs */\nexport default ${JSON.stringify(
    { ar, cl, panquehue, cuevas, bencina, superAr, pasos, balsas, guiaCl, guiaAr, contornos })};\n`);
console.log(`Listo: ${ar.length} peajes de Argentina, ${cl.length + 1} de Chile, ${pasos.length} pasos, ${Object.keys(contornos).join(" ")}`);
