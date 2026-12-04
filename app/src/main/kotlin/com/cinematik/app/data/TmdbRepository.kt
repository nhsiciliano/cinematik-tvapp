package com.cinematik.app.data

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import java.util.concurrent.ConcurrentHashMap

/** Talks to TMDB directly. Before publishing, point BASE_URL at our own proxy and drop the key. */
class TmdbRepository(private val apiKey: String, private val http: HttpClient) {

    // Title pages are re-entered constantly with the Back key; skip even the disk cache then.
    private val detailsCache = ConcurrentHashMap<String, MediaDetails>()

    suspend fun trending(): List<MediaSummary> =
        get<PagedResponse>("trending/all/week").results
            .filter { MediaType.fromPath(it.mediaType) != null }

    suspend fun popular(type: MediaType): List<MediaSummary> =
        get<PagedResponse>("${type.path}/popular", "region" to REGION).results
            .map { it.copy(mediaType = type.path) }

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
        http.get("$BASE_URL$path") {
            parameter("api_key", apiKey)
            parameter("language", LANGUAGE)
            params.forEach { (key, value) -> parameter(key, value) }
        }.body()

    companion object {
        const val REGION = "AR"

        /** Extra sections fetched with a title. Series ask for every season's cast, not the latest one's. */
        fun appendFor(type: MediaType): String = when (type) {
            MediaType.MOVIE -> "credits,watch/providers,videos"
            MediaType.TV -> "aggregate_credits,watch/providers,videos"
        }

        private const val LANGUAGE = "es-AR"
        private const val BASE_URL = "https://api.themoviedb.org/3/"
    }
}
