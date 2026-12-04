package com.cinematik.app

import com.cinematik.app.data.MediaDetails
import com.cinematik.app.data.TmdbJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Adversarial parsing cases for `aggregate_credits` (series) and plain `credits` (movies). */
class CastAdversarialTest {

    private fun parse(json: String): MediaDetails = TmdbJson.decodeFromString(json)

    @Test
    fun nullSectionsDoNotBreakTheTitle() {
        assertTrue(parse("""{"id": 1, "aggregate_credits": null, "credits": null}""").cast.isEmpty())
        assertTrue(parse("""{"id": 1, "aggregate_credits": {"cast": null}}""").cast.isEmpty())
        assertTrue(parse("""{"id": 1, "aggregate_credits": {}}""").cast.isEmpty())
    }

    @Test
    fun nullRolesNullCharacterAndNullPhotoAreTolerated() {
        val cast = parse(
            """{"id": 1, "aggregate_credits": {"cast": [
                {"name": "A", "profile_path": null, "roles": null},
                {"name": "B", "roles": [{"character": null}]},
                {"name": "C", "roles": [{}]},
                {"name": "D"}
            ]}}""",
        ).cast
        assertEquals(listOf("A", "B", "C", "D"), cast.map { it.name })
        assertTrue(cast.all { it.character == null && it.profilePath == null })
    }

    @Test
    fun movieWithUnexpectedEmptyAggregateStillUsesCredits() {
        val details = parse(
            """{"id": 1, "aggregate_credits": {"cast": []},
                "credits": {"cast": [{"name": "X", "character": null}], "crew": [{"name": "Y", "job": "Director"}]}}""",
        )
        assertEquals(listOf("X"), details.cast.map { it.name })
        assertEquals(listOf("Y"), details.directors)
    }

    /**
     * FAILS today (finding: "Reparto de series muestra el primer rol, no el principal").
     * Shape copied from TMDB's answer for tv/456 (Los Simpson) on 2026-12-03, cast entry #11:
     * the first role has an empty character, so the card shows a blank line although the
     * actor has named roles. MediaDetails.cast takes `roles.firstOrNull()` blindly.
     */
    @Test
    fun seriesCastSkipsBlankFirstRole() {
        val cast = parse(
            """{"id": 456, "aggregate_credits": {"cast": [
                {"name": "Chris Edgerly", "roles": [
                    {"character": "", "episode_count": 1},
                    {"character": "Laughing Crowd (voice)", "episode_count": 3}
                ]}
            ]}}""",
        ).cast
        assertEquals("Laughing Crowd (voice)", cast.single().character)
    }
}
