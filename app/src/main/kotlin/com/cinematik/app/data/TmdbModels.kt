package com.cinematik.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val TmdbJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
}

enum class MediaType(val path: String) {
    MOVIE("movie"),
    TV("tv");

    companion object {
        fun fromPath(path: String?): MediaType? = entries.firstOrNull { it.path == path }
    }
}

@Serializable
data class PagedResponse(val results: List<MediaSummary> = emptyList())

@Serializable
data class MediaSummary(
    val id: Int,
    @SerialName("media_type") val mediaType: String? = null,
    val title: String? = null,
    val name: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
) {
    val displayTitle: String get() = title ?: name ?: ""
    val year: String? get() = (releaseDate ?: firstAirDate)?.take(4)?.takeIf { it.length == 4 }
}

@Serializable
data class MediaDetails(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    val tagline: String? = null,
    val overview: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    val runtime: Int? = null,
    @SerialName("number_of_seasons") val numberOfSeasons: Int? = null,
    @SerialName("number_of_episodes") val numberOfEpisodes: Int? = null,
    val genres: List<Genre> = emptyList(),
    @SerialName("vote_average") val voteAverage: Double? = null,
    @SerialName("created_by") val createdBy: List<Creator> = emptyList(),
    val credits: Credits? = null,
    @SerialName("watch/providers") val watchProviders: WatchProvidersResponse? = null,
    val videos: Videos? = null,
    val seasons: List<SeasonSummary> = emptyList(),
) {
    val displayTitle: String get() = title ?: name ?: ""
    val displayOriginalTitle: String? get() = originalTitle ?: originalName
    val year: String? get() = (releaseDate ?: firstAirDate)?.take(4)?.takeIf { it.length == 4 }
    val directors: List<String>
        get() = credits?.crew.orEmpty().filter { it.job == "Director" }.map { it.name }

    /** Best YouTube trailer: real trailers before teasers and clips, Spanish before other languages. */
    val trailerKey: String?
        get() = videos?.results.orEmpty()
            .filter { it.site == "YouTube" && it.type in TRAILER_TYPES }
            .sortedWith(
                compareBy<Video> { TRAILER_TYPES.indexOf(it.type) }
                    .thenBy { if (it.language == "es") 0 else 1 }
                    .thenBy { if (it.official) 0 else 1 },
            )
            .firstOrNull()?.key

    private companion object {
        val TRAILER_TYPES = listOf("Trailer", "Teaser")
    }
}

@Serializable
data class Videos(val results: List<Video> = emptyList())

@Serializable
data class Video(
    val key: String,
    val site: String? = null,
    val type: String? = null,
    @SerialName("iso_639_1") val language: String? = null,
    val official: Boolean = false,
)

@Serializable
data class SeasonSummary(
    @SerialName("season_number") val seasonNumber: Int,
    val name: String? = null,
    @SerialName("episode_count") val episodeCount: Int? = null,
    @SerialName("air_date") val airDate: String? = null,
)

@Serializable
data class SeasonDetails(val episodes: List<Episode> = emptyList())

@Serializable
data class Episode(
    @SerialName("episode_number") val episodeNumber: Int,
    val name: String? = null,
    val overview: String? = null,
    val runtime: Int? = null,
    @SerialName("air_date") val airDate: String? = null,
    @SerialName("still_path") val stillPath: String? = null,
)

@Serializable
data class Genre(val id: Int, val name: String)

@Serializable
data class Creator(val name: String)

@Serializable
data class Credits(
    val cast: List<CastMember> = emptyList(),
    val crew: List<CrewMember> = emptyList(),
)

@Serializable
data class CastMember(
    val name: String,
    val character: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
)

@Serializable
data class CrewMember(val name: String, val job: String? = null)

@Serializable
data class WatchProvidersResponse(val results: Map<String, CountryProviders> = emptyMap())

/** Availability in one country. TMDB sources this from JustWatch; attribution is mandatory. */
@Serializable
data class CountryProviders(
    val flatrate: List<ProviderEntry> = emptyList(),
    val free: List<ProviderEntry> = emptyList(),
    val ads: List<ProviderEntry> = emptyList(),
    val rent: List<ProviderEntry> = emptyList(),
    val buy: List<ProviderEntry> = emptyList(),
) {
    val isEmpty: Boolean
        get() = flatrate.isEmpty() && free.isEmpty() && ads.isEmpty() && rent.isEmpty() && buy.isEmpty()
}

@Serializable
data class ProviderEntry(
    @SerialName("provider_id") val providerId: Int,
    @SerialName("provider_name") val providerName: String,
    @SerialName("logo_path") val logoPath: String? = null,
)

object TmdbImages {
    private const val BASE = "https://image.tmdb.org/t/p/"
    fun poster(path: String?): String? = path?.let { "${BASE}w342$it" }
    fun backdrop(path: String?): String? = path?.let { "${BASE}w1280$it" }
    fun profile(path: String?): String? = path?.let { "${BASE}w185$it" }
    fun logo(path: String?): String? = path?.let { "${BASE}w92$it" }
    fun still(path: String?): String? = path?.let { "${BASE}w300$it" }
}
