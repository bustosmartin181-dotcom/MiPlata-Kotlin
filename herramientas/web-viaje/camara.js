/* 📷 La camarita de la página: lee los precios de una foto, TODO en el teléfono (sin mandar la foto a ningún lado).
   Usa Tesseract.js (licencia Apache 2.0) con sus archivos guardados junto a la página (carpeta ocr/):
   la primera vez se bajan (unos 7 MB) y después quedan guardados, así anda sin señal. Se carga solo cuando se usa. */
import { createWorker } from "tesseract.js";

let trabajador = null;

async function lector(alAvanzar) {
  if (trabajador) return trabajador;
  const base = new URL("ocr/", location.href).href;
  trabajador = await createWorker("eng", 1, {
    workerPath: base + "worker.min.js", corePath: base, langPath: base, gzip: true, workerBlobURL: false,
    logger: (m) => alAvanzar && m.status && alAvanzar(m.status, m.progress || 0),
  });
  await trabajador.setParameters({ tessedit_pageseg_mode: "11" }); // texto suelto (carteles, menús)
  return trabajador;
}

/** Lo que parece un precio: "3.500", "$3.500", "45.000", "12,990". Devuelve el número o 0. */
export function precioDe(t) {
  let s = (t || "").replace(/[Oo]/g, "0").replace(/[^\d.,]/g, "");
  if (!/\d/.test(s)) return 0;
  if (/^\d{1,3}([.,]\d{3})+$/.test(s)) s = s.replace(/[.,]/g, "");      // 3.500 / 45,000 → miles
  else if (/^\d+[.,]\d{1,2}$/.test(s)) s = s.replace(",", ".");          // 3,50 → decimales
  else s = s.replace(/[.,]/g, "");
  const n = parseFloat(s);
  return isFinite(n) && n >= 10 ? n : 0;   // los números sueltos chiquitos (1, 2…) no son precios
}

/** Lee la foto y devuelve los precios con dónde están: [{ n, x, y, w, h }] en píxeles de la imagen. */
export async function leerPrecios(imagen, alAvanzar) {
  const w = await lector(alAvanzar);
  const { data } = await w.recognize(imagen, {}, { blocks: true, text: false });
  const r = [];
  for (const b of data.blocks || []) for (const p of b.paragraphs || []) for (const l of p.lines || []) for (const pal of l.words || []) {
    const n = precioDe(pal.text);
    if (n > 0 && pal.confidence > 30) r.push({ n, x: pal.bbox.x0, y: pal.bbox.y0, w: pal.bbox.x1 - pal.bbox.x0, h: pal.bbox.y1 - pal.bbox.y0, t: pal.text });
  }
  return r;
}

/** Baja y arma el lector sin leer nada (para dejarlo listo con wifi). */
export async function preparar() { await lector(); }
