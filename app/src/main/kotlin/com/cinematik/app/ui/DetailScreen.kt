package com.cinematik.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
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
import java.util.Locale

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
            showSeasons = viewModel.type == MediaType.TV && current.value.seasons.isNotEmpty(),
            onOpenSeasons = onOpenSeasons,
            resolveTitleUrl = viewModel::titleUrl,
        )
    }
}

@Composable
private fun DetailContent(
    details: MediaDetails,
    showSeasons: Boolean,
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

    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = TmdbImages.backdrop(details.backdropPath),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(0.18f),
        )
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = ScreenPadding, vertical = 27.dp),
            horizontalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            AsyncImage(
                model = TmdbImages.poster(details.posterPath),
                contentDescription = details.displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(180.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(12.dp)),
            )
            // The information block stays put; only the platform list below it scrolls.
            // Nothing in the block is focusable, so if it scrolled away the remote could
            // never bring it back.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = details.displayTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = metaLine(details),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.TextSecondary,
                )
                details.tagline?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.Accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = details.overview?.takeIf { it.isNotBlank() } ?: "Sin sinopsis en español.",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(creditLine(details), castLine(details)).joinToString("  ·  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val trailerKey = details.trailerKey
                if (trailerKey != null || showSeasons) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (trailerKey != null) {
                            OutlinedButton(
                                onClick = { open(ProviderCatalog.youtube) { ProviderCatalog.trailerUrl(trailerKey) } },
                            ) { Text("Ver tráiler") }
                        }
                        if (showSeasons) {
                            OutlinedButton(onClick = onOpenSeasons) { Text("Temporadas y episodios") }
                        }
                    }
                }
                WhereToWatch(
                    providers = details.watchProviders?.results?.get(TmdbRepository.REGION),
                    notice = notice,
                    onNotice = { notice = it },
                    onOpen = { service -> open(service) { resolveTitleUrl(service) } },
                    modifier = Modifier.weight(1f),
                )
                Attribution(showJustWatch = true)
            }
        }
    }
}

@Composable
private fun WhereToWatch(
    providers: CountryProviders?,
    notice: String?,
    onNotice: (String) -> Unit,
    onOpen: (StreamingService) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Dónde verla en Argentina",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 6.dp),
        )
        val groups = if (providers == null) emptyList() else listOf(
            "Incluida en la suscripción" to providers.flatrate,
            "Gratis" to providers.free,
            "Gratis con publicidad" to providers.ads,
            "Alquiler" to providers.rent,
            "Compra" to providers.buy,
        ).filter { it.second.isNotEmpty() }

        // Kept above the list so it is on screen whichever row has the focus.
        val hint = if (groups.isEmpty()) {
            "No figura en ninguna plataforma en Argentina por ahora."
        } else {
            "Elegí una plataforma para abrir su app. Las de borde fino son solo informativas."
        }
        Text(
            text = notice ?: hint,
            style = MaterialTheme.typography.bodySmall,
            color = if (notice != null) Palette.Accent else Palette.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        // Start with the remote on the first platform so one press of OK opens it.
        val firstButton = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { firstButton.requestFocus() } }

        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            groups.forEachIndexed { groupIndex, (label, entries) ->
                ProviderRow(label) {
                    itemsIndexed(entries, key = { _, it -> it.providerId }) { index, entry ->
                        val service = ProviderCatalog.forProvider(entry.providerId)
                        ProviderButton(
                            name = entry.providerName,
                            logoPath = entry.logoPath,
                            canOpen = service != null,
                            modifier = if (groupIndex == 0 && index == 0) Modifier.focusRequester(firstButton) else Modifier,
                        ) {
                            if (service == null) {
                                onNotice("Todavía no sabemos abrir ${entry.providerName} desde acá: buscala en tu TV.")
                            } else {
                                onOpen(service)
                            }
                        }
                    }
                }
            }
            // Shortcuts carry no availability claim: we only know how to open these apps.
            ProviderRow("Otras apps (no sabemos si este título está ahí)") {
                items(ProviderCatalog.shortcuts, key = { it.name }) { service ->
                    ProviderButton(
                        name = "Abrir ${service.name}",
                        logoPath = null,
                        canOpen = true,
                        modifier = if (groups.isEmpty()) Modifier.focusRequester(firstButton) else Modifier,
                    ) { onOpen(service) }
                }
            }
        }
    }
}

@Composable
private fun ProviderRow(label: String, content: LazyListScope.() -> Unit) {
    Text(text = label, style = MaterialTheme.typography.labelMedium, color = Palette.TextSecondary)
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        // Room for the focused button to grow without being clipped by the row.
        contentPadding = PaddingValues(vertical = 6.dp, horizontal = 14.dp),
        content = content,
    )
}

@Composable
private fun ProviderButton(
    name: String,
    logoPath: String?,
    canOpen: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val content: @Composable () -> Unit = {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (logoPath != null) {
                AsyncImage(
                    model = TmdbImages.logo(logoPath),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)),
                )
            }
            Text(name)
        }
    }
    if (canOpen) {
        Button(onClick = onClick, modifier = modifier) { content() }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) { content() }
    }
}

private fun metaLine(details: MediaDetails): String = listOfNotNull(
    details.year,
    details.runtime?.takeIf { it > 0 }?.let { "${it / 60} h ${it % 60} min" },
    details.numberOfSeasons?.let { if (it == 1) "1 temporada" else "$it temporadas" },
    details.numberOfEpisodes?.let { "$it episodios" },
    details.genres.take(3).joinToString(", ") { it.name }.takeIf { it.isNotEmpty() },
    details.voteAverage?.takeIf { it > 0 }?.let { "★ " + String.format(Locale.US, "%.1f", it) },
).joinToString("  ·  ")

private fun creditLine(details: MediaDetails): String? {
    val directors = details.directors
    val creators = details.createdBy.map { it.name }
    return when {
        directors.isNotEmpty() -> "Dirección: " + directors.joinToString(", ")
        creators.isNotEmpty() -> "Creada por: " + creators.joinToString(", ")
        else -> null
    }
}

private fun castLine(details: MediaDetails): String? =
    details.credits?.cast.orEmpty().take(6).map { it.name }
        .takeIf { it.isNotEmpty() }
        ?.let { "Reparto: " + it.joinToString(", ") }
