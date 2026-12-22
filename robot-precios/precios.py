"""🤖 Robot de precios de Viña del Mar y alrededores (paso 2: sacar los precios).
Le pasa a Gemini (sin búsqueda: anda con la clave gratis) el texto juntado en crudo.json
y le pide que saque solo precios claros en pesos chilenos. Después, acá se calcula el del medio
de cada cosa, se descartan los raros y se arma precios-vina.json, que baja Mis vacaciones."""
import json, os, re, statistics, sys, time, urllib.request, datetime

# clave, nombre que se ve, grupo, rango creíble en CLP (lo que queda afuera se descarta)
ITEMS = [
    ("cafe_medialuna", "Café con medialuna o cachito", "afuera", 1500, 12000),
    ("cafe", "Café solo (cafetería)", "afuera", 800, 7000),
    ("menu_dia", "Menú del día (por persona)", "afuera", 4000, 25000),
    ("completo", "Completo", "afuera", 1000, 9000),
    ("empanada", "Empanada de pino", "afuera", 1000, 7000),
    ("helado", "Helado (cono o 2 bochas)", "afuera", 1000, 9000),
    ("plato_restaurante", "Plato en restaurante (por persona)", "afuera", 6000, 45000),
    ("pizza", "Pizza familiar", "afuera", 6000, 35000),
    ("cerveza", "Cerveza o schop en bar", "afuera", 1500, 9000),
    ("pan_kg", "Pan marraqueta 1 kg", "super", 1000, 5000),
    ("leche_l", "Leche 1 litro", "super", 600, 3000),
    ("huevos_12", "Huevos x12", "super", 2000, 8000),
    ("manteca", "Mantequilla 250 g", "super", 1200, 6000),
    ("cafe_tarro", "Café instantáneo 170 g", "super", 2500, 12000),
    ("pollo_kg", "Pollo 1 kg", "super", 2000, 9000),
    ("carne_kg", "Carne molida 1 kg", "super", 4000, 15000),
    ("tomate_kg", "Tomate 1 kg", "super", 500, 4000),
    ("palta_kg", "Palta 1 kg", "super", 1500, 9000),
    ("fideos", "Fideos 400 g", "super", 500, 3000),
    ("bebida_15", "Gaseosa 1,5 L", "super", 900, 4000),
    ("agua_15", "Agua mineral 1,5 L", "super", 500, 2500),
    ("micro", "Pasaje de micro", "transporte", 400, 2000),
    ("alojamiento_noche", "Depto o cabaña por noche (2 personas)", "alojamiento", 20000, 200000),
    ("colectivo", "Colectivo", "transporte", 600, 3500),
]
RANGO = {k: (lo, hi) for k, _, _, lo, hi in ITEMS}
DIAS_MAX = 60
ZONAS = ["Viña del Mar", "Concón", "Valparaíso"]   # Reñaca cuenta como Viña
POR_ZONA = {"afuera", "alojamiento"}   # lo que cambia según dónde te alojes
# Primero los que más contestaron (los otros dan "servidor ocupado" seguido)
MODELOS = ["gemini-3.6-flash", "gemini-3.5-flash-lite", "gemini-flash-lite-latest", "gemini-flash-latest", "gemini-3.8-flash"]
LOTE = 35
GUARDAR_DIAS = 30   # si un día no aparece un precio, se queda el último que se vio (hasta 30 días)


def gemini(clave, texto):
    """Prueba los modelos en orden; si todos están ocupados (503/429), espera y vuelve a probar (3 vueltas).
    Si igual no contesta ninguno, devuelve None y ese lote se saltea (no se corta todo)."""
    cuerpo = {"contents": [{"role": "user", "parts": [{"text": texto}]}],
              "generationConfig": {"temperature": 0.1, "responseMimeType": "application/json", "maxOutputTokens": 8192}}
    for vuelta in range(3):
        for m in MODELOS:
            try:
                req = urllib.request.Request(f"https://generativelanguage.googleapis.com/v1beta/models/{m}:generateContent",
                                             data=json.dumps(cuerpo).encode(),
                                             headers={"Content-Type": "application/json", "x-goog-api-key": clave})
                with urllib.request.urlopen(req, timeout=180) as r:
                    d = json.loads(r.read().decode())
                partes = d["candidates"][0]["content"]["parts"]
                print(f"Gemini contestó con {m}")
                return "".join(p.get("text", "") for p in partes)
            except Exception as e:
                print(f"{m}: {e}")
        print(f"Todos ocupados, espero {30 * (vuelta + 1)} s y pruebo de nuevo")
        time.sleep(30 * (vuelta + 1))
    print("::warning::Gemini no contestó para este lote: se saltea")
    return None


def instrucciones(fuentes):
    lista = "\n".join(f"- {k}: {n}" for k, n, *_ in ITEMS)
    textos = []
    for i, f in enumerate(fuentes):
        t = (f.get("titulo") or "") + "\n" + (f.get("texto") or "") + ("\nLO QUE DICE EN EL VIDEO: " + f["subtitulos"] if f.get("subtitulos") else "")
        textos.append(f"### FUENTE {i} ({f['tipo']}, fecha {f.get('fecha') or 'desconocida'}, buscada en {f.get('zona') or 'Chile'})\n{t.strip()[:3500]}")
    return f"""Sos un extractor de precios. Te paso textos de videos de TikTok y páginas web sobre Viña del Mar y alrededores (Concón, Reñaca, Valparaíso; Chile).
Sacá SOLO precios que aparezcan escritos o dichos de forma clara, en PESOS CHILENOS (CLP), de estas cosas:
{lista}

Reglas:
- Para "transporte", solo precios de Viña del Mar, Concón o Valparaíso.
- Para "alojamiento", solo el precio POR NOCHE de un departamento, cabaña o pieza para 2 personas en Viña del Mar, Reñaca, Concón o Valparaíso (si dice "por semana" o es un hotel de lujo, no lo pongas).
- Para "afuera" y "super" sirven precios de cualquier ciudad de Chile (Viña, Valparaíso, Santiago, etc.), en negocios, cartas, supermercados o ferias.
- Si en una misma fuente hay varios precios de la misma cosa (por ejemplo varias marcas de leche), poné uno por cada uno.
- Si el precio está en pesos argentinos o dólares, NO lo pongas. "lucas" = miles (3 lucas = 3000).
- No inventes ni estimes: si no está claro, no lo pongas. Un precio por mención.
- "cita" = las palabras exactas de donde lo sacaste (máximo 15 palabras).
- "zona" = dónde está ese negocio o alojamiento según el texto: uno de {", ".join(ZONAS)} (Reñaca cuenta como Viña del Mar); si es otra ciudad o no se sabe, "otra".

Respondé SOLO un JSON así: {{"precios": [{{"clave": "menu_dia", "clp": 9500, "fuente": 3, "zona": "Concón", "cita": "menú del día a 9.500"}}]}}

{chr(10).join(textos)}"""


def calcular(por_item, viejos, grupos=None):
    items = []
    for k, nombre, grupo, *_ in ITEMS:
        regs = por_item.get(k)
        if not regs or (grupos is not None and grupo not in grupos): continue
        vals = sorted(r["clp"] for r in regs)
        med = statistics.median(vals)
        # Fuera los que se alejan mucho del del medio (más del doble o menos de la mitad)
        buenos = [r for r in regs if med / 2 <= r["clp"] <= med * 2]
        vals = sorted(r["clp"] for r in buenos)
        precio = int(round(statistics.median(vals) / 10) * 10)
        items.append({"clave": k, "nombre": nombre, "grupo": grupo, "precio": precio, "min": vals[0], "max": vals[-1],
                      "n": len(vals), "antes": viejos.get(k), "visto": datetime.date.today().isoformat(), "fuentes": sorted(buenos, key=lambda r: r["fecha"] or "", reverse=True)[:5]})
    return items


def seguir(hoy, ayer):
    """Suma los de ayer que hoy no aparecieron, si se vieron hace menos de GUARDAR_DIAS."""
    claves = {i["clave"] for i in hoy}
    limite = (datetime.date.today() - datetime.timedelta(days=GUARDAR_DIAS)).isoformat()
    viejos = [i for i in ayer if i.get("clave") not in claves and (i.get("visto") or "") >= limite]
    orden = [k for k, *_ in ITEMS]
    return sorted(hoy + viejos, key=lambda i: orden.index(i["clave"]) if i["clave"] in orden else 99)


def armar(fuentes, sacados, anterior):
    """Devuelve (items generales, zonas, descartados). Los generales son los de siempre (sin alojamiento);
    cada zona lleva solo lo que se vio EN esa zona: nunca se le prestan precios de otra."""
    hoy = datetime.date.today()
    por_item, por_zona, descartados = {}, {z: {} for z in ZONAS}, []
    for p in sacados:
        k, clp, i = p.get("clave"), p.get("clp"), p.get("fuente")
        if k not in RANGO or not isinstance(clp, (int, float)) or not isinstance(i, int) or not (0 <= i < len(fuentes)):
            continue
        f = fuentes[i]
        lo, hi = RANGO[k]
        edad = None
        if f.get("fecha"):
            try: edad = (hoy - datetime.date.fromisoformat(f["fecha"])).days
            except ValueError: pass
        if p.get("zona") == "Reñaca": p["zona"] = "Viña del Mar"
        zona = p.get("zona") if p.get("zona") in ZONAS else (None if p.get("zona") == "otra" else f.get("zona"))
        motivo = "precio raro" if not (lo <= clp <= hi) else ("viejo" if edad is not None and edad > DIAS_MAX else None)
        reg = {"clp": round(clp), "tipo": f["tipo"], "url": f.get("url"), "fecha": f.get("fecha") or None, "cita": (p.get("cita") or "")[:120],
               **({"zona": zona} if zona else {})}
        if motivo: descartados.append({**reg, "clave": k, "motivo": motivo}); continue
        if k != "alojamiento_noche": por_item.setdefault(k, []).append(reg)
        if zona: por_zona[zona].setdefault(k, []).append(reg)
    viejos = {x["clave"]: x["precio"] for x in (anterior or {}).get("items", [])}
    items = seguir([i for i in calcular(por_item, viejos) if i["grupo"] != "alojamiento"], (anterior or {}).get("items", []))
    ayer = {z["nombre"]: z.get("items", []) for z in (anterior or {}).get("zonas", [])}
    viejas = {n: {x["clave"]: x["precio"] for x in its} for n, its in ayer.items()}
    zonas = []
    for z in ZONAS:
        its = seguir(calcular(por_zona[z], viejas.get(z, {}), POR_ZONA), ayer.get(z, []))
        zonas.append({"nombre": z, "items": its, "n": sum(i.get("n", 0) for i in its)})
    return items, zonas, descartados


if __name__ == "__main__":
    clave = os.environ.get("GEMINI_API_KEY", "").strip()
    crudo = json.load(open("crudo.json"))
    fuentes = [f for f in crudo["fuentes"] if (f.get("texto") or f.get("subtitulos"))]
    anterior = json.load(open(sys.argv[1])) if len(sys.argv) > 1 and os.path.exists(sys.argv[1]) else None
    if not clave:
        print("::warning::Falta el secreto GEMINI_API_KEY: se juntó todo pero no se sacaron los precios"); sys.exit(0)
    sacados = []
    for desde in range(0, len(fuentes), LOTE):   # de a LOTE fuentes por pedido
        lote = fuentes[desde:desde + LOTE]
        texto = gemini(clave, instrucciones(lote))
        if texto is None: continue
        try:
            ps = json.loads(re.sub(r"^```(json)?|```$", "", texto.strip())).get("precios", [])
        except Exception as e:
            print(f"Gemini devolvió algo que no es JSON: {e}"); ps = []
        for p in ps:
            if isinstance(p.get("fuente"), int): p["fuente"] += desde
        print(f"  fuentes {desde}-{desde + len(lote) - 1}: {len(ps)} precios")
        sacados += ps
    items, zonas, descartados = armar(fuentes, sacados, anterior)
    salida = {"v": 1, "destino": "Viña del Mar", "moneda": "CLP",
              "actualizado": datetime.datetime.utcnow().strftime("%Y-%m-%dT%H:%M:%SZ"),
              "publicaciones": len({p["url"] for i in items for p in i["fuentes"]}),
              "items": items, "zonas": zonas, "descartados": descartados[:30]}
    if not items:
        print("::warning::No salió ningún precio: no se publica (queda el de ayer)"); sys.exit(0)
    json.dump(salida, open("precios-vina.json", "w"), ensure_ascii=False, indent=1)
    print(f"LISTO: {len(items)} cosas con precio, {len(descartados)} descartados")
    print(f"Gemini encontró {len(sacados)} menciones de precios en total")
    for d in descartados[:15]: print(f"  descartado {d['clave']} ${d['clp']} ({d['motivo']})")
    for i in items: print(f"  {i['nombre']}: ${i['precio']:,} ({i['n']} fuentes)".replace(",", "."))
    for z in zonas:
        print(f"ZONA {z['nombre']}: {len(z['items'])} cosas, {z['n']} precios")
        for i in z["items"]: print(f"    {i['nombre']}: ${i['precio']:,} ({i['n']} fuentes)".replace(",", "."))
