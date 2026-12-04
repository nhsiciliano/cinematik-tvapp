package com.cinematik.app

import com.cinematik.app.data.Http
import com.cinematik.app.data.MediaType
import com.cinematik.app.data.TmdbRepository
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyModeTest {

    private val seen = mutableListOf<HttpUrl>()

    private fun repository(apiKey: String, baseUrl: String): TmdbRepository {
        val fake = Interceptor { chain ->
            seen += chain.request().url
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .header("Content-Type", "application/json")
                .body("""{"id": 1366, "title": "Rocky", "results": []}""".toResponseBody("application/json".toMediaType()))
                .build()
        }
        return TmdbRepository(apiKey, Http.client(OkHttpClient.Builder().addInterceptor(fake).build()), baseUrl)
    }

    @Test
    fun throughTheProxyNoKeyLeavesTheDevice() = runBlocking {
        val repository = repository(apiKey = "", baseUrl = "https://proxy.example/tmdb/")
        repository.details(MediaType.MOVIE, 1366)
        repository.search("rocky")
        repository.byGenre(MediaType.TV, 18, listOf(8, 119))

        assertEquals(3, seen.size)
        assertTrue(seen.all { it.host == "proxy.example" && it.encodedPath.startsWith("/tmdb/") })
        assertFalse(seen.any { it.queryParameterNames.contains("api_key") })
        assertEquals("/tmdb/movie/1366", seen[0].encodedPath)
    }

    @Test
    fun directModeStillSendsTheKeyToTmdb() = runBlocking {
        repository(apiKey = "dev-key", baseUrl = TmdbRepository.TMDB_URL).details(MediaType.MOVIE, 1366)
        assertEquals("api.themoviedb.org", seen.single().host)
        assertEquals("dev-key", seen.single().queryParameter("api_key"))
    }
}
