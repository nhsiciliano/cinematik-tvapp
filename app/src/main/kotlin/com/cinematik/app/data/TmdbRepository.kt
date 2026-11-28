package com.cinematik.app.data

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.serialization.kotlinx.json.json

/** Talks to TMDB directly. Before publishing, point BASE_URL at our own proxy and drop the key. */
class TmdbRepository(private val apiKey: String) {

    private val http = HttpClient(OkHttp) {
        expectSuccess = true
        install(ContentNegotiation) { json(TmdbJson) }
    }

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

    suspend fun details(type: MediaType, id: Int): MediaDetails =
        get("${type.path}/$id", "append_to_response" to "credits,watch/providers")

    private suspend inline fun <reified T> get(path: String, vararg params: Pair<String, String>): T =
        http.get("$BASE_URL$path") {
            parameter("api_key", apiKey)
            parameter("language", LANGUAGE)
            params.forEach { (key, value) -> parameter(key, value) }
        }.body()

    companion object {
        const val REGION = "AR"
        private const val LANGUAGE = "es-AR"
        private const val BASE_URL = "https://api.themoviedb.org/3/"
    }
}
