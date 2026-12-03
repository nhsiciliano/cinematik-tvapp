package com.cinematik.app.data

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap

/** Wikidata properties holding a title's id inside each streaming service. */
object WikidataProperty {
    const val NETFLIX = "P1874"
    const val PRIME_VIDEO_GTI = "P14462"
    const val APPLE_TV_MOVIE = "P9586"
    const val APPLE_TV_SHOW = "P9751"
    const val HBO_MAX = "P8298"
    const val DISNEY_PLUS_BROWSE = "P13902"

    val all = listOf(NETFLIX, PRIME_VIDEO_GTI, APPLE_TV_MOVIE, APPLE_TV_SHOW, HBO_MAX, DISNEY_PLUS_BROWSE)
}

/**
 * Looks up per-service title ids by TMDB id. TMDB says where a title is available but
 * not its id there; Wikidata has it for many (not all) titles, free and CC0.
 */
class WikidataRepository(private val http: HttpClient) {

    private val cache = ConcurrentHashMap<String, Map<String, String>>()

    /** Property id (see [WikidataProperty]) to value. Empty when Wikidata has nothing. */
    suspend fun streamingIds(type: MediaType, tmdbId: Int): Map<String, String> {
        val cacheKey = "${type.path}/$tmdbId"
        cache[cacheKey]?.let { return it }
        val response: SparqlResponse = http.get(ENDPOINT) {
            parameter("query", buildQuery(type, tmdbId))
            parameter("format", "json")
            header(HttpHeaders.UserAgent, USER_AGENT)
        }.body()
        return parseStreamingIds(response).also { cache[cacheKey] = it }
    }

    companion object {
        private const val ENDPOINT = "https://query.wikidata.org/sparql"
        private const val USER_AGENT = "Cinematik/0.1 (Android TV guide app)"
        private const val TMDB_MOVIE_ID = "P4947"
        private const val TMDB_TV_ID = "P4983"

        fun buildQuery(type: MediaType, tmdbId: Int): String {
            val tmdbProperty = if (type == MediaType.MOVIE) TMDB_MOVIE_ID else TMDB_TV_ID
            val wanted = WikidataProperty.all.joinToString(" ") { "wdt:$it" }
            return "SELECT ?p ?v WHERE { ?item wdt:$tmdbProperty \"$tmdbId\" . " +
                "VALUES ?p { $wanted } ?item ?p ?v }"
        }

        fun parseStreamingIds(response: SparqlResponse): Map<String, String> =
            response.results.bindings
                // First value wins when Wikidata lists several ids for one service.
                .reversed()
                .associate { it.p.value.substringAfterLast('/') to it.v.value }
    }
}

@Serializable
data class SparqlResponse(val results: SparqlResults = SparqlResults())

@Serializable
data class SparqlResults(val bindings: List<SparqlBinding> = emptyList())

@Serializable
data class SparqlBinding(val p: SparqlValue, val v: SparqlValue)

@Serializable
data class SparqlValue(val value: String)
