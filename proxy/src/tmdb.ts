/**
 * What the proxy lets through to TMDB. It is public, so it is not "TMDB with our key":
 * only the endpoints and parameters the app uses, read-only.
 */

const TMDB = "https://api.themoviedb.org/3/";

/** Seconds a response may be reused, by endpoint. Search changes fastest, title pages slowest. */
const ROUTES: Array<{ pattern: RegExp; maxAge: number }> = [
  { pattern: /^trending\/all\/week$/, maxAge: 3600 },
  { pattern: /^movie\/now_playing$/, maxAge: 3600 },
  { pattern: /^(movie|tv)\/popular$/, maxAge: 3600 },
  { pattern: /^discover\/(movie|tv)$/, maxAge: 3600 },
  { pattern: /^search\/multi$/, maxAge: 600 },
  { pattern: /^(movie|tv)\/\d{1,9}$/, maxAge: 6 * 3600 },
  { pattern: /^tv\/\d{1,9}\/season\/\d{1,4}$/, maxAge: 6 * 3600 },
];

const ALLOWED_PARAMS = new Set([
  "language",
  "region",
  "page",
  "query",
  "append_to_response",
  "include_video_language",
  "watch_region",
  "with_watch_providers",
  "with_watch_monetization_types",
  "with_genres",
  "sort_by",
  "vote_count.gte",
]);

const MAX_PARAM_LENGTH = 200;

export type Plan =
  | { ok: true; url: string; maxAge: number }
  | { ok: false; status: number; error: string };

/** Decides whether a request is forwarded, and builds the exact TMDB URL if so. */
export function plan(path: string, params: URLSearchParams, apiKey: string | undefined): Plan {
  if (!apiKey) return { ok: false, status: 500, error: "proxy is missing its TMDB key" };

  const clean = path.replace(/^\/+|\/+$/g, "");
  const route = ROUTES.find((r) => r.pattern.test(clean));
  if (!route) return { ok: false, status: 404, error: "endpoint not offered by this proxy" };

  const upstream = new URL(TMDB + clean);
  // Sorted, so the same request always maps to the same cache entry.
  const names = [...new Set(params.keys())].filter((name) => ALLOWED_PARAMS.has(name)).sort();
  for (const name of names) {
    const value = params.get(name) ?? "";
    if (value.length > MAX_PARAM_LENGTH) return { ok: false, status: 400, error: `parameter too long: ${name}` };
    upstream.searchParams.set(name, value);
  }
  if (clean === "search/multi") {
    if (!upstream.searchParams.get("query")?.trim()) return { ok: false, status: 400, error: "query is required" };
    // Never offered by the app; pinned here so the proxy cannot be used to list adult titles.
    upstream.searchParams.set("include_adult", "false");
  }
  // The caller's own api_key, if it sent one, was dropped above with every other unknown parameter.
  upstream.searchParams.set("api_key", apiKey);
  return { ok: true, url: upstream.toString(), maxAge: route.maxAge };
}

/** Forwards one request. `fetcher` is injectable so tests never touch the network. */
export async function handle(
  request: Request,
  path: string,
  apiKey: string | undefined,
  fetcher: typeof fetch = fetch,
): Promise<Response> {
  if (request.method !== "GET" && request.method !== "HEAD") {
    return json({ error: "read-only" }, 405, { Allow: "GET, HEAD" });
  }
  const params = new URL(request.url).searchParams;
  const decision = plan(path, params, apiKey);
  if (!decision.ok) return json({ error: decision.error }, decision.status);

  let upstream: Response;
  try {
    upstream = await fetcher(decision.url, { headers: { accept: "application/json" } });
  } catch {
    return json({ error: "TMDB did not answer" }, 502);
  }
  // TMDB's own errors (404 for an unknown id, 429 when throttled) pass through with their
  // status, but are never cached: a cached 429 would outlive the throttling.
  const cache = upstream.ok
    ? `public, max-age=${decision.maxAge}, s-maxage=${decision.maxAge}, stale-while-revalidate=86400`
    : "no-store";
  return new Response(upstream.body, {
    status: upstream.status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": cache },
  });
}

function json(body: unknown, status: number, extra: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...extra },
  });
}
