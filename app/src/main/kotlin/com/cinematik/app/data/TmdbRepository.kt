package com.cinematik.app.data

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import java.util.concurrent.ConcurrentHashMap

/**
 * Reads from TMDB, either directly with [apiKey] or through our proxy at [baseUrl], which
 * adds the key on the server. With a proxy, [apiKey] is blank and no key leaves the device.
 */
class TmdbRepository(
    private val apiKey: String,
    private val http: HttpClient,
    private val baseUrl: String = TMDB_URL,
) {

    // Title pages are re-entered constantly with the Back key; skip even the disk cache then.
    private val detailsCache = ConcurrentHashMap<String, MediaDetails>()

    suspend fun trending(): List<MediaSummary> =
        get<PagedResponse>("trending/all/week").results
            .filter { MediaType.fromPath(it.mediaType) != null }

    suspend fun popular(type: MediaType): List<MediaSummary> =
        get<PagedResponse>("${type.path}/popular", "region" to REGION).results
            .map { it.copy(mediaType = type.path) }

    /**
     * Most popular titles of one kind included in a platform's subscription in Argentina.
     * "Popular" is TMDB's score filtered by that catalogue, not the platform's own ranking.
     */
    suspend fun popularOn(providerId: Int, type: MediaType): List<MediaSummary> =
        get<PagedResponse>(
            "discover/${type.path}",
            "watch_region" to REGION,
            "with_watch_providers" to providerId.toString(),
            "with_watch_monetization_types" to "flatrate",
            "sort_by" to "popularity.desc",
        ).results.map { it.copy(mediaType = type.path) }

    /**
     * Most popular titles of a genre included in the subscription of any of [providerIds]
     * in Argentina. The vote floor keeps out obscure entries with a handful of ratings.
     */
    suspend fun byGenre(type: MediaType, genreId: Int, providerIds: List<Int>): List<MediaSummary> =
        get<PagedResponse>(
            "discover/${type.path}",
            "with_genres" to genreId.toString(),
            "watch_region" to REGION,
            // TMDB reads "|" as "any of".
            "with_watch_providers" to providerIds.joinToString("|"),
            "with_watch_monetization_types" to "flatrate",
            "sort_by" to "popularity.desc",
            "vote_count.gte" to GENRE_MIN_VOTES.toString(),
        ).results.map { it.copy(mediaType = type.path) }

    suspend fun nowPlaying(): List<MediaSummary> =
        get<PagedResponse>("movie/now_playing", "region" to REGION).results
            .map { it.copy(mediaType = MediaType.MOVIE.path) }

    suspend fun search(query: String): List<MediaSummary> =
        get<PagedResponse>("search/multi", "query" to query, "include_adult" to "false").results
            .filter { MediaType.fromPath(it.mediaType) != null }

    suspend fun details(type: MediaType, id: Int): MediaDetails {
        val cacheKey = "${type.path}/$id"
        detailsCache[cacheKey]?.let { return it }
        val details: MediaDetails = get(
            cacheKey,
            "append_to_response" to appendFor(type),
            // Trailers are rarely tagged es-AR; without this TMDB returns almost none.
            "include_video_language" to "es,en,null",
        )
        detailsCache[cacheKey] = details
        return details
    }

    suspend fun season(tvId: Int, seasonNumber: Int): SeasonDetails =
        get("tv/$tvId/season/$seasonNumber")

    private suspend inline fun <reified T> get(path: String, vararg params: Pair<String, String>): T =
        http.get("$baseUrl$path") {
            if (apiKey.isNotBlank()) parameter("api_key", apiKey)
            parameter("language", LANGUAGE)
            params.forEach { (key, value) -> parameter(key, value) }
        }.body()

    companion object {
        const val REGION = "AR"
        private const val GENRE_MIN_VOTES = 50

        /** Extra sections fetched with a title. Series ask for every season's cast, not the latest one's. */
        fun appendFor(type: MediaType): String = when (type) {
            MediaType.MOVIE -> "credits,watch/providers,videos"
            MediaType.TV -> "aggregate_credits,watch/providers,videos"
        }

        private const val LANGUAGE = "es-AR"
        const val TMDB_URL = "https://api.themoviedb.org/3/"
    }
}
