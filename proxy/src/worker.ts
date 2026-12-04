import { handle, plan } from "./tmdb.ts";

interface Env {
  /** Secret: `npx wrangler secret put TMDB_API_KEY`. */
  TMDB_API_KEY?: string;
  /** Per-visitor request budget, declared in wrangler.jsonc. Absent in unit tests. */
  RATE_LIMITER?: { limit(options: { key: string }): Promise<{ success: boolean }> };
}

const PREFIX = "/tmdb/";

export default {
  async fetch(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    const url = new URL(request.url);
    if (!url.pathname.startsWith(PREFIX)) return note("Cinematik TMDB proxy. Endpoints live under /tmdb/.", 404);
    const path = url.pathname.slice(PREFIX.length);

    // The service is public. A budget per address keeps one visitor from spending the
    // TMDB quota everyone shares; Cloudflare always sets this header on real traffic.
    const visitor = request.headers.get("cf-connecting-ip") ?? "unknown";
    if (env.RATE_LIMITER && !(await env.RATE_LIMITER.limit({ key: visitor })).success) {
      return note("Too many requests. Try again in a minute.", 429, { "retry-after": "60" });
    }

    // Workers run in front of Cloudflare's cache, so nothing is cached unless we do it.
    // The key is the normalised TMDB request without the secret, so equivalent requests
    // share an entry and the key never contains the API key.
    const decision = request.method === "GET" ? plan(path, url.searchParams, env.TMDB_API_KEY) : null;
    const cacheKey = decision?.ok ? new Request(cacheUrl(decision.url)) : null;
    if (cacheKey) {
      const hit = await caches.default.match(cacheKey);
      if (hit) return withHeader(hit, "x-cache", "HIT");
    }

    const response = await handle(request, path, env.TMDB_API_KEY);
    if (cacheKey && response.ok) ctx.waitUntil(caches.default.put(cacheKey, response.clone()));
    return withHeader(response, "x-cache", "MISS");
  },
};

function cacheUrl(upstream: string): string {
  const url = new URL(upstream);
  url.searchParams.delete("api_key");
  return `https://cache.cinematik.internal/${url.pathname}${url.search}`;
}

function withHeader(response: Response, name: string, value: string): Response {
  const copy = new Response(response.body, response);
  copy.headers.set(name, value);
  return copy;
}

function note(message: string, status: number, extra: Record<string, string> = {}): Response {
  return new Response(JSON.stringify({ error: message }), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...extra },
  });
}
