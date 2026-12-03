package com.cinematik.app

import com.cinematik.app.data.MediaDetails
import com.cinematik.app.data.TmdbJson
import com.cinematik.app.providers.ProviderCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchProvidersTest {

    // Trimmed copy of TMDB's answer for movie/1366 (Rocky) on 2026-11-28.
    private val rocky = """
        {
          "id": 1366, "title": "Rocky", "release_date": "1977-06-23", "runtime": 119,
          "genres": [{"id": 18, "name": "Drama"}],
          "credits": {
            "cast": [{"name": "Sylvester Stallone", "character": "Rocky Balboa", "unknown_field": 1}],
            "crew": [{"name": "John G. Avildsen", "job": "Director"}, {"name": "Bill Conti", "job": "Original Music Composer"}]
          },
          "watch/providers": {"results": {"AR": {
            "link": "https://www.themoviedb.org/movie/1366-rocky/watch?locale=AR",
            "flatrate": [
              {"provider_id": 119, "provider_name": "Amazon Prime Video", "logo_path": "/a.jpg", "display_priority": 1},
              {"provider_id": 339, "provider_name": "MovistarTV", "logo_path": null, "display_priority": 7}
            ],
            "rent": [{"provider_id": 2, "provider_name": "Apple TV Store", "logo_path": "/b.jpg"}]
          }}}
        }
    """.trimIndent()

    @Test
    fun parsesAvailabilityForArgentina() {
        val details = TmdbJson.decodeFromString<MediaDetails>(rocky)
        val argentina = details.watchProviders?.results?.get("AR")

        assertEquals("1977", details.year)
        assertEquals(listOf("John G. Avildsen"), details.directors)
        assertEquals(listOf(119, 339), argentina?.flatrate?.map { it.providerId })
        assertEquals(listOf("Apple TV Store"), argentina?.rent?.map { it.providerName })
        assertTrue(argentina?.free.orEmpty().isEmpty())
    }

    @Test
    fun countryWithoutDataIsMissing() {
        val details = TmdbJson.decodeFromString<MediaDetails>("""{"id": 1, "name": "Serie"}""")
        assertNull(details.watchProviders)
        assertEquals("Serie", details.displayTitle)
    }

    @Test
    fun mapsKnownProvidersToAnAppAndLeavesTheRestAsInformation() {
        assertEquals("Prime Video", ProviderCatalog.forProvider(119)?.name)
        assertEquals("Apple TV", ProviderCatalog.forProvider(2)?.name)
        assertNull(ProviderCatalog.forProvider(339))
    }

    @Test
    fun noProviderIdIsClaimedByTwoServices() {
        val ids = ProviderCatalog.services.flatMap { it.providerIds }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ProviderCatalog.services.all { it.packages.isNotEmpty() })
    }

    @Test
    fun shortcutsNeverClaimAvailability() {
        assertEquals(listOf("Flow"), ProviderCatalog.shortcuts.map { it.name })
        assertTrue(ProviderCatalog.shortcuts.all { it.providerIds.isEmpty() && it.packages.isNotEmpty() })
    }

    @Test
    fun picksASpanishTrailerOverClipsAndOtherLanguages() {
        val details = TmdbJson.decodeFromString<MediaDetails>(
            """
            {"id": 1366, "videos": {"results": [
              {"key": "teaser-en", "site": "YouTube", "type": "Teaser", "iso_639_1": "en", "official": true},
              {"key": "trailer-en", "site": "YouTube", "type": "Trailer", "iso_639_1": "en", "official": true},
              {"key": "trailer-es", "site": "YouTube", "type": "Trailer", "iso_639_1": "es", "official": false},
              {"key": "clip-es", "site": "YouTube", "type": "Clip", "iso_639_1": "es", "official": true},
              {"key": "vimeo", "site": "Vimeo", "type": "Trailer", "iso_639_1": "es", "official": true}
            ]}}
            """.trimIndent(),
        )
        assertEquals("trailer-es", details.trailerKey)
        assertNull(TmdbJson.decodeFromString<MediaDetails>("""{"id": 2}""").trailerKey)
    }

    @Test
    fun readsSeasonsOfASeries() {
        val details = TmdbJson.decodeFromString<MediaDetails>(
            """{"id": 100088, "name": "The Last of Us", "seasons": [
                 {"season_number": 1, "name": "Temporada 1", "episode_count": 9, "air_date": "2023-01-15"}]}""",
        )
        assertEquals(listOf(9), details.seasons.map { it.episodeCount })
    }
}
