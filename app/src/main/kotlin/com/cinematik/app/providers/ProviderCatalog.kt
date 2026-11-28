package com.cinematik.app.providers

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
)

/**
 * Curated allowlist: TMDB returns 60+ providers for Argentina, most of them niche or
 * Amazon sub-channels. Only the ones listed here get an "open app" action; the rest
 * are shown as information.
 *
 * Package names come from each service's assetlinks.json (checked 2026-11-28). Which
 * one is the TV build is NOT confirmed yet: verify on a real Google TV with
 * `adb shell pm list packages` before trusting this table. Keep the manifest
 * `<queries>` block in sync with it.
 */
object ProviderCatalog {

    val services: List<StreamingService> = listOf(
        StreamingService("Netflix", setOf(8), listOf("com.netflix.ninja")),
        StreamingService("Prime Video", setOf(119, 10), listOf("com.amazon.amazonvideo.livingroom")),
        StreamingService("Disney+", setOf(337), listOf("com.disney.disneyplus")),
        StreamingService("HBO Max", setOf(1899), listOf("com.wbd.stream")),
        StreamingService("Paramount+", setOf(531), listOf("com.cbs.ott", "com.cbs.app")),
        StreamingService(
            "Apple TV",
            setOf(350, 2),
            listOf("com.apple.atve.androidtv.appletv", "com.apple.atve.sony.appletv"),
        ),
        StreamingService("Pluto TV", setOf(300), listOf("tv.pluto.android")),
        StreamingService("ViX", setOf(457), listOf("com.univision.prendetv")),
        StreamingService("Plex", setOf(538), listOf("com.plexapp.android")),
        StreamingService("MUBI", setOf(11), listOf("com.mubi")),
        StreamingService("Claro video", setOf(167), listOf("com.dla.android")),
        StreamingService("Mercado Play", setOf(2302), listOf("com.mercadolibre.android.mplay_tv")),
        StreamingService("Filmzie", setOf(559), listOf("com.filmzie.platform")),
        StreamingService("Crunchyroll", setOf(283), listOf("com.crunchyroll.crunchyroid")),
    )

    /**
     * Apps offered as a plain "open" shortcut on every title. TMDB has no availability
     * data for them in Argentina, so the UI must never claim a title is there.
     */
    val shortcuts: List<StreamingService> = listOf(
        StreamingService("Flow", emptySet(), listOf("ar.com.cablevision.attv.android.myminerva")),
    )

    private val byProviderId: Map<Int, StreamingService> =
        services.flatMap { service -> service.providerIds.map { it to service } }.toMap()

    fun forProvider(providerId: Int): StreamingService? = byProviderId[providerId]
}
