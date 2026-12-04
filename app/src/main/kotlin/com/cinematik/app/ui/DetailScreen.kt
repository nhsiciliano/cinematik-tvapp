package com.cinematik.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Tab
import androidx.tv.material3.TabDefaults
import androidx.tv.material3.TabRow
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.cinematik.app.data.CastMember
import com.cinematik.app.data.CountryProviders
import com.cinematik.app.data.MediaDetails
import com.cinematik.app.data.MediaType
import com.cinematik.app.data.StreamingIdLookup
import com.cinematik.app.data.TmdbImages
import com.cinematik.app.data.TmdbRepository
import com.cinematik.app.data.WikidataRepository
import com.cinematik.app.providers.AppLauncher
import com.cinematik.app.providers.LaunchResult
import com.cinematik.app.providers.ProviderCatalog
import com.cinematik.app.providers.StreamingService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class DetailViewModel(
    private val repository: TmdbRepository,
    private val wikidata: WikidataRepository,
    val type: MediaType,
    val id: Int,
) : ViewModel() {

    private val _state = MutableStateFlow<Loadable<MediaDetails>>(Loadable.Loading)
    val state: StateFlow<Loadable<MediaDetails>> = _state

    private val idLookup = StreamingIdLookup(viewModelScope) { wikidata.streamingIds(type, id) }

    init {
        load()
    }

    fun load() {
        _state.value = Loadable.Loading
        viewModelScope.launch {
            _state.value = try {
                Loadable.Ready(repository.details(type, id))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Loadable.Failed(errorMessage(error))
            }
        }
    }

    /** Link to this title inside [service], waiting briefly for the id lookup if it is still running. */
    suspend fun titleUrl(service: StreamingService): String? =
        service.titleLink(type, idLookup.awaitIds())
}

@Composable
fun DetailScreen(viewModel: DetailViewModel, onOpenSeasons: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (val current = state) {
        Loadable.Loading -> CenteredMessage("Cargando…")
        is Loadable.Failed -> CenteredMessage(current.message, "Reintentar", viewModel::load)
        is Loadable.Ready -> DetailContent(
            details = current.value,
            isSeries = viewModel.type == MediaType.TV,
            onOpenSeasons = onOpenSeasons,
            resolveTitleUrl = viewModel::titleUrl,
        )
    }
}

private val Tabs = listOf("Dónde ver", "Reparto", "Sinopsis y créditos")
private const val TAB_WHERE = 0

/** Height of the panel under the tab bar. Everything in a tab must fit or scroll inside it. */
private val PanelHeight = 193.dp

/**
 * Design B: a fixed band (poster, title, facts, score) that never scrolls, and a tab bar
 * whose panel holds the platforms, the cast or the synopsis. Nothing scrolls the screen,
 * so no text can end up out of reach of the remote.
 */
@Composable
private fun DetailContent(
    details: MediaDetails,
    isSeries: Boolean,
    onOpenSeasons: () -> Unit,
    resolveTitleUrl: suspend (StreamingService) -> String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var notice by remember { mutableStateOf<String?>(null) }
    var opening by remember { mutableStateOf(false) }

    // One place for every "leave to another app" action, so they share the notice line.
    val open: (StreamingService, suspend () -> String?) -> Unit = { service, link ->
        if (!opening) {
            opening = true
            scope.launch {
                notice = "Abriendo ${service.name}…"
                val result = AppLauncher.open(context, service, link())
                notice = when (result) {
                    is LaunchResult.Opened -> null
                    is LaunchResult.OpenedStore ->
                        "${result.service.name} no está instalada: abrimos su ficha en Play Store."
                    is LaunchResult.Failed ->
                        "No pudimos abrir ${result.serviceName}. Instalala desde Play Store."
                }
                opening = false
            }
        }
    }

    // The selected tab follows the focus on the tab bar (TV Material's behaviour).
    var tab by remember { mutableIntStateOf(TAB_WHERE) }
    // A notice belongs to the press that caused it; it must not follow the user to another tab.
    LaunchedEffect(tab) { notice = null }
    val tabFocus = remember { List(Tabs.size) { FocusRequester() } }

    // Start with the remote on the first platform so one press of OK opens it. Kept up here,
    // above the tabs, so coming back to "Dónde ver" does not pull the focus out of the tab bar.
    // Coming back from "Temporadas y episodios" rebuilds this screen: the remote returns to
    // that button instead of jumping to the first platform.
    val firstPlatform = remember { FocusRequester() }
    val seasonsButton = remember { FocusRequester() }
    var backFromSeasons by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching { (if (backFromSeasons) seasonsButton else firstPlatform).requestFocus() }
        backFromSeasons = false
    }

    val providers = details.watchProviders?.results?.get(TmdbRepository.REGION)
    val groups = providerGroups(providers)

    Box(modifier = Modifier.fillMaxSize()) {
        TitleBackdrop(details.backdropPath)
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = ScreenPadding, vertical = ScreenPaddingVertical)) {
            Band(details, isSeries)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TabRow(
                    selectedTabIndex = tab,
                    // Coming back up from the panel lands on the open tab, never on a neighbour
                    // that would swap the panel under the user.
                    modifier = Modifier.focusRestorer(tabFocus[tab]),
                    containerColor = Color.Transparent,
                    separator = { Spacer(Modifier.width(6.dp)) },
                    indicator = { positions, rowHasFocus -> TabIndicator(positions.getOrNull(tab), rowHasFocus) },
                ) {
                    Tabs.forEachIndexed { index, label ->
                        Tab(
                            selected = index == tab,
                            onFocus = { tab = index },
                            modifier = Modifier.focusRequester(tabFocus[index]),
                            colors = cinematikTabColors(),
                        ) {
                            Text(label, style = Type.Title, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    details.trailerKey?.let { key ->
                        ActionButton("Ver tráiler", Glyphs.Play, onClick = {
                            open(ProviderCatalog.youtube) { ProviderCatalog.trailerUrl(key) }
                        })
                    }
                    if (isSeries && details.seasons.isNotEmpty()) {
                        ActionButton(
                            text = "Temporadas y episodios",
                            icon = Glyphs.Seasons,
                            onClick = {
                                backFromSeasons = true
                                onOpenSeasons()
                            },
                            modifier = Modifier.focusRequester(seasonsButton),
                        )
                    }
                }
            }
            Divider(Modifier.fillMaxWidth())
            // Status line: notices ("Abriendo…", "no está instalada…") win over the tab's hint.
            Text(
                // `groups` always carries the "other apps" shortcuts, so emptiness is asked of
                // the real availability data.
                text = notice ?: hintFor(tab, providers == null || providers.isEmpty),
                style = Type.Meta,
                color = if (notice != null) Palette.Accent else Palette.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().height(32.dp).padding(top = 8.dp),
            )
            Box(modifier = Modifier.fillMaxWidth().height(PanelHeight)) {
                when (tab) {
                    TAB_WHERE -> WhereToWatch(
                        groups = groups,
                        firstPlatform = firstPlatform,
                        onNotice = { notice = it },
                        onOpen = { service -> open(service) { resolveTitleUrl(service) } },
                    )
                    1 -> CastPanel(details.cast)
                    else -> SynopsisPanel(details, isSeries)
                }
            }
            Spacer(Modifier.weight(1f))
            Attribution(showJustWatch = true)
        }
    }
}

private fun hintFor(tab: Int, noProviders: Boolean): String = when {
    tab != TAB_WHERE -> ""
    noProviders -> "No figura en ninguna plataforma en Argentina por ahora."
    else -> "OK abre la app. Borde fino: solo informativa. Borde punteado: no confirmamos que esté."
}

/** Poster, title, facts and score: always on screen, whatever tab is open. */
@Composable
private fun Band(details: MediaDetails, isSeries: Boolean) {
    Row(modifier = Modifier.height(180.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        AsyncImage(
            model = TmdbImages.poster(details.posterPath),
            contentDescription = details.displayTitle,
            contentScale = ContentScale.Crop,
            modifier = Modifier.width(120.dp).fillMaxHeight().clip(PosterShape).background(Palette.Surface),
        )
        Column(modifier = Modifier.width(560.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(details.displayTitle, style = Type.Display, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                facts(details, isSeries).forEach { Chip(it) }
            }
            UserScore(details.voteAverage, details.voteCount)
            details.tagline?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = Type.Tagline, color = Palette.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun facts(details: MediaDetails, isSeries: Boolean): List<String> = listOfNotNull(
    details.year,
    if (isSeries) null else Formats.runtime(details.runtime),
    details.numberOfSeasons?.takeIf { isSeries }?.let { if (it == 1) "1 temporada" else "$it temporadas" },
    details.numberOfEpisodes?.takeIf { isSeries }?.let { if (it == 1) "1 episodio" else "$it episodios" },
) + details.genres.take(2).map { it.name }

@Composable
private fun Chip(text: String) {
    Box(
        modifier = Modifier.height(26.dp).border(1.dp, Palette.Outline, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Type.Meta.copy(fontWeight = FontWeight.Bold), color = Palette.TextSecondary, maxLines = 1)
    }
}

private enum class PlatformKind { Open, Info, Shortcut }

private data class PlatformItem(
    val key: String,
    val name: String,
    val logoPath: String?,
    val kind: PlatformKind,
    val service: StreamingService?,
)

private data class PlatformGroup(val label: String, val items: List<PlatformItem>)

/** Availability groups in a fixed order, empty ones dropped; shortcuts always last. */
private fun providerGroups(providers: CountryProviders?): List<PlatformGroup> {
    val available = if (providers == null) emptyList() else listOf(
        "SUSCRIPCIÓN" to providers.flatrate,
        "GRATIS" to providers.free,
        "GRATIS CON PUBLICIDAD" to providers.ads,
        "ALQUILER" to providers.rent,
        "COMPRA" to providers.buy,
    ).filter { it.second.isNotEmpty() }.map { (label, entries) ->
        PlatformGroup(label, entries.map { entry ->
            val service = ProviderCatalog.forProvider(entry.providerId)
            PlatformItem(
                key = "$label-${entry.providerId}",
                name = entry.providerName,
                logoPath = entry.logoPath,
                kind = if (service != null) PlatformKind.Open else PlatformKind.Info,
                service = service,
            )
        })
    }
    // Shortcuts carry no availability claim: we only know how to open these apps.
    val shortcuts = PlatformGroup(
        "OTRAS APPS",
        ProviderCatalog.shortcuts.map { PlatformItem("shortcut-${it.name}", "Abrir ${it.name}", null, PlatformKind.Shortcut, it) },
    )
    return available + shortcuts
}

private val ColumnWidth = 196.dp

/**
 * One column per group. Plain (non-lazy) layouts: the first tile exists as soon as the
 * screen does, so the initial focus request cannot miss it. A long group scrolls inside
 * its own column; more than four groups scroll sideways.
 */
@Composable
private fun WhereToWatch(
    groups: List<PlatformGroup>,
    firstPlatform: FocusRequester,
    onNotice: (String) -> Unit,
    onOpen: (StreamingService) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        groups.forEachIndexed { groupIndex, group ->
            Column(modifier = Modifier.width(ColumnWidth).fillMaxHeight()) {
                Text(group.label, style = Type.Label, color = Palette.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    group.items.forEachIndexed { index, item ->
                        PlatformTile(
                            item = item,
                            modifier = if (groupIndex == 0 && index == 0) Modifier.focusRequester(firstPlatform) else Modifier,
                            onClick = {
                                val service = item.service
                                if (service == null) {
                                    onNotice("Todavía no sabemos abrir ${item.name} desde acá: buscala en tu TV.")
                                } else {
                                    onOpen(service)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * One composable for every kind and state; only colours and the outline change, so the
 * focused node is never replaced. Openable: filled + arrow. Informational: thin outline.
 * Shortcut: dashed outline, "No confirmamos que esté".
 */
@Composable
private fun PlatformTile(item: PlatformItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val filled = item.kind == PlatformKind.Open
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        modifier = modifier
            .width(ColumnWidth)
            .height(54.dp)
            .drawBehind {
                if (item.kind == PlatformKind.Shortcut && !focused) {
                    val stroke = 1.5.dp.toPx()
                    drawRoundRect(
                        color = Palette.Outline,
                        cornerRadius = CornerRadius(10.dp.toPx()),
                        style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                    )
                }
            },
        shape = ClickableSurfaceDefaults.shape(ButtonShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (filled) Palette.Surface else Color.Transparent,
            contentColor = if (filled) Palette.TextPrimary else Palette.TextSecondary,
            focusedContainerColor = Palette.Accent,
            focusedContentColor = Palette.AccentInk,
            pressedContainerColor = Palette.Accent,
            pressedContentColor = Palette.AccentInk,
        ),
        border = ClickableSurfaceDefaults.border(
            border = if (item.kind == PlatformKind.Info) Border(BorderStroke(1.5.dp, Palette.Outline), shape = ButtonShape) else Border.None,
            focusedBorder = Border.None,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(start = 10.dp, end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val logo = TmdbImages.logo(item.logoPath)
            if (logo != null) {
                AsyncImage(model = logo, contentDescription = null, modifier = Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)))
            } else {
                Box(modifier = Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                    Icon(Glyphs.App, contentDescription = null, modifier = Modifier.size(22.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                val sub = when (item.kind) {
                    PlatformKind.Open -> null
                    PlatformKind.Info -> "Solo informativa"
                    PlatformKind.Shortcut -> "Sin confirmar"
                }
                // Without a second line the name may take two ("Amazon Prime Video").
                Text(item.name, style = Type.Strong, maxLines = if (sub == null) 2 else 1, overflow = TextOverflow.Ellipsis)
                if (sub != null) {
                    Text(sub, style = Type.Small.copy(fontWeight = FontWeight.Bold), color = LocalContentColor.current.copy(alpha = 0.8f), maxLines = 1)
                }
            }
            when (item.kind) {
                PlatformKind.Open -> Icon(Glyphs.Open, contentDescription = null, modifier = Modifier.size(16.dp))
                PlatformKind.Info -> Icon(Glyphs.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                PlatformKind.Shortcut -> Unit
            }
        }
    }
}

/** A row of photos the remote can walk through; the row scrolls sideways with the focus. */
@Composable
private fun CastPanel(cast: List<CastMember>) {
    if (cast.isEmpty()) {
        Text("TMDB no tiene datos de reparto para este título.", style = Type.Body, color = Palette.TextSecondary)
        return
    }
    LazyRow(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(cast.take(20)) { member -> CastCard(member) }
    }
}

/** Focusable only so the remote can scroll the row; a person has nowhere to go yet. */
@Composable
private fun CastCard(member: CastMember) {
    Column(modifier = Modifier.width(128.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(
            onClick = {},
            modifier = Modifier.width(128.dp).height(128.dp),
            shape = CardDefaults.shape(PosterShape),
            colors = CardDefaults.colors(containerColor = Palette.SurfaceHigh),
            border = CardDefaults.border(focusedBorder = Border(BorderStroke(3.dp, Palette.Accent), shape = PosterShape)),
            scale = CardDefaults.scale(focusedScale = 1.06f),
        ) {
            val photo = TmdbImages.profile(member.profilePath)
            if (photo != null) {
                AsyncImage(model = photo, contentDescription = member.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(initials(member.name), style = Type.Headline, color = Palette.TextTertiary)
                }
            }
        }
        Column {
            Text(member.name, style = Type.Strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(member.character?.takeIf { it.isNotBlank() } ?: " ", style = Type.Meta, color = Palette.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun initials(name: String): String =
    name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }

/**
 * Nothing here takes the focus, so nothing may be cut off: the synopsis shrinks to fit
 * its box instead of overflowing out of reach.
 */
@Composable
private fun SynopsisPanel(details: MediaDetails, isSeries: Boolean) {
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
        Column(modifier = Modifier.width(600.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            details.tagline?.takeIf { it.isNotBlank() }?.let {
                BasicText(
                    text = it,
                    style = Type.Tagline.copy(color = Palette.TextSecondary, fontSize = 16.sp, lineHeight = 1.4.em),
                    maxLines = 2,
                    autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 16.sp, stepSize = 0.5.sp),
                )
            }
            BasicText(
                text = details.overview?.takeIf { it.isNotBlank() } ?: "Sin sinopsis en español.",
                style = Type.BodyLarge.copy(color = Palette.TextPrimary, fontSize = 17.sp, lineHeight = 1.5.em),
                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 17.sp, stepSize = 0.5.sp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val people = if (isSeries) details.createdBy.map { it.name } else details.directors
            if (people.isNotEmpty()) Credit(if (isSeries) "CREADA POR" else "DIRECCIÓN", people.joinToString(", "))
            if (details.genres.isNotEmpty()) Credit("GÉNERO", details.genres.joinToString(", ") { it.name })
            details.displayOriginalTitle?.takeIf { it != details.displayTitle }?.let { Credit("TÍTULO ORIGINAL", it) }
        }
    }
}

@Composable
private fun Credit(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = Type.Label, color = Palette.TextTertiary)
        Text(value, style = Type.BodyLarge.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
