package com.cinematik.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.cinematik.app.data.MediaSummary
import com.cinematik.app.data.MediaType
import com.cinematik.app.data.TmdbRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class HomeRow(val title: String, val items: List<MediaSummary>)

class HomeViewModel(private val repository: TmdbRepository) : ViewModel() {

    private val _state = MutableStateFlow<Loadable<List<HomeRow>>>(Loadable.Loading)
    val state: StateFlow<Loadable<List<HomeRow>>> = _state

    init {
        load()
    }

    fun load() {
        _state.value = Loadable.Loading
        viewModelScope.launch {
            _state.value = try {
                val rows = coroutineScope {
                    val trending = async { repository.trending() }
                    val nowPlaying = async { repository.nowPlaying() }
                    val movies = async { repository.popular(MediaType.MOVIE) }
                    val series = async { repository.popular(MediaType.TV) }
                    listOf(
                        HomeRow("Tendencias de la semana", trending.await()),
                        HomeRow("En cines", nowPlaying.await()),
                        HomeRow("Películas populares", movies.await()),
                        HomeRow("Series populares", series.await()),
                    )
                }
                Loadable.Ready(rows.filter { it.items.isNotEmpty() })
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Loadable.Failed(errorMessage(error))
            }
        }
    }
}

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onSearch: () -> Unit,
    onSelect: (MediaSummary) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    when (val current = state) {
        Loadable.Loading -> CenteredMessage("Cargando…")
        is Loadable.Failed -> CenteredMessage(current.message, "Reintentar", viewModel::load)
        is Loadable.Ready -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 27.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Cinematik",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Palette.Accent,
                    )
                    Button(onClick = onSearch) { Text("Buscar") }
                }
            }
            items(current.value, key = { it.title }) { row ->
                MediaRow(title = row.title, items = row.items, onSelect = onSelect)
            }
            item { Attribution(modifier = Modifier.padding(horizontal = ScreenPadding)) }
        }
    }
}
