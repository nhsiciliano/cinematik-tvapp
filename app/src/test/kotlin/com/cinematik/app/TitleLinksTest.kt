package com.cinematik.app

import com.cinematik.app.data.MediaType
import com.cinematik.app.data.SparqlResponse
import com.cinematik.app.data.TmdbJson
import com.cinematik.app.data.WikidataProperty
import com.cinematik.app.data.WikidataRepository
import com.cinematik.app.providers.ProviderCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleLinksTest {

    // Shape of Wikidata's answer for Rocky (TMDB movie 1366) on 2026-11-28.
    private val rocky = """
        {"head": {"vars": ["p", "v"]}, "results": {"bindings": [
          {"p": {"type": "uri", "value": "http://www.wikidata.org/prop/direct/P1874"}, "v": {"type": "literal", "value": "915927"}},
          {"p": {"type": "uri", "value": "http://www.wikidata.org/prop/direct/P9586"}, "v": {"type": "literal", "value": "umc.cmc.s32qp1txtrpzqz861on1fjot"}},
          {"p": {"type": "uri", "value": "http://www.wikidata.org/prop/direct/P14462"}, "v": {"type": "literal", "value": "amzn1.dv.gti.afd5bf09"}},
          {"p": {"type": "uri", "value": "http://www.wikidata.org/prop/direct/P14462"}, "v": {"type": "literal", "value": "amzn1.dv.gti.second"}}
        ]}}
    """.trimIndent()

    private val ids = WikidataRepository.parseStreamingIds(TmdbJson.decodeFromString<SparqlResponse>(rocky))

    private fun link(providerId: Int, type: MediaType, ids: Map<String, String>): String? =
        ProviderCatalog.forProvider(providerId)!!.titleLink(type, ids)

    @Test
    fun keepsTheFirstIdPerService() {
        assertEquals("915927", ids[WikidataProperty.NETFLIX])
        assertEquals("amzn1.dv.gti.afd5bf09", ids[WikidataProperty.PRIME_VIDEO_GTI])
    }

    @Test
    fun buildsTitleLinksForServicesWithAnId() {
        assertEquals("https://app.primevideo.com/detail?gti=amzn1.dv.gti.afd5bf09", link(119, MediaType.MOVIE, ids))
        assertEquals("https://tv.apple.com/movie/title/umc.cmc.s32qp1txtrpzqz861on1fjot", link(350, MediaType.MOVIE, ids))
        assertEquals("https://www.netflix.com/title/915927", link(8, MediaType.MOVIE, ids))
    }

    @Test
    fun fallsBackToNoLinkWhenTheIdIsMissingOrOfAnotherKind() {
        assertNull(link(1899, MediaType.MOVIE, ids))
        assertNull(link(350, MediaType.TV, ids))
        assertNull(link(300, MediaType.MOVIE, ids))
        assertNull(ProviderCatalog.shortcuts.first().titleLink(MediaType.MOVIE, ids))
    }

    @Test
    fun hboMaxAndDisneyUseTheIdAsPath() {
        val other = mapOf(
            WikidataProperty.HBO_MAX to "show/93ba22b1",
            WikidataProperty.DISNEY_PLUS_BROWSE to "entity-ec9f9fa3",
        )
        assertEquals("https://play.hbomax.com/show/93ba22b1", link(1899, MediaType.TV, other))
        assertEquals("https://www.disneyplus.com/browse/entity-ec9f9fa3", link(337, MediaType.MOVIE, other))
    }

    @Test
    fun queryAsksByTheRightTmdbProperty() {
        assertTrue(WikidataRepository.buildQuery(MediaType.MOVIE, 1366).contains("wdt:P4947 \"1366\""))
        assertTrue(WikidataRepository.buildQuery(MediaType.TV, 66732).contains("wdt:P4983 \"66732\""))
    }
}
