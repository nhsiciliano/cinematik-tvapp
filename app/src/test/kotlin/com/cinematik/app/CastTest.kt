package com.cinematik.app

import com.cinematik.app.data.MediaDetails
import com.cinematik.app.data.MediaSummary
import com.cinematik.app.data.MediaType
import com.cinematik.app.data.TmdbJson
import com.cinematik.app.data.TmdbRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CastTest {

    // Trimmed copy of TMDB's answer for tv/100088 (The Last of Us) on 2026-12-03.
    private val lastOfUs = """
        {
          "id": 100088, "name": "The Last of Us", "vote_average": 8.39, "vote_count": 7555,
          "created_by": [{"name": "Neil Druckmann"}, {"name": "Craig Mazin"}],
          "aggregate_credits": {"cast": [
            {"name": "Bella Ramsey", "profile_path": "/b.jpg", "total_episode_count": 16,
             "roles": [{"credit_id": "x", "character": "Ellie Williams", "episode_count": 16}]},
            {"name": "Pedro Pascal", "profile_path": "/p.jpg", "total_episode_count": 15,
             "roles": [{"credit_id": "y", "character": "Joel Miller", "episode_count": 15}]},
            {"name": "Sin foto", "roles": []}
          ]}
        }
    """.trimIndent()

    @Test
    fun seriesCastComesFromEverySeason() {
        val details = TmdbJson.decodeFromString<MediaDetails>(lastOfUs)

        assertEquals(listOf("Bella Ramsey", "Pedro Pascal", "Sin foto"), details.cast.map { it.name })
        assertEquals("Joel Miller", details.cast[1].character)
        assertEquals("/p.jpg", details.cast[1].profilePath)
        assertEquals(null, details.cast[2].character)
        assertEquals(7555, details.voteCount)
        assertEquals(8.39, details.voteAverage!!, 0.001)
    }

    @Test
    fun moviesKeepPlainCredits() {
        val details = TmdbJson.decodeFromString<MediaDetails>(
            """{"id": 1366, "vote_count": 9173,
                "credits": {"cast": [{"name": "Sylvester Stallone", "character": "Robert 'Rocky' Balboa", "profile_path": "/s.jpg"}]}}""",
        )
        assertEquals(listOf("Robert 'Rocky' Balboa"), details.cast.map { it.character })
        assertEquals(9173, details.voteCount)
    }

    @Test
    fun emptyAggregateFallsBackToCredits() {
        val details = TmdbJson.decodeFromString<MediaDetails>(
            """{"id": 1, "aggregate_credits": {"cast": []}, "credits": {"cast": [{"name": "Alguien"}]}}""",
        )
        assertEquals(listOf("Alguien"), details.cast.map { it.name })
        assertTrue(TmdbJson.decodeFromString<MediaDetails>("""{"id": 2}""").cast.isEmpty())
    }

    @Test
    fun asksSeriesForAggregateCreditsAndMoviesForCredits() {
        assertEquals("credits,watch/providers,videos", TmdbRepository.appendFor(MediaType.MOVIE))
        assertEquals("aggregate_credits,watch/providers,videos", TmdbRepository.appendFor(MediaType.TV))
    }

    @Test
    fun summaryCarriesWhatTheHomeHighlightShows() {
        val item = TmdbJson.decodeFromString<MediaSummary>(
            """{"id": 7, "media_type": "movie", "title": "Whalefall", "backdrop_path": "/w.jpg",
                "overview": "Un buzo…", "vote_average": 7.141}""",
        )
        assertEquals("/w.jpg", item.backdropPath)
        assertEquals("Un buzo…", item.overview)
    }
}
