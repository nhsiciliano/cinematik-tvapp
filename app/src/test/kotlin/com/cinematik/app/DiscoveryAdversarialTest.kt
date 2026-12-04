package com.cinematik.app

import com.cinematik.app.data.GenreCatalog
import com.cinematik.app.data.Http
import com.cinematik.app.data.MediaSummary
import com.cinematik.app.data.MediaType
import com.cinematik.app.data.TmdbRepository
import com.cinematik.app.data.interleave
import com.cinematik.app.providers.ProviderCatalog
import com.cinematik.app.ui.HomeRow
import com.cinematik.app.ui.HomeViewModel
import com.cinematik.app.ui.Loadable
import com.cinematik.app.ui.SearchViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.Collections
import kotlin.random.Random

/**
 * Adversarial cases for the platform rows on the home screen and the genre browser:
 * `interleave`, the catalogues, the TMDB parameters and both view models against a fake
 * TMDB (an OkHttp interceptor, so the real Ktor client and JSON parsing are exercised).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DiscoveryAdversarialTest {

    // ---- fake TMDB ------------------------------------------------------------------

    private class Reply(val code: Int = 200, val body: String = "", val delayMs: Long = 0, val fail: Boolean = false)

    private val seen: MutableList<HttpUrl> = Collections.synchronizedList(mutableListOf())

    private fun page(ids: IntRange) = """{"results":[${ids.joinToString(",") { """{"id":$it,"title":"t$it"}""" }}]}"""

    private fun repository(answer: (HttpUrl) -> Reply): TmdbRepository {
        val fake = Interceptor { chain ->
            val url = chain.request().url
            seen += url
            val reply = answer(url)
            if (reply.delayMs > 0) Thread.sleep(reply.delayMs)
            if (reply.fail) throw IOException("network down")
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(reply.code)
                .message("x")
                .header("Content-Type", "application/json")
                .body(reply.body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        return TmdbRepository("fake-key", Http.client(OkHttpClient.Builder().addInterceptor(fake).build()))
    }

    private fun <T> awaitValue(timeoutMs: Long = 5000, read: () -> T, done: (T) -> Boolean): T {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val value = read()
            if (done(value)) return value
            Thread.sleep(10)
        }
        return read()
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    // ---- interleave -----------------------------------------------------------------

    private fun item(id: Int, type: String) = MediaSummary(id = id, mediaType = type)

    @Test
    fun interleaveNeverYieldsDuplicateLazyKeysAndKeepsEachRanking() {
        val random = Random(20261204)
        repeat(500) {
            val lists = List(random.nextInt(0, 4)) { index ->
                val type = if (index % 2 == 0) "movie" else "tv"
                // Small id range on purpose: duplicates inside a list and ids shared across kinds.
                List(random.nextInt(0, 30)) { item(random.nextInt(1, 12), type) }
            }
            val limit = random.nextInt(0, 25)
            val merged = interleave(lists, limit)
            val keys = merged.map { "${it.mediaType}-${it.id}" }
            assertEquals("duplicate key in $keys", keys.size, keys.toSet().size)
            val distinct = lists.flatten().map { "${it.mediaType}-${it.id}" }.toSet().size
            assertEquals(minOf(limit, distinct), merged.size)
            // Each kind keeps the order of first appearance in its own list.
            lists.forEach { list ->
                val expected = list.map { it.id to it.mediaType }.distinct()
                val got = merged.filter { m -> list.any { it.mediaType == m.mediaType } }.map { it.id to it.mediaType }
                if (lists.count { other -> other.firstOrNull()?.mediaType == list.firstOrNull()?.mediaType } == 1) {
                    assertEquals(expected.take(got.size), got)
                }
            }
        }
    }

    @Test
    fun interleaveWithOneShortListDoesNotStarveTheOther() {
        val movies = (1..2).map { item(it, "movie") }
        val series = (1..20).map { item(it, "tv") }
        val merged = interleave(listOf(movies, series), 20)
        assertEquals(20, merged.size)
        assertEquals(listOf("movie", "tv", "movie", "tv", "tv"), merged.take(5).map { it.mediaType })
    }

    // ---- catalogues -----------------------------------------------------------------

    @Test
    fun featuredPlatformsAreDistinctSoRowKeysCannotCollide() {
        val featured = ProviderCatalog.featured
        assertEquals(6, featured.size)
        assertEquals(featured.size, featured.map { it.second }.toSet().size)
        // HomeScreen keys its LazyColumn by the row title.
        assertEquals(featured.size, featured.map { "Popular en ${it.first.name}" }.toSet().size)
        assertTrue(featured.all { (service, id) -> id in service.providerIds })
    }

    @Test
    fun genreIdsExistInTmdbsLists() {
        // genre/movie/list and genre/tv/list, fetched 2026-12-04.
        val movieIds = setOf(28, 12, 16, 35, 80, 99, 18, 10751, 14, 36, 27, 10402, 9648, 10749, 878, 10770, 53, 10752, 37)
        val tvIds = setOf(10759, 16, 35, 80, 99, 18, 10751, 10762, 9648, 10763, 10764, 10765, 10766, 10767, 10768, 37)
        GenreCatalog.all.forEach { genre ->
            assertTrue(genre.name, genre.movieId == null || genre.movieId in movieIds)
            assertTrue(genre.name, genre.tvId == null || genre.tvId in tvIds)
            assertTrue(genre.name, genre.types.isNotEmpty())
        }
        assertEquals(20, GenreCatalog.all.size)
        // Movie ids are never shared: two names with the same movie list would be a typo.
        val movie = GenreCatalog.all.mapNotNull { it.movieId }
        assertEquals(movie.size, movie.toSet().size)
    }

    // ---- TMDB parameters ------------------------------------------------------------

    @Test
    fun byGenreSendsTheProvidersAsOneOrFilter() = runBlocking {
        val repo = repository { Reply(body = page(1..3)) }
        val titles = repo.byGenre(MediaType.TV, 10759, ProviderCatalog.featured.map { it.second })
        assertEquals(listOf("tv", "tv", "tv"), titles.map { it.mediaType })
        val url = seen.single()
        assertEquals("/3/discover/tv", url.encodedPath)
        // Decoded value is what TMDB parses; on the wire the pipe is percent-encoded.
        assertEquals("8|119|337|1899|350|531", url.queryParameter("with_watch_providers"))
        assertTrue(url.encodedQuery, "with_watch_providers=8%7C119%7C337%7C1899%7C350%7C531" in url.encodedQuery!!)
        assertEquals("AR", url.queryParameter("watch_region"))
        assertEquals("flatrate", url.queryParameter("with_watch_monetization_types"))
        assertEquals("10759", url.queryParameter("with_genres"))
        assertEquals("50", url.queryParameter("vote_count.gte"))
        assertEquals("popularity.desc", url.queryParameter("sort_by"))
    }

    @Test
    fun popularOnAsksForOnePlatformsSubscriptionInArgentina() = runBlocking {
        val repo = repository { Reply(body = page(1..2)) }
        repo.popularOn(1899, MediaType.MOVIE)
        val url = seen.single()
        assertEquals("/3/discover/movie", url.encodedPath)
        assertEquals("1899", url.queryParameter("with_watch_providers"))
        assertEquals("AR", url.queryParameter("watch_region"))
        assertEquals("flatrate", url.queryParameter("with_watch_monetization_types"))
    }

    // ---- home view model ------------------------------------------------------------

    private fun homeRows(answer: (HttpUrl) -> Reply): Loadable<List<HomeRow>> {
        val viewModel = HomeViewModel(repository(answer))
        return awaitValue(read = { viewModel.state.value }) { it != Loadable.Loading }
    }

    private fun HttpUrl.isDiscover() = encodedPath.contains("/discover/")

    private fun baseRows(url: HttpUrl) = Reply(body = page(1..20).replace("\"title\"", "\"media_type\":\"movie\",\"title\""))

    @Test
    fun homeOpensWithAllTenRowsOfTwentyUniqueTitles() {
        val rows = (homeRows { if (it.isDiscover()) Reply(body = page(1..20)) else baseRows(it) } as Loadable.Ready).value
        assertEquals(10, rows.size)
        assertEquals(
            listOf("Netflix", "Prime Video", "Disney+", "HBO Max", "Apple TV", "Paramount+").map { "Popular en $it" },
            rows.drop(4).map { it.title },
        )
        rows.drop(4).forEach { row ->
            assertEquals(20, row.items.size)
            assertEquals(20, row.items.map { "${it.mediaType}-${it.id}" }.toSet().size)
            assertEquals(10, row.items.count { it.mediaType == "movie" })
        }
        assertEquals(16, seen.size)
    }

    @Test
    fun homeDropsOnlyThePlatformWhoseRequestsFail() {
        val state = homeRows { url ->
            when {
                url.isDiscover() && url.queryParameter("with_watch_providers") == "337" -> Reply(code = 500, body = "{}")
                url.isDiscover() && url.queryParameter("with_watch_providers") == "350" -> Reply(fail = true)
                url.isDiscover() && url.queryParameter("with_watch_providers") == "531" -> Reply(body = "<html>gateway</html>")
                url.isDiscover() -> Reply(body = page(1..20))
                else -> baseRows(url)
            }
        }
        val rows = (state as Loadable.Ready).value
        assertEquals(
            listOf("Popular en Netflix", "Popular en Prime Video", "Popular en HBO Max"),
            rows.drop(4).map { it.title },
        )
    }

    @Test
    fun homeKeepsAPlatformRowWhenOnlyOneKindFails() {
        val state = homeRows { url ->
            when {
                url.encodedPath.endsWith("/discover/tv") -> Reply(code = 429, body = """{"status_code":25}""")
                url.isDiscover() -> Reply(body = page(1..20))
                else -> baseRows(url)
            }
        }
        val rows = (state as Loadable.Ready).value
        assertEquals(10, rows.size)
        assertTrue(rows.drop(4).all { row -> row.items.size == 20 && row.items.all { it.mediaType == "movie" } })
    }

    @Test
    fun homeSurvivesMalformedPlatformAnswers() {
        val state = homeRows { url ->
            when {
                url.encodedPath.endsWith("/discover/tv") -> Reply(body = """{"results":[{"title":"no id"}]}""")
                url.encodedPath.endsWith("/discover/movie") -> Reply(body = """{"results":null}""")
                else -> baseRows(url)
            }
        }
        assertEquals(4, (state as Loadable.Ready).value.size)
    }

    @Test
    fun homeStillFailsWhenAnOriginalRowFails() {
        val state = homeRows { url ->
            when {
                url.encodedPath.endsWith("/movie/now_playing") -> Reply(fail = true)
                url.isDiscover() -> Reply(body = page(1..20))
                else -> baseRows(url)
            }
        }
        assertTrue(state.toString(), state is Loadable.Failed)
    }

    // ---- genre browsing -------------------------------------------------------------

    private fun genre(name: String) = GenreCatalog.all.first { it.name == name }

    @Test
    fun aSlowAnswerForThePreviousKindNeverOverwritesTheCurrentOne() {
        val viewModel = SearchViewModel(
            repository { url ->
                if (url.encodedPath.endsWith("/discover/movie")) Reply(body = page(1..5), delayMs = 400) else Reply(body = page(100..102))
            },
        )
        val drama = genre("Drama")
        viewModel.openGenre(drama) // movies, slow
        viewModel.openGenre(drama, MediaType.TV) // series, fast
        val settled = awaitValue(read = { viewModel.genre.value }) { it?.titles is Loadable.Ready }
        Thread.sleep(700) // let the slow movie answer arrive
        val now = viewModel.genre.value!!
        assertEquals(MediaType.TV, now.type)
        assertEquals(listOf(100, 101, 102), (now.titles as Loadable.Ready).value.map { it.id })
        assertEquals(settled, now)
    }

    @Test
    fun genresSharingASeriesIdDoNotLeakIntoEachOther() {
        // "Acción" and "Aventura" both use 10759 for series: same request, different choice.
        val calls = java.util.concurrent.atomic.AtomicInteger()
        val viewModel = SearchViewModel(
            repository { Reply(body = page(1..3), delayMs = if (calls.incrementAndGet() == 1) 400 else 0) },
        )
        viewModel.openGenre(genre("Acción"), MediaType.TV)
        viewModel.openGenre(genre("Aventura"), MediaType.TV)
        awaitValue(read = { viewModel.genre.value }) { it?.titles is Loadable.Ready }
        Thread.sleep(700)
        val now = viewModel.genre.value!!
        assertEquals("Aventura", now.choice.name)
        assertTrue(now.titles is Loadable.Ready)
    }

    @Test
    fun closingAGenreWhileItLoadsLeavesTheListAndIgnoresTheLateAnswer() {
        val viewModel = SearchViewModel(repository { Reply(body = page(1..3), delayMs = 300) })
        viewModel.openGenre(genre("Terror"))
        viewModel.closeGenre()
        Thread.sleep(600)
        assertNull(viewModel.genre.value)
    }

    @Test
    fun aFailedOrEmptyGenreIsAStateNotACrash() {
        val failing = SearchViewModel(repository { Reply(fail = true) })
        failing.openGenre(genre("Western"))
        val failed = awaitValue(read = { failing.genre.value }) { it?.titles !is Loadable.Loading }
        assertTrue(failed?.titles is Loadable.Failed)

        val empty = SearchViewModel(repository { Reply(body = """{"results":[]}""") })
        empty.openGenre(genre("Western"), MediaType.TV)
        val none = awaitValue(read = { empty.genre.value }) { it?.titles !is Loadable.Loading }
        assertEquals(Loadable.Ready(emptyList<MediaSummary>()), none?.titles)
    }

    @Test
    fun openingAKindTheGenreDoesNotHaveIsIgnored() {
        val viewModel = SearchViewModel(repository { Reply(body = page(1..3)) })
        viewModel.openGenre(genre("Terror"), MediaType.TV)
        assertNull(viewModel.genre.value)
        assertTrue(seen.isEmpty())
    }

    @Test
    fun typingKeepsTheOpenGenreForWhenTheTextIsDeleted() {
        val viewModel = SearchViewModel(repository { Reply(body = page(1..3)) })
        viewModel.openGenre(genre("Comedia"))
        awaitValue(read = { viewModel.genre.value }) { it?.titles is Loadable.Ready }
        viewModel.onQueryChange("ro")
        viewModel.onQueryChange("")
        assertEquals("Comedia", viewModel.genre.value?.choice?.name)
        assertEquals(Loadable.Ready(emptyList<MediaSummary>()), viewModel.results.value)
    }
}
