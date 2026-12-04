package com.cinematik.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.cinematik.app.data.MediaSummary
import com.cinematik.app.data.MediaType
import com.cinematik.app.data.TmdbImages
import com.cinematik.app.data.TmdbRepository
import com.cinematik.app.data.interleave
import com.cinematik.app.providers.ProviderCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class HomeRow(val title: String, val items: List<MediaSummary>)

class HomeViewModel(private val repository: TmdbRepository) : ViewModel() {

    private val _state = MutableStateFlow<Loadable<List<HomeRow>>>(Loadable.Loading)
    val state: StateFlow<Loadable<List<HomeRow>>> = _state

    init {
        load()
    }

    /**
     * A platform row is an extra: if TMDB fails for one, the home screen still opens and
     * that row is simply left out (empty rows are dropped below).
     */
    private suspend fun popularOn(providerId: Int): List<MediaSummary> = coroutineScope {
        val lists = MediaType.entries.map { type ->
            async {
                try {
                    // An extra must not hold the whole home screen hostage to a hung request.
                    withTimeoutOrNull(PLATFORM_ROW_TIMEOUT_MS) { repository.popularOn(providerId, type) }.orEmpty()
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }
        interleave(lists.map { it.await() }, PLATFORM_ROW_SIZE)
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
                    val platforms = ProviderCatalog.featured.map { (service, providerId) ->
                        async { HomeRow("Popular en ${service.name}", popularOn(providerId)) }
                    }
                    listOf(
                        HomeRow("Tendencias de la semana", trending.await()),
                        HomeRow("En cines", nowPlaying.await()),
                        HomeRow("Películas populares", movies.await()),
                        HomeRow("Series populares", series.await()),
                    ) + platforms.map { it.await() }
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

/** Titles per platform row: its most popular movies and series, alternated. */
private const val PLATFORM_ROW_SIZE = 20
private const val PLATFORM_ROW_TIMEOUT_MS = 4_000L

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
        is Loadable.Ready -> if (current.value.isEmpty()) {
            CenteredMessage("TMDB no devolvió títulos. Probá de nuevo en un rato.", "Reintentar", viewModel::load)
        } else {
            HomeContent(current.value, onSearch, onSelect)
        }
    }
}

/** What the highlight at the top shows: the poster under the focus and the row it is in. */
private data class Highlight(val item: MediaSummary, val rowTitle: String)

/** Where the rows start; the highlight owns everything above. */
private val RowsTop = 300.dp

@Composable
private fun HomeContent(rows: List<HomeRow>, onSearch: () -> Unit, onSelect: (MediaSummary) -> Unit) {
    // "row:item" of the last focused poster, kept across a trip to a title page and back.
    var focusKey by rememberSaveable { mutableStateOf("0:0") }
    // Read once: comparing every poster against a live value would recompose them all on each key press.
    val restoreKey = remember { focusKey }
    val restoreFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }

    val highlight = remember {
        val (row, item) = restoreKey.split(":").map { it.toIntOrNull() ?: 0 }
        val home = rows.getOrNull(row) ?: rows.first()
        mutableStateOf(Highlight(home.items.getOrNull(item) ?: home.items.first(), home.title))
    }

    LaunchedEffect(Unit) {
        withFrameNanos { } // let the lazy rows place their first items
        runCatching { restoreFocus.requestFocus() }
    }

    val listState = rememberLazyListState()
    // Rows keep the platform's sideways scrolling; only the vertical list pivots.
    val rowScrolling = LocalBringIntoViewSpec.current
    val rowTitleSpace = with(LocalDensity.current) { RowTitleSpace.toPx() }
    val pinFocusedRow = remember(rowTitleSpace) { PinToTop(rowTitleSpace) }
    Box(modifier = Modifier.fillMaxSize()) {
        HomeHighlight(highlight)
        Wordmark(modifier = Modifier.padding(start = ScreenPadding, top = ScreenPaddingVertical))
        ActionButton(
            text = "Buscar",
            icon = Glyphs.Search,
            onClick = onSearch,
            modifier = Modifier.align(Alignment.TopEnd)
                .padding(end = ScreenPadding, top = ScreenPaddingVertical)
                .focusRequester(searchFocus),
        )
        CompositionLocalProvider(LocalBringIntoViewSpec provides pinFocusedRow) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(top = RowsTop),
            contentPadding = PaddingValues(bottom = ScreenPaddingVertical),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(rows, key = { _, row -> row.title }) { rowIndex, row ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(row.title, style = Type.Title, modifier = Modifier.padding(horizontal = ScreenPadding))
                    CompositionLocalProvider(LocalBringIntoViewSpec provides rowScrolling) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        itemsIndexed(row.items, key = { _, it -> "${it.mediaType}-${it.id}" }) { index, item ->
                            val key = "$rowIndex:$index"
                            PosterCard(
                                item = item,
                                onClick = { onSelect(item) },
                                modifier = Modifier
                                    // "Buscar" sits far to the right: geometry alone would not reach it.
                                    .then(if (rowIndex == 0) Modifier.focusProperties { up = searchFocus } else Modifier)
                                    .then(if (key == restoreKey) Modifier.focusRequester(restoreFocus) else Modifier),
                                onFocused = {
                                    focusKey = key
                                    highlight.value = Highlight(item, row.title)
                                },
                            )
                        }
                    }
                    }
                    // The notice rides with the last row: a separate item below it could never
                    // scroll into view, since nothing after it takes the focus.
                    if (rowIndex == rows.lastIndex) {
                        Attribution(modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp))
                    }
                }
            }
        }
        }
    }
}

/** Title and padding above a row's posters, kept on screen when the row is pinned. */
private val RowTitleSpace = 36.dp

/**
 * Scrolls the list so the focused row sits right under the highlight, the way TV home
 * screens move. Without it the previous row peeks out cut in half under the highlight,
 * and the notice under the last row stays below the screen edge.
 */
private class PinToTop(private val titleSpace: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        offset - titleSpace
}

/**
 * The top of the screen follows the focused poster. Only this composable reads the
 * highlight, so moving along a row redraws it and nothing else. The text changes at
 * once; the backdrop waits until the remote rests on a poster, to spare the network.
 */
@Composable
private fun HomeHighlight(highlight: MutableState<Highlight>) {
    val current = highlight.value
    var backdrop by remember { mutableStateOf(current.item.backdropPath) }
    LaunchedEffect(current.item.id) {
        delay(BACKDROP_DELAY_MS)
        backdrop = current.item.backdropPath
    }
    val context = LocalContext.current
    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.align(Alignment.TopEnd).width(680.dp).height(383.dp)) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(TmdbImages.backdrop(backdrop)).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        0f to Palette.Background,
                        0.4f to Palette.Background.copy(alpha = 0.55f),
                        0.75f to Color.Transparent,
                    ),
                ),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Palette.Background.copy(alpha = 0.35f),
                        0.3f to Color.Transparent,
                        0.55f to Color.Transparent,
                        1f to Palette.Background,
                    ),
                ),
            )
        }
        Column(
            modifier = Modifier.padding(start = ScreenPadding, top = 80.dp).width(620.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val kind = when (MediaType.fromPath(current.item.mediaType)) {
                MediaType.TV -> "SERIE"
                MediaType.MOVIE -> "PELÍCULA"
                null -> null
            }
            Text(
                text = listOfNotNull(current.rowTitle.uppercase(), kind).joinToString(" · "),
                style = Type.Label.copy(letterSpacing = Type.Label.letterSpacing * 1.5f),
                color = Palette.Accent,
                maxLines = 1,
            )
            // One line that shrinks for long titles: a second line would push the synopsis
            // into the rows below.
            BasicText(
                text = current.item.displayTitle,
                style = Type.Display.copy(color = Palette.TextPrimary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 22.sp, maxFontSize = 34.sp, stepSize = 1.sp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                ScoreRing(current.item.voteAverage, 44.dp)
                Text(
                    text = listOfNotNull(current.item.year, "Puntuación de usuarios").joinToString("  ·  "),
                    style = Type.Body,
                    color = Palette.TextSecondary,
                )
            }
            current.item.overview?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = Type.Body, color = Palette.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(460.dp))
            }
        }
    }
}

private const val BACKDROP_DELAY_MS = 300L
