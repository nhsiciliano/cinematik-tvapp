package com.cinematik.app

import com.cinematik.app.data.GenreCatalog
import com.cinematik.app.data.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GenresTest {

    private fun genre(name: String) = GenreCatalog.all.first { it.name == name }

    @Test
    fun everyGenreHasAtLeastOneKindAndAUniqueName() {
        assertTrue(GenreCatalog.all.all { it.types.isNotEmpty() })
        assertEquals(GenreCatalog.all.size, GenreCatalog.all.map { it.name }.toSet().size)
    }

    @Test
    fun mapsSpanishNamesOntoTmdbsTwoGenreLists() {
        // TMDB has no "Bélica" for series; the closest is "War & Politics".
        assertEquals(10752, genre("Bélica").idFor(MediaType.MOVIE))
        assertEquals(10768, genre("Bélica").idFor(MediaType.TV))
        assertEquals(80, genre("Crimen").idFor(MediaType.MOVIE))
        assertEquals(80, genre("Crimen").idFor(MediaType.TV))
    }

    @Test
    fun genresThatExistForOneKindOnlyOfferOnlyThatKind() {
        assertEquals(listOf(MediaType.MOVIE), genre("Terror").types)
        assertNull(genre("Terror").idFor(MediaType.TV))
        assertEquals(listOf(MediaType.TV), genre("Reality").types)
        assertEquals(listOf(MediaType.MOVIE, MediaType.TV), genre("Drama").types)
    }
}
