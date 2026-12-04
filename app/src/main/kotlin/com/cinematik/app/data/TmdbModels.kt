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
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val overview: String? = null,
    val popularity: Double? = null,
) {
    val displayTitle: String get() = title ?: name ?: ""
    val year: String? get() = (releaseDate ?: firstAirDate)?.take(4)?.takeIf { it.length == 4 }
}

/**
 * One row out of several ranked lists (a platform's movies and its series), taking one
 * from each in turn. Sorting the union by TMDB's `popularity` does not work: series score
 * roughly ten times higher than movies (measured 2026-12-04), so a row came out with
 * 19 or 20 series out of 20.
 */
fun interleave(lists: List<List<MediaSummary>>, limit: Int): List<MediaSummary> {
    val longest = lists.maxOfOrNull { it.size } ?: 0
    return (0 until longest)
        .flatMap { rank -> lists.mapNotNull { it.getOrNull(rank) } }
        .distinctBy { "${it.mediaType}-${it.id}" }
        .take(limit)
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
    @SerialName("vote_count") val voteCount: Int? = null,
    @SerialName("created_by") val createdBy: List<Creator> = emptyList(),
    val credits: Credits? = null,
    /** Series only: every season's cast. Plain `credits` on a series lists only the latest season. */
    @SerialName("aggregate_credits") val aggregateCredits: AggregateCredits? = null,
    @SerialName("watch/providers") val watchProviders: WatchProvidersResponse? = null,
    val videos: Videos? = null,
    val seasons: List<SeasonSummary> = emptyList(),
) {
    val displayTitle: String get() = title ?: name ?: ""
    val displayOriginalTitle: String? get() = originalTitle ?: originalName
    val year: String? get() = (releaseDate ?: firstAirDate)?.take(4)?.takeIf { it.length == 4 }
    val directors: List<String>
        get() = credits?.crew.orEmpty().filter { it.job == "Director" }.map { it.name }

    /** Main cast in billing order: the whole run of a series when TMDB sent it, else plain credits. */
    val cast: List<CastMember>
        get() = aggregateCredits?.cast.orEmpty()
            .map { CastMember(it.name, mainCharacter(it.roles), it.profilePath) }
            .ifEmpty { credits?.cast.orEmpty() }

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

    // Not private: kotlinx.serialization finds a class's serializer through its companion,
    // and on the JVM (unit tests) a private one is refused with IllegalAccessException.
    companion object {
        private val TRAILER_TYPES = listOf("Trailer", "Teaser")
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
data class AggregateCredits(val cast: List<AggregateCastMember> = emptyList())

/** A series' cast member: the character names live in [roles], one per role played. */
@Serializable
data class AggregateCastMember(
    val name: String,
    @SerialName("profile_path") val profilePath: String? = null,
    val roles: List<CastRole> = emptyList(),
)

@Serializable
data class CastRole(
    val character: String? = null,
    @SerialName("episode_count") val episodeCount: Int? = null,
)

/**
 * The role an actor is known for in a series. TMDB does not sort `roles`, and the first
 * one is often a bit part or blank (The Simpsons lists "Crowd (voice)" first for regulars).
 */
private fun mainCharacter(roles: List<CastRole>): String? =
    roles.filter { !it.character.isNullOrBlank() }.maxByOrNull { it.episodeCount ?: 0 }?.character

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
