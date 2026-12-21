"""🤖 Robot de precios de Viña del Mar (paso 1: juntar).
Busca en TikTok (con el tiktok-scraper que corre en localhost:8000) y en la web (Tavily, sin clave)
lo que la gente publicó este mes sobre precios en Viña. Guarda todo en crudo.json.
No necesita ninguna clave."""
import json, os, re, sys, time, urllib.error, urllib.request, urllib.parse, datetime

TIKTOK = "http://localhost:8000"
BUSQUEDAS_TIKTOK = [
    "precios viña del mar", "cuanto cuesta comer en viña del mar", "desayuno viña del mar precio",
    "menu del dia viña del mar", "supermercado chile precios argentinos", "completos viña del mar",
    "viña del mar argentinos precios 2026", "helado viña del mar precio", "almuerzo barato viña del mar",
]
BUSQUEDAS_WEB = [
    "precios Viña del Mar comida menú del día", "cuánto cuesta un completo en Viña del Mar",
    "precio café Viña del Mar cafetería", "carta con precios restaurante Viña del Mar",
    "menú ejecutivo precio Viña del Mar", "precio empanada de pino Viña del Mar", "helado precio Viña del Mar",
    "precio pasaje micro Viña del Mar", "precio colectivo Viña del Mar", "argentinos en Viña del Mar precios comida",
    "pan marraqueta precio kilo supermercado", "precio leche entera 1 litro supermercado Chile",
    "precio huevos 12 unidades supermercado Chile", "precio pechuga pollo kilo supermercado Chile",
    "precio carne molida kilo supermercado Chile", "precio palta hass kilo Chile", "precio tomate kilo feria Chile",
    "precio Coca-Cola 1,5 litros supermercado Chile", "precio fideos 400 g Chile", "precio café instantáneo Nescafé 170 g Chile",
    "precio mantequilla 250 g Chile", "precio agua mineral 1,5 litros Chile",
]
RE_PRECIO = re.compile(r"\$\s?\d|\d{1,3}\.\d{3}|\bluca|\bclp\b", re.I)


def con_precios(texto, maximo=4000):
    """De una página larga, solo los renglones donde aparece un precio (y su vecino), para no pasarle basura a Gemini."""
    renglones = [r.strip() for r in re.split(r"[\n|]+", texto or "") if r.strip()]
    elegidos = []
    for i, r in enumerate(renglones):
        if RE_PRECIO.search(r):
            elegidos += renglones[max(0, i - 1):i + 1]
    salida, total = [], 0
    for r in dict.fromkeys(elegidos):
        if total + len(r) > maximo: break
        salida.append(r[:300]); total += len(r[:300])
    return "\n".join(salida)
MAX_TRANSCRIPCIONES = 30
# La búsqueda de TikTok bloquea a GitHub; los hashtags andan por otro camino
HASHTAGS = ["viñadelmar", "vinadelmar", "preciosenchile", "chileprecios", "argentinosenchile", "valparaiso",
            "supermercadochile", "comidachilena", "reñaca", "viñadelmarchile"]
PALABRAS_PRECIO = ("precio", "$", "luca", "cuesta", "cuánto", "cuanto", "barato", "caro", "gast", "pesos", "súper", "super", "menú", "menu")
# Con clave gratis de Tavily (1.000 búsquedas por mes, sin tarjeta) si está el secreto; si no, sin clave (se traba seguido)
TAVILY = ({"Authorization": "Bearer " + os.environ["TAVILY_API_KEY"].strip()} if os.environ.get("TAVILY_API_KEY", "").strip()
          else {"X-Tavily-Access-Mode": "keyless"})


def pedir(url, datos=None, headers=None, timeout=60):
    try:
        return _pedir(url, datos, headers, timeout)
    except urllib.error.HTTPError as e:
        raise RuntimeError(f"HTTP {e.code}: {e.read().decode(errors='replace')[:400]}")


def _pedir(url, datos, headers, timeout):
    req = urllib.request.Request(url, data=json.dumps(datos).encode() if datos is not None else None,
                                 headers={"Content-Type": "application/json", **(headers or {})})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return json.loads(r.read().decode())


def tiktok():
    videos, errores = {}, []
    for q in BUSQUEDAS_TIKTOK:
        try:
            r = pedir(f"{TIKTOK}/search/videos?" + urllib.parse.urlencode({"query": q, "published": "3months"}), timeout=90)
            for v in r.get("videos", []):
                if v.get("id") and v["id"] not in videos:
                    videos[v["id"]] = {"tipo": "tiktok", "url": v.get("link"), "fecha": (v.get("created_at") or "")[:10],
                                       "texto": v.get("description") or "", "vistas": (v.get("stats") or {}).get("play_count"),
                                       "busqueda": q}
            print(f"TikTok '{q}': {len(r.get('videos', []))} videos")
        except Exception as e:
            errores.append(f"TikTok '{q}': {e}"); print(errores[-1])
        time.sleep(2)
    limite = (datetime.date.today() - datetime.timedelta(days=120)).isoformat()
    for h in HASHTAGS:
        cursor, n = None, 0
        for _ in range(3):   # hasta 3 páginas por hashtag
            try:
                r = pedir(f"{TIKTOK}/hashtags/videos?" + urllib.parse.urlencode({"hashtag": h, **({"cursor": cursor} if cursor else {})}), timeout=90)
            except Exception as e:
                errores.append(f"TikTok #{h}: {e}"); print(errores[-1]); break
            for v in r.get("videos", []):
                desc = (v.get("description") or "").lower()
                fecha = (v.get("created_at") or "")[:10]
                if not v.get("id") or v["id"] in videos or fecha < limite or not any(p in desc for p in PALABRAS_PRECIO):
                    continue
                videos[v["id"]] = {"tipo": "tiktok", "url": v.get("link"), "fecha": fecha, "texto": v.get("description") or "",
                                   "vistas": (v.get("stats") or {}).get("play_count"), "busqueda": "#" + h}
                n += 1
            cursor = r.get("next_cursor")
            if not cursor: break
            time.sleep(2)
        print(f"TikTok #{h}: {n} videos con precios")
    # Subtítulos de los más vistos (ahí suele estar el precio que dicen en voz alta)
    for v in sorted(videos.values(), key=lambda x: -(x["vistas"] or 0))[:MAX_TRANSCRIPCIONES]:
        vid = v["url"].rstrip("/").split("/")[-1]
        try:
            t = pedir(f"{TIKTOK}/videos/transcript?" + urllib.parse.urlencode({"video": vid}), timeout=90)
            v["subtitulos"] = (t.get("text") or "")[:3000]
        except Exception as e:
            v["subtitulos"] = ""
        time.sleep(1)
    return list(videos.values()), errores


def web():
    res, errores, vistos = [], [], set()
    for q in BUSQUEDAS_WEB:
        try:
            r = pedir("https://api.tavily.com/search", {"query": q, "max_results": 8, "time_range": "month", "country": "chile", "include_raw_content": "text"},
                      headers=TAVILY)
            for x in r.get("results", []):
                if x.get("url") in vistos: continue
                vistos.add(x.get("url"))
                res.append({"tipo": "web", "url": x.get("url"), "titulo": x.get("title"),
                            "fecha": (x.get("published_date") or "")[:10], "texto": ((x.get("content") or "")[:800] + "\n" + con_precios(x.get("raw_content"))).strip(), "busqueda": q})
            print(f"Web '{q}': {len(r.get('results', []))} resultados")
        except Exception as e:
            errores.append(f"Web '{q}': {e}"); print(errores[-1])
        time.sleep(2)
    return res, errores


if __name__ == "__main__":
    tt, e1 = tiktok() if "--sin-tiktok" not in sys.argv else ([], ["TikTok apagado"])
    wb, e2 = web()
    salida = {"juntado": datetime.datetime.utcnow().strftime("%Y-%m-%dT%H:%M:%SZ"), "fuentes": tt + wb, "errores": e1 + e2}
    json.dump(salida, open("crudo.json", "w"), ensure_ascii=False, indent=1)
    con_sub = sum(1 for x in tt if x.get("subtitulos"))
    print(f"\nRESUMEN: {len(tt)} videos de TikTok ({con_sub} con subtítulos), {len(wb)} páginas web, {len(e1 + e2)} errores")
