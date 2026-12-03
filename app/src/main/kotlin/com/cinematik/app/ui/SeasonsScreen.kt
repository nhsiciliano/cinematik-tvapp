package com.cinematik.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.MaterialTheme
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
                    SeasonsState(details.displayTitle, seasons, first?.seasonNumber ?: 0, Loadable.Loading),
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

@Composable
private fun SeasonsContent(state: SeasonsState, onSelect: (Int) -> Unit) {
    val firstSeason = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstSeason.requestFocus() } }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = ScreenPadding, vertical = 27.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = state.title,
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            LazyColumn(
                modifier = Modifier.width(230.dp),
                contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(state.seasons, key = { _, it -> it.seasonNumber }) { index, season ->
                    // One button type for both states: swapping composables on selection
                    // would destroy the focused element and strand the remote.
                    val selected = season.seasonNumber == state.selected
                    Button(
                        onClick = { onSelect(season.seasonNumber) },
                        colors = ButtonDefaults.colors(
                            containerColor = if (selected) Palette.Accent.copy(alpha = 0.35f) else Palette.Surface,
                            contentColor = Palette.TextPrimary,
                        ),
                        modifier = Modifier.fillMaxWidth()
                            .then(if (index == 0) Modifier.focusRequester(firstSeason) else Modifier),
                    ) {
                        Text(seasonLabel(season), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            when (val episodes = state.episodes) {
                Loadable.Loading -> CenteredMessage("Cargando episodios…")
                is Loadable.Failed -> CenteredMessage(episodes.message)
                is Loadable.Ready -> if (episodes.value.isEmpty()) {
                    CenteredMessage("Todavía no hay episodios cargados para esta temporada.")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 8.dp, horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(episodes.value, key = { it.episodeNumber }) { episode -> EpisodeRow(episode) }
                    }
                }
            }
        }
    }
}

/** Focusable only so the remote can scroll the list; an episode has nowhere to go yet. */
@Composable
private fun EpisodeRow(episode: Episode) {
    Card(onClick = {}, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AsyncImage(
                model = TmdbImages.still(episode.stillPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(150.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "${episode.episodeNumber}. ${episode.name.orEmpty()}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(
                        episode.airDate?.takeIf { it.isNotBlank() },
                        episode.runtime?.takeIf { it > 0 }?.let { "$it min" },
                    ).joinToString("  ·  "),
                    style = MaterialTheme.typography.labelMedium,
                    color = Palette.TextSecondary,
                )
                Text(
                    text = episode.overview?.takeIf { it.isNotBlank() } ?: "Sin sinopsis en español.",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun seasonLabel(season: SeasonSummary): String {
    val name = season.name?.takeIf { it.isNotBlank() } ?: "Temporada ${season.seasonNumber}"
    return season.episodeCount?.let { "$name ($it)" } ?: name
}
