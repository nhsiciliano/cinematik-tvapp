package com.cinematik.app.providers

import com.cinematik.app.data.MediaType
import com.cinematik.app.data.WikidataProperty

/**
 * A streaming service we know how to open on a TV.
 *
 * @param providerIds TMDB watch-provider ids that mean "this service" in Argentina.
 * @param packages candidate Android packages, most likely TV build first.
 */
data class StreamingService(
    val name: String,
    val providerIds: Set<Int>,
    val packages: List<String>,
    /** Builds the link to one title from its Wikidata ids, or null when we cannot. */
    val titleLink: (MediaType, Map<String, String>) -> String? = { _, _ -> null },
)

/**
 * Curated allowlist: TMDB returns 60+ providers for Argentina, most of them niche or
 * Amazon sub-channels. Only the ones listed here get an "open app" action; the rest
 * are shown as information.
 *
 * Package names come from each service's assetlinks.json (checked 2026-11-28).
 * Confirmed installed on a Philips Google TV (Android 14) on 2026-11-28: Netflix,
 * Prime Video, Disney+, HBO Max, Paramount+ (com.cbs.ca), Apple TV, Mercado Play and
 * Flow (ar.com.flow.androidtv). The others are still unverified guesses. Keep the
 * manifest `<queries>` block in sync with this table.
 *
 * Title links were opened on that TV for Prime Video, Apple TV, HBO Max, Disney+ and
 * Netflix. Services without a `titleLink` only open their home screen.
 */
object ProviderCatalog {

    val services: List<StreamingService> = listOf(
        // Netflix blocks screen capture; the owner confirmed by eye on 2026-12-03 that this
        // link (sent with the `source` extra AppLauncher adds) opens the series page.
        StreamingService("Netflix", setOf(8), listOf("com.netflix.ninja")) { _, ids ->
            ids[WikidataProperty.NETFLIX]?.let { "https://www.netflix.com/title/$it" }
        },
        StreamingService("Prime Video", setOf(119, 10), listOf("com.amazon.amazonvideo.livingroom")) { _, ids ->
            ids[WikidataProperty.PRIME_VIDEO_GTI]?.let { "https://app.primevideo.com/detail?gti=$it" }
        },
        StreamingService("Disney+", setOf(337), listOf("com.disney.disneyplus")) { _, ids ->
            ids[WikidataProperty.DISNEY_PLUS_BROWSE]?.let { "https://www.disneyplus.com/browse/$it" }
        },
        // Wikidata stores the HBO Max id with its kind, e.g. "show/<uuid>".
        StreamingService("HBO Max", setOf(1899), listOf("com.wbd.stream")) { _, ids ->
            ids[WikidataProperty.HBO_MAX]?.let { "https://play.hbomax.com/$it" }
        },
        StreamingService("Paramount+", setOf(531), listOf("com.cbs.ca", "com.cbs.ott", "com.cbs.app")),
        StreamingService(
            "Apple TV",
            setOf(350, 2),
            listOf("com.apple.atve.androidtv.appletv", "com.apple.atve.sony.appletv"),
        ) { type, ids ->
            // Apple ignores the slug before the id, so any placeholder works.
            when (type) {
                MediaType.MOVIE -> ids[WikidataProperty.APPLE_TV_MOVIE]?.let { "https://tv.apple.com/movie/title/$it" }
                MediaType.TV -> ids[WikidataProperty.APPLE_TV_SHOW]?.let { "https://tv.apple.com/show/title/$it" }
            }
        },
        StreamingService("Pluto TV", setOf(300), listOf("tv.pluto.android")),
        StreamingService("ViX", setOf(457), listOf("com.univision.prendetv")),
        StreamingService("Plex", setOf(538), listOf("com.plexapp.android")),
        StreamingService("MUBI", setOf(11), listOf("com.mubi")),
        StreamingService("Claro video", setOf(167), listOf("com.dla.android")),
        StreamingService("Mercado Play", setOf(2302), listOf("com.mercadolibre.android.mplay_tv")),
        StreamingService("Filmzie", setOf(559), listOf("com.filmzie.platform")),
        StreamingService("Crunchyroll", setOf(283), listOf("com.crunchyroll.crunchyroid")),
    )

    private val byProviderId: Map<Int, StreamingService> =
        services.flatMap { service -> service.providerIds.map { it to service } }.toMap()

    /**
     * Apps offered as a plain "open" shortcut on every title. TMDB has no availability
     * data for them in Argentina, so the UI must never claim a title is there.
     */
    val shortcuts: List<StreamingService> = listOf(
        StreamingService("Flow", emptySet(), listOf("ar.com.flow.androidtv", "ar.com.cablevision.attv.android.myminerva")),
    )

    /**
     * Platforms that get a "Popular en …" row on the home screen, in that order, each
     * with the TMDB provider id of its subscription catalogue in Argentina.
     */
    val featured: List<Pair<StreamingService, Int>> =
        listOf(8, 119, 337, 1899, 350, 531).map { id -> checkNotNull(byProviderId[id]) to id }

    /** Not a provider in TMDB's Argentina data; used only to play trailers. */
    val youtube = StreamingService("YouTube", emptySet(), listOf("com.google.android.youtube.tv"))

    fun trailerUrl(youtubeKey: String): String = "https://www.youtube.com/watch?v=$youtubeKey"

    fun forProvider(providerId: Int): StreamingService? = byProviderId[providerId]
}
