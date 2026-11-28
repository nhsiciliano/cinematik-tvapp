package com.cinematik.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.cinematik.app.data.MediaSummary
import com.cinematik.app.data.TmdbRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SearchViewModel(private val repository: TmdbRepository) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    private val _results = MutableStateFlow<Loadable<List<MediaSummary>>>(Loadable.Ready(emptyList()))
    val results: StateFlow<Loadable<List<MediaSummary>>> = _results

    private var searchJob: Job? = null

    fun onQueryChange(text: String) {
        _query.value = text
        searchJob?.cancel()
        val trimmed = text.trim()
        if (trimmed.length < MIN_QUERY_LENGTH) {
            _results.value = Loadable.Ready(emptyList())
            return
        }
        searchJob = viewModelScope.launch {
            delay(DEBOUNCE_MS)
            _results.value = Loadable.Loading
            _results.value = try {
                Loadable.Ready(repository.search(trimmed))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Loadable.Failed(errorMessage(error))
            }
        }
    }

    private companion object {
        const val MIN_QUERY_LENGTH = 2
        const val DEBOUNCE_MS = 400L
    }
}

private const val RESULT_COLUMNS = 7

@Composable
fun SearchScreen(viewModel: SearchViewModel, onSelect: (MediaSummary) -> Unit) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val fieldFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val firstResultFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { fieldFocus.requestFocus() }

    Column(
        modifier = Modifier.fillMaxSize().padding(top = 27.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BasicTextField(
            value = query,
            onValueChange = viewModel::onQueryChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.titleLarge.copy(color = Palette.TextPrimary),
            cursorBrush = SolidColor(Palette.Accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ScreenPadding)
                .focusRequester(fieldFocus)
                // A text field keeps D-pad down for its own cursor, which would trap the
                // remote inside it; hand the key to the focus system instead.
                .onPreviewKeyEvent { event ->
                    if (event.key == Key.DirectionDown) {
                        if (event.type == KeyEventType.KeyDown) {
                            // Land on the first result; fall back to plain "down" if there is none.
                            val landed = runCatching { firstResultFocus.requestFocus() }.getOrDefault(false)
                            if (!landed) focusManager.moveFocus(FocusDirection.Down)
                        }
                        true
                    } else {
                        false
                    }
                }
                .background(Palette.Surface, RoundedCornerShape(12.dp))
                .border(2.dp, Palette.Accent, RoundedCornerShape(12.dp))
                .padding(horizontal = 20.dp, vertical = 14.dp),
            decorationBox = { field ->
                Box {
                    if (query.isEmpty()) {
                        Text(
                            text = "Buscá una película o serie",
                            style = MaterialTheme.typography.titleLarge,
                            color = Palette.TextSecondary,
                        )
                    }
                    field()
                }
            },
        )

        when (val current = results) {
            Loadable.Loading -> CenteredMessage("Buscando…")
            is Loadable.Failed -> CenteredMessage(current.message)
            is Loadable.Ready -> when {
                current.value.isNotEmpty() -> LazyVerticalGrid(
                    columns = GridCells.Fixed(RESULT_COLUMNS),
                    contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    itemsIndexed(current.value, key = { _, it -> "${it.mediaType}-${it.id}" }) { index, item ->
                        PosterCard(
                            item = item,
                            onClick = { onSelect(item) },
                            modifier = if (index == 0) Modifier.focusRequester(firstResultFocus) else Modifier,
                        )
                    }
                }
                query.trim().length >= 2 -> CenteredMessage("No encontramos resultados para “${query.trim()}”.")
                else -> CenteredMessage("Escribí al menos dos letras para buscar.")
            }
        }
    }
}
