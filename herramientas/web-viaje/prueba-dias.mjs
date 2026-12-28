/* Pruebas de la cuenta día por día de la página: node --test prueba-dias.mjs. Los mismos casos que DiaPorDiaTest.kt. */
import test from "node:test";
import assert from "node:assert/strict";
import { calcular, enAuto, paraElPlan, playas, sellos } from "./dias.js";

const dpd = { com: 30000, comL: [], margen: 1.35, dias: [
  { f: "2028-02-07", t: "Llegar", come: true, p: 0, l: [] }, { f: "2028-02-08", t: "Playa", come: true, p: 20000, l: [{ i: "🎡", n: "Rueda", m: 20000, s: "" }] }, { f: "2028-02-09", t: "Volver", come: false, p: 0, l: [] }] };
const paradas = [{ id: "salida", t: "nafta", ti: "Salir", m: 9000, mo: "ARS", tm: true }, { id: "pi0", t: "peaje", ti: "Peaje", m: 10000, mo: "CLP", v: false }, { id: "alla", t: "nafta", ti: "Bencina", m: 21000, mo: "CLP", v: true }];
const pg = (usd, loc = 0) => ({ mon: "CLP", usd, loc, r: 1000, aloj: 0 });

test("antes de salir resta día por día", () => {
  const p = calcular(dpd, pg(200), paradas, [], "2028-02-01");
  assert.deepEqual(p.dias.map((d) => d.queda), [200000 - 14000 - 30000, 106000, 81000]);
  assert.equal(p.cambioMinimo, 600); assert.ok(p.alcanza); assert.ok(p.sobraA(600) >= 0 && p.sobraA(590) < 0);
});
test("los días que pasaron cuentan lo anotado, y la parada pagada antes no se repite", () => {
  const g = paraElPlan([{ m: 50, mo: "USD", f: "2028-02-07" }, { m: 21000, mo: "CLP", f: "2028-02-07", pa: "alla" }]);
  const p = calcular(dpd, pg(150, -21000), paradas, g, "2028-02-08");
  assert.equal(p.arranca, 200000); assert.equal(p.dias[0].queda, 129000); assert.equal(p.sobra, 79000);
});
test("el día de playa se elige en micro o en auto", () => {
  const con = { ...dpd, dias: dpd.dias.map((d, i) => (i === 1 ? { ...d, p: 5000, l: [{ i: "🌅", n: "Playa Reñaca", m: 0, s: "", h: "15:15" }, { i: "🚌", n: "Para moverse", m: 5000, s: "" }], a: [{ i: "⛽", n: "Bencina", m: 4000, s: "" }, { i: "🅿️", n: "Estacionar", m: 8000, s: "" }] } : d)) };
  const m = calcular(con, pg(200), paradas, [], "2028-02-01"), a = calcular(con, pg(200), paradas, [], "2028-02-01", new Set([enAuto("2028-02-08")]));
  assert.equal(m.sobra - a.sobra, 7000); assert.deepEqual(playas(a.dias[1]).map((x) => x.h), ["15:15"]);
  assert.deepEqual(a.dias[1].moverse, { enAuto: true, micro: 5000, auto: 12000 }); assert.equal(a.dias[0].moverse, null);
});
test("lo de la tarjeta de Mariela no saca plata", () => {
  const p = calcular(dpd, pg(200), paradas, paraElPlan([{ m: 90000, mo: "CLP", f: "2028-02-07", tm: true }]), "2028-02-07");
  assert.equal(p.dias[0].real, 0);
});
test("los sellos salen de lo que está hecho", () => {
  const s = sellos({ aloj: 1, alojPag: true, paradas }, [{ t: "SOAPEX", h: true }, { t: "Matafuegos" }], new Set(["salida"]));
  assert.deepEqual(s.map((x) => [x.clave, x.falta]), [["aloj", false], ["soapex", false], ["matafuego", true], ["tanque", false]]);
});
test("lo que no gastaron un día se reparte, y lo de todos los días queda para cada día", () => {
  const con = { ...dpd, comL: [{ i: "🍝", n: "Fideos", m: 5000, s: "" }, { i: "☕", n: "Café", m: 1000, s: "" }] }, ext = (p) => p.dias.map((d) => d.cosas.filter((c) => c.tipo === "ext").map((c) => c.m));
  const p = calcular(con, pg(200), paradas, [], "2028-02-07", new Set(["2028-02-07|com|Fideos", "2028-02-07|ida|Peaje", "repartir"]));
  assert.deepEqual(ext(p), [[], [5000], []]); assert.equal(p.sobra, 81000); assert.equal(p.dias[0].cosas[0].m, 14000);
  assert.deepEqual(ext(calcular(con, pg(200), paradas, [], "2028-02-01", new Set(["todos|com|Café", "repartir"]))), [[1000], [1000], []]);
  const imp = calcular(con, pg(200), paradas, [], "2028-02-01", new Set(["todos|com|Café"])); assert.equal(imp.sobra, 83000); assert.equal(imp.ahorro, 2000);
});
