# Proxy de TMDB para Cinematik

Servicio mínimo que se pone entre la app y la API de TMDB para que la clave de TMDB viva en el servidor y no dentro del instalable.

No es "TMDB con nuestra clave": solo deja pasar, en modo lectura, los endpoints y parámetros que usa la app. Todo lo demás responde 404.

| Ruta | Para qué la usa la app | Caché |
|---|---|---|
| `trending/all/week`, `movie/now_playing`, `movie/popular`, `tv/popular` | Filas del inicio | 1 h |
| `discover/movie`, `discover/tv` | Filas por plataforma y géneros | 1 h |
| `search/multi` | Búsqueda | 10 min |
| `movie/{id}`, `tv/{id}`, `tv/{id}/season/{n}` | Fichas y temporadas | 6 h |

Además: descarta cualquier `api_key` que mande quien llama, ignora parámetros desconocidos, fuerza `include_adult=false` en la búsqueda y no guarda en caché los errores de TMDB.

## Probar en local

Requiere Node.js 24 o superior.

```bash
npm install
npm test                              # lógica de la lista blanca, sin red
echo "TMDB_API_KEY=tu_clave" > .dev.vars   # git lo ignora
npm run dev                           # http://localhost:8787/tmdb/
curl -i "http://localhost:8787/tmdb/movie/1366?language=es-AR"
```

La cabecera `x-cache` de la respuesta dice si salió de la caché (`HIT`) o de TMDB (`MISS`).

## Desplegar en Cloudflare Workers

Desde esta carpeta:

```bash
npx wrangler login
npx wrangler deploy
npx wrangler secret put TMDB_API_KEY   # pegar la clave cuando la pida
```

`wrangler deploy` imprime la URL pública, del tipo `https://cinematik-proxy.TU-SUBDOMINIO.workers.dev`. Esa URL más `/tmdb/` es la que usa la app. En el `local.properties` del proyecto Android:

```properties
tmdb.proxyUrl=https://cinematik-proxy.TU-SUBDOMINIO.workers.dev/tmdb/
```

Con `tmdb.proxyUrl` definido, la compilación no incluye `tmdb.apiKey` en el instalable aunque esté en el archivo.

## Cómo está armado

- `src/tmdb.ts`: qué se deja pasar y cómo se arma el pedido a TMDB. No depende de Cloudflare y es lo que cubren las pruebas.
- `src/worker.ts`: la entrada del Worker. Suma la caché en el borde y el límite por visitante.
- `wrangler.jsonc`: configuración, con un límite de 240 pedidos por minuto por dirección IP. Abrir el inicio de la app cuesta 16.

## Lo que este proxy no resuelve

- **Es público.** Cualquiera que conozca la URL puede pedir esos endpoints. La lista blanca, la caché y el límite por visitante acotan el abuso, pero no lo impiden: quien quiera puede usarlo para leer esos mismos datos de TMDB.
- **El límite es por ubicación de Cloudflare y aproximado**, no un contador global exacto.
- **Wikidata sigue consultándose directo desde la app**, sin pasar por acá.
