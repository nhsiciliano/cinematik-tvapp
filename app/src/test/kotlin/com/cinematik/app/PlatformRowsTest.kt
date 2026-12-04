package com.cinematik.app

import com.cinematik.app.data.MediaSummary
import com.cinematik.app.data.interleave
import com.cinematik.app.providers.ProviderCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformRowsTest {

    private fun item(id: Int, type: String, popularity: Double?) =
        MediaSummary(id = id, mediaType = type, popularity = popularity)

    @Test
    fun homeFeaturesTheSixPlatformsInOrder() {
        assertEquals(
            listOf("Netflix", "Prime Video", "Disney+", "HBO Max", "Apple TV", "Paramount+"),
            ProviderCatalog.featured.map { it.first.name },
        )
        // Each row asks for the catalogue of the service it is named after.
        assertTrue(ProviderCatalog.featured.all { (service, id) -> ProviderCatalog.forProvider(id) == service })
    }

    @Test
    fun alternatesMoviesAndSeriesKeepingEachRanking() {
        // Series outscore movies tenfold on TMDB; ranking by score would bury every movie.
        val movies = listOf(item(1, "movie", 90.0), item(2, "movie", 10.0))
        val series = listOf(item(3, "tv", 1900.0), item(4, "tv", 1500.0), item(5, "tv", 1200.0))
        assertEquals(listOf(1, 3, 2, 4, 5), interleave(listOf(movies, series), limit = 10).map { it.id })
        assertEquals(listOf(1, 3, 2), interleave(listOf(movies, series), limit = 3).map { it.id })
    }

    @Test
    fun aMovieAndASeriesMayShareAnIdButATitleIsNotRepeated() {
        val merged = interleave(
            listOf(listOf(item(7, "movie", 5.0), item(7, "movie", 5.0)), listOf(item(7, "tv", 4.0))),
            limit = 10,
        )
        assertEquals(listOf("movie", "tv"), merged.map { it.mediaType })
    }

    @Test
    fun aFailedKindOrPlatformStillGivesARow() {
        val series = listOf(item(3, "tv", 50.0))
        assertEquals(listOf(3), interleave(listOf(emptyList(), series), limit = 20).map { it.id })
        assertTrue(interleave(listOf(emptyList(), emptyList()), limit = 20).isEmpty())
        assertTrue(interleave(emptyList(), limit = 20).isEmpty())
    }
}
