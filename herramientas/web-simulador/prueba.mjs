/* Pruebas de las cuentas del simulador: node --test herramientas/web-simulador/prueba.mjs */
import test from "node:test"; import assert from "node:assert/strict";
import * as C from "../../docs/simulador/calc.js";
const cot = { oficial: 1655, porDolar: { USD: 1, CLP: 1000, BRL: 5.7 }, fecha: "2026-12-23" };
const MZA = { n: "Mendoza", cc: "AR", la: -32.89, lo: -68.845 }, VINA = { n: "Viña del Mar", cc: "CL", la: -33.0245, lo: -71.5518 };
/* los mismos caminos de ViajeLargoTest.kt */
const rioGrande = [[-33.08, -68.93], [-34.62, -68.33], [-37.38, -68], [-38.95, -68.06], [-40.73, -65], [-42.77, -65.1], [-43.25, -65.31], [-45.86, -67.48], [-46.79, -67.96], [-49.31, -67.73], [-49.99, -68.91], [-51.62, -69.22], [-52.02, -69.42], [-52.17, -69.52], [-52.38, -69.5], [-52.455, -69.545], [-52.497, -69.545], [-52.7, -69.3], [-53.1, -68.95], [-53.3, -68.7], [-53.32, -68.45], [-53.79, -67.71]];
const vina = [[-33.08, -68.93], [-32.59, -69.35], [-32.82, -69.92], [-32.823, -70.07], [-32.83, -70.6], [-32.84, -70.95], [-33.02, -71.55]];
const sim = (x) => ({ destino: VINA, desde: MZA, fecha: "", noches: 5, personas: 2, medio: "auto", nivel: 1, fondo: 0, tarjeta: false, kml: 10, litro: 2000, over: {}, imprevistos: 0, ...x });
const parte = (r, id) => r.partes.find((p) => p.id === id);

test("país de un punto, igual que la app", () => {
  for (const [la, lo, p] of [[-32.89, -68.84, "AR"], [-33.04, -71.4, "CL"], [-53.79, -67.75, "AR"], [-52.9, -69.1, "CL"], [-34.4, -56.4, "UY"], [-27.6, -48.8, "BR"], [-25.4, -57.2, "PY"], [-19, -65.3, "BO"], [-40, -50, null]]) assert.equal(C.paisDe(la, lo), p);
});
test("países y pasos del camino, igual que la app", () => {
  const r = C.paisesDelCamino(rioGrande, 3060);
  assert.deepEqual(r.tramos.map((t) => t.p), ["AR", "CL", "AR"]); assert.deepEqual(r.pasos, ["Integración Austral", "San Sebastián"]);
  assert.ok(r.tramos[1].km > 120 && r.tramos[1].km < 260); assert.ok(Math.abs(r.tramos.reduce((a, t) => a + t.km, 0) - 3060) <= 3);
  assert.deepEqual(C.paisesDelCamino(vina, 400).pasos, ["Cristo Redentor"]);
});
test("la balsa de Magallanes aparece y suma ida y vuelta", () => {
  const b = C.balsasDelCamino(rioGrande); assert.equal(b.length, 1);
  const r = C.calcular(sim({ ruta: { km: 100, horas: 2, tramos: [{ p: "AR", km: 100 }], pasos: [], peajes: [], balsas: b, dibujo: [] } }), cot);
  assert.equal(parte(r, "balsas").total, Math.round(26000 * 2 * 1.655));
});
test("peajes: Guardia Vieja solo a la vuelta, Las Cuevas solo a la ida", () => {
  const p = C.peajesDelCamino([[-32.823, -70.07], [-32.900609, -70.248963], [-32.83, -70.6], [-32.843769, -70.989096], [-32.934939, -71.2883], [-33.02, -71.55]]);
  assert.deepEqual(p.map((x) => x.n), ["Las Cuevas (Cristo Redentor)", "Guardia Vieja", "Panquehue", "Las Vegas", "Quillota"]);
  assert.deepEqual(p.slice(0, 2).map((x) => [x.ida, x.vuelta]), [[true, false], [false, true]]);
  const r = C.calcular(sim({ ruta: { km: 400, horas: 6, tramos: [{ p: "AR", km: 200 }, { p: "CL", km: 200 }], pasos: [], peajes: p, balsas: [], dibujo: [] } }), cot);
  assert.equal(parte(r, "peajes").total, Math.round(1900 + 1.655 * (3300 + 2 * (2300 + 2900 + 5350))));
  assert.equal(parte(r, "nafta").total, Math.round(40 * 2000 + 40 * 1486 * 1.655));
  assert.equal(r.total, r.partes.reduce((a, x) => a + x.total, 0));
});
test("la comida cuenta los días de ruta y lo cargado a mano manda", () => {
  const ruta = { km: 1500, horas: 18, tramos: [{ p: "AR", km: 1500 }], pasos: [], peajes: [], balsas: [], dibujo: [] };
  const r = C.calcular(sim({ destino: { n: "x", cc: "AR", la: -38, lo: -57.5 }, ruta }), cot);
  assert.equal(r.diasManejo, 3); assert.equal(r.nochesPaso, 4); assert.equal(parte(r, "comida").total, 65000 * 9); assert.equal(parte(r, "salidas").total, 25000 * 5);
  const m = C.calcular(sim({ destino: { n: "x", cc: "AR", la: -38, lo: -57.5 }, ruta, over: { aloj: { m: 50000, mon: "ARS" } } }), cot);
  assert.equal(parte(m, "aloj").total, 250000);
});
test("avión, tarjeta y monedas", () => {
  const RIO = { n: "Río", cc: "BR", la: -22.968, lo: -43.187 }, a = C.calcular(sim({ destino: RIO, medio: "avion", personas: 3 }), cot), t = C.calcular(sim({ destino: RIO, medio: "avion", personas: 3, tarjeta: true }), cot);
  assert.ok(Math.abs(t.total / a.total - 1.3) < 0.001); assert.equal(parte(a, "pasaje").total, C.vueloUsd(a.kmVuelo) * 3 * 1655);
  const real = C.calcular(sim({ destino: RIO, medio: "avion", over: { aloj: { m: 570, mon: "BRL" } } }), cot); assert.equal(parte(real, "aloj").total, Math.round(570 * 1655 / 5.7) * 5);
  let antes = 0; for (let k = 0; k < 20000; k += 500) { assert.ok(C.vueloUsd(k) >= antes); antes = C.vueloUsd(k); }
});
test("lee la respuesta del mapa y avisa cuando no hay camino", () => {
  assert.equal(C.leerRuta({ code: "NoRoute" }), null);
  const r = C.leerRuta({ code: "Ok", routes: [{ distance: 120400, duration: 5400, geometry: "_p~iF~ps|U_ulLnnqC_mqNvxq`@", legs: [{ steps: [{ mode: "ferry", name: "Balsa X", maneuver: { location: [-72.6, -42.56] } }] }] }] });
  assert.equal(r.km, 120); assert.equal(r.horas, 1.5); assert.deepEqual(r.dibujo[0], [38.5, -120.2]); assert.equal(r.balsas[0].m, null);
});
test("números escritos a la argentina y cuánto juntar", () => {
  assert.equal(C.aNumero("1.250.000"), 1250000); assert.equal(C.aNumero("85,5"), 85.5); assert.equal(C.aNumero("12.5"), 12.5); assert.equal(C.aNumero(""), 0);
  assert.equal(C.plata(1234567), "$1.234.567"); assert.equal(C.plata(-500), "−$500");
  const h = new Date(2026, 11, 26); assert.equal(C.cuantoJuntar("2026-12-20", 100, h), null); assert.equal(C.cuantoJuntar("2027-01-09", 100, h).cada, "por semana"); assert.equal(C.cuantoJuntar("2027-06-26", 600, h).monto, 100);
});
