package com.cinematik.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Tab
import androidx.tv.material3.TabRow
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.cinematik.app.data.Episode
import com.cinematik.app.data.MediaType
import com.cinematik.app.data.SeasonSummary
import com.cinematik.app.data.TmdbImages
import com.cinematik.app.data.TmdbRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class SeasonsState(
    val title: String,
    val backdropPath: String?,
    val seasons: List<SeasonSummary>,
    val selected: Int,
    val episodes: Loadable<List<Episode>>,
)

class SeasonsViewModel(private val repository: TmdbRepository, private val tvId: Int) : ViewModel() {

    private val _state = MutableStateFlow<Loadable<SeasonsState>>(Loadable.Loading)
    val state: StateFlow<Loadable<SeasonsState>> = _state

    private var episodesJob: Job? = null

    init {
        load()
    }

    fun load() {
        _state.value = Loadable.Loading
        viewModelScope.launch {
            try {
                val details = repository.details(MediaType.TV, tvId)
                // "Specials" (season 0) go last: people come here for the numbered seasons.
                val seasons = details.seasons.sortedBy { if (it.seasonNumber == 0) Int.MAX_VALUE else it.seasonNumber }
                val first = seasons.firstOrNull()
                _state.value = Loadable.Ready(
                    SeasonsState(details.displayTitle, details.backdropPath, seasons, first?.seasonNumber ?: 0, Loadable.Loading),
                )
                if (first != null) select(first.seasonNumber)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.value = Loadable.Failed(errorMessage(error))
            }
        }
    }

    fun select(seasonNumber: Int) {
        val current = (_state.value as? Loadable.Ready)?.value ?: return
        _state.value = Loadable.Ready(current.copy(selected = seasonNumber, episodes = Loadable.Loading))
        episodesJob?.cancel()
        episodesJob = viewModelScope.launch {
            val episodes = try {
                Loadable.Ready(repository.season(tvId, seasonNumber).episodes)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Loadable.Failed(errorMessage(error))
            }
            (_state.value as? Loadable.Ready)?.value?.let { latest ->
                if (latest.selected == seasonNumber) _state.value = Loadable.Ready(latest.copy(episodes = episodes))
            }
        }
    }
}

@Composable
fun SeasonsScreen(viewModel: SeasonsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (val current = state) {
        Loadable.Loading -> CenteredMessage("Cargando…")
        is Loadable.Failed -> CenteredMessage(current.message, "Reintentar", viewModel::load)
        is Loadable.Ready -> SeasonsContent(current.value, viewModel::select)
    }
}

/**
 * Design B: seasons as tabs (moving along them loads that season), the season's episodes
 * in a row below, and the focused episode's synopsis under the row.
 */
@Composable
private fun SeasonsContent(state: SeasonsState, onSelect: (Int) -> Unit) {
    val tabFocus = remember(state.seasons) { state.seasons.map { FocusRequester() } }
    val firstEpisode = remember { FocusRequester() }
    val firstSeason = state.seasons.firstOrNull()?.seasonNumber
    val selectedIndex = state.seasons.indexOfFirst { it.seasonNumber == state.selected }.coerceAtLeast(0)

    // The remote starts on the season tabs so it is never lost while episodes load; the
    // first time episodes arrive (and the user is still on the first season) it moves
    // down to the first one, the way the design opens.
    var movedToEpisodes by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { tabFocus.getOrNull(selectedIndex)?.requestFocus() } }
    val episodesReady = (state.episodes as? Loadable.Ready)?.value?.isNotEmpty() == true
    LaunchedEffect(episodesReady) {
        if (episodesReady && !movedToEpisodes && state.selected == firstSeason) {
            movedToEpisodes = true
            withFrameNanos { }
            runCatching { firstEpisode.requestFocus() }
        }
    }

    var focusedEpisode by remember(state.selected) { mutableStateOf<Episode?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        TitleBackdrop(state.backdropPath, alpha = 0.55f)
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = ScreenPadding, vertical = ScreenPaddingVertical)) {
            Text(state.title, style = Type.Display, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Temporadas y episodios", style = Type.BodyLarge, color = Palette.TextSecondary)
            Spacer(Modifier.height(14.dp))
            TabRow(
                selectedTabIndex = selectedIndex,
                // Coming back up from the episodes lands on the season being shown.
                modifier = Modifier.focusRestorer(tabFocus.getOrElse(selectedIndex) { FocusRequester.Default }),
                containerColor = Color.Transparent,
                separator = { Spacer(Modifier.width(6.dp)) },
                indicator = { positions, rowHasFocus -> TabIndicator(positions.getOrNull(selectedIndex), rowHasFocus) },
            ) {
                state.seasons.forEachIndexed { index, season ->
                    Tab(
                        selected = index == selectedIndex,
                        // Same Tab in every state; only colours change, so the focus never jumps.
                        onFocus = { if (season.seasonNumber != state.selected) onSelect(season.seasonNumber) },
                        modifier = Modifier.focusRequester(tabFocus[index]),
                        colors = cinematikTabColors(),
                    ) {
                        Text(seasonLabel(season), style = Type.Title, maxLines = 1, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
            }
            Divider(Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            when (val episodes = state.episodes) {
                Loadable.Loading -> PanelMessage("Cargando episodios…")
                is Loadable.Failed -> PanelMessage(episodes.message)
                is Loadable.Ready -> if (episodes.value.isEmpty()) {
                    PanelMessage("Todavía no hay episodios cargados para esta temporada.")
                } else {
                    EpisodeRow(episodes.value, firstEpisode, onFocused = { focusedEpisode = it })
                    EpisodeDetail(focusedEpisode ?: episodes.value.first(), Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PanelMessage(text: String) {
    Text(text, style = Type.BodyLarge, color = Palette.TextSecondary, modifier = Modifier.padding(top = 24.dp))
}

@Composable
private fun EpisodeRow(episodes: List<Episode>, firstEpisode: FocusRequester, onFocused: (Episode) -> Unit) {
    LazyRow(
        // Room for the focused card's zoom and border, which would otherwise be clipped.
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        itemsIndexed(episodes, key = { _, it -> it.episodeNumber }) { index, episode ->
            EpisodeCard(
                episode = episode,
                modifier = if (index == 0) Modifier.focusRequester(firstEpisode) else Modifier,
                onFocused = { onFocused(episode) },
            )
        }
    }
}

private val StillShape = RoundedCornerShape(10.dp)

/** Focusable so the remote can walk the season and read each synopsis below. */
@Composable
private fun EpisodeCard(episode: Episode, modifier: Modifier, onFocused: () -> Unit) {
    Column(modifier = Modifier.width(196.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(
            onClick = {},
            modifier = modifier.width(196.dp).height(110.dp).onFocusChanged { if (it.isFocused) onFocused() },
            shape = CardDefaults.shape(StillShape),
            colors = CardDefaults.colors(containerColor = Palette.SurfaceHigh),
            border = CardDefaults.border(focusedBorder = Border(BorderStroke(3.dp, Palette.Accent), shape = StillShape)),
            scale = CardDefaults.scale(focusedScale = 1.05f),
        ) {
            Box(Modifier.fillMaxSize()) {
                AsyncImage(
                    model = TmdbImages.still(episode.stillPath),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Text(
                    text = episode.episodeNumber.toString(),
                    style = Type.Strong,
                    color = Palette.TextPrimary,
                    modifier = Modifier.padding(8.dp)
                        .background(Palette.Background.copy(alpha = 0.8f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Column {
            Text(episode.name.orEmpty(), style = Type.Strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(episodeMeta(episode), style = Type.Small, color = Palette.TextTertiary, maxLines = 1)
        }
    }
}

/** Nothing here takes the focus, so the synopsis shrinks to fit rather than run off screen. */
@Composable
private fun EpisodeDetail(episode: Episode, modifier: Modifier) {
    Column(modifier = modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("EPISODIO ${episode.episodeNumber}", style = Type.Label, color = Palette.Accent)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(episode.name.orEmpty(), style = Type.Headline.copy(fontSize = 24.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Text(episodeMeta(episode), style = Type.Meta, color = Palette.TextSecondary, maxLines = 1, modifier = Modifier.padding(bottom = 4.dp))
        }
        BasicText(
            text = episode.overview?.takeIf { it.isNotBlank() } ?: "Sin sinopsis en español.",
            style = Type.BodyLarge.copy(color = Palette.TextSecondary, lineHeight = 1.5.em),
            autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 16.sp, stepSize = 0.5.sp),
            modifier = Modifier.width(900.dp).weight(1f),
        )
    }
}

private fun episodeMeta(episode: Episode): String =
    listOfNotNull(Formats.date(episode.airDate), Formats.runtime(episode.runtime?.takeIf { it > 0 }))
        .joinToString("  ·  ")

private fun seasonLabel(season: SeasonSummary): String {
    val name = season.name?.takeIf { it.isNotBlank() } ?: "Temporada ${season.seasonNumber}"
    return season.episodeCount?.let { "$name · $it" } ?: name
}
