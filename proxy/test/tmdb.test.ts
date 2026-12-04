import assert from "node:assert/strict";
import { test } from "node:test";
import { handle, plan } from "../src/tmdb.ts";

const KEY = "server-key";
const q = (s: string) => new URLSearchParams(s);

test("forwards an endpoint the app uses, with the server's key", () => {
  const p = plan("movie/1366", q("language=es-AR&append_to_response=credits,watch/providers,videos"), KEY);
  assert.ok(p.ok);
  const url = new URL(p.url);
  assert.equal(url.origin + url.pathname, "https://api.themoviedb.org/3/movie/1366");
  assert.equal(url.searchParams.get("api_key"), KEY);
  assert.equal(url.searchParams.get("append_to_response"), "credits,watch/providers,videos");
});

test("covers every endpoint the Android app calls", () => {
  for (const path of [
    "trending/all/week", "movie/popular", "tv/popular", "movie/now_playing", "discover/movie",
    "discover/tv", "movie/1366", "tv/100088", "tv/100088/season/1",
  ]) {
    assert.ok(plan(path, q(""), KEY).ok, path);
  }
  assert.ok(plan("search/multi", q("query=rocky"), KEY).ok);
});

test("refuses everything else TMDB offers", () => {
  for (const path of [
    "account", "authentication/token/new", "movie/1366/rating", "person/31", "configuration",
    "movie/1366/../../account", "tv/1/season/1/episode/1", "", "movie/abc", "list/1",
  ]) {
    const p = plan(path, q(""), KEY);
    assert.equal(p.ok, false, path);
    if (!p.ok) assert.equal(p.status, 404, path);
  }
});

test("a caller cannot inject its own key or unknown parameters", () => {
  const p = plan("discover/movie", q("api_key=theirs&session_id=x&with_genres=18&api_key=again"), KEY);
  assert.ok(p.ok);
  const url = new URL(p.url);
  assert.deepEqual(url.searchParams.getAll("api_key"), [KEY]);
  assert.equal(url.searchParams.has("session_id"), false);
  assert.equal(url.searchParams.get("with_genres"), "18");
});

test("search needs a query and never includes adult titles", () => {
  assert.equal(plan("search/multi", q(""), KEY).ok, false);
  assert.equal(plan("search/multi", q("query=%20"), KEY).ok, false);
  const p = plan("search/multi", q("query=rocky&include_adult=true"), KEY);
  assert.ok(p.ok);
  assert.equal(new URL(p.url).searchParams.get("include_adult"), "false");
});

test("the same request maps to one cache entry whatever the parameter order", () => {
  const a = plan("discover/tv", q("with_genres=18&watch_region=AR&sort_by=popularity.desc"), KEY);
  const b = plan("discover/tv", q("sort_by=popularity.desc&watch_region=AR&with_genres=18"), KEY);
  assert.ok(a.ok && b.ok);
  assert.equal(a.url, b.url);
});

test("oversized parameters and a missing server key are errors, not upstream calls", () => {
  const long = plan("search/multi", q("query=" + "a".repeat(300)), KEY);
  assert.equal(long.ok, false);
  const noKey = plan("movie/1", q(""), undefined);
  assert.equal(noKey.ok, false);
  if (!noKey.ok) assert.equal(noKey.status, 500);
});

test("only reads are allowed", async () => {
  let called = false;
  const fetcher = (async () => { called = true; return new Response("{}"); }) as typeof fetch;
  const res = await handle(new Request("https://p.example/tmdb/movie/1", { method: "POST" }), "movie/1", KEY, fetcher);
  assert.equal(res.status, 405);
  assert.equal(called, false);
});

test("good answers are cacheable, TMDB errors pass through uncached, and the key never leaks", async () => {
  const seen: string[] = [];
  const ok = (async (url: string) => { seen.push(url); return new Response('{"id":1}', { status: 200 }); }) as unknown as typeof fetch;
  const good = await handle(new Request("https://p.example/api/tmdb?path=movie/1&language=es-AR"), "movie/1", KEY, ok);
  assert.equal(good.status, 200);
  assert.match(good.headers.get("cache-control") ?? "", /s-maxage=21600/);
  assert.equal(await good.text(), '{"id":1}');
  assert.equal(new URL(seen[0]).searchParams.has("path"), false);
  assert.equal(JSON.stringify([...good.headers]).includes(KEY), false);

  const throttled = (async () => new Response('{"status_code":25}', { status: 429 })) as unknown as typeof fetch;
  const bad = await handle(new Request("https://p.example/api/tmdb?path=movie/1"), "movie/1", KEY, throttled);
  assert.equal(bad.status, 429);
  assert.equal(bad.headers.get("cache-control"), "no-store");

  const down = (async () => { throw new Error("offline " + KEY); }) as unknown as typeof fetch;
  const gone = await handle(new Request("https://p.example/api/tmdb?path=movie/1"), "movie/1", KEY, down);
  assert.equal(gone.status, 502);
  assert.equal((await gone.text()).includes(KEY), false);
});
