package com.cinematik.app.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import androidx.activity.compose.BackHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import com.cinematik.app.data.GenreCatalog
import com.cinematik.app.data.GenreChoice
import com.cinematik.app.data.MediaType
import com.cinematik.app.providers.ProviderCatalog
import com.cinematik.app.data.MediaSummary
import com.cinematik.app.data.TmdbRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class GenreBrowse(val choice: GenreChoice, val type: MediaType, val titles: Loadable<List<MediaSummary>>)

class SearchViewModel(private val repository: TmdbRepository) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    private val _results = MutableStateFlow<Loadable<List<MediaSummary>>>(Loadable.Ready(emptyList()))
    val results: StateFlow<Loadable<List<MediaSummary>>> = _results

    private var searchJob: Job? = null

    /** The genre being browsed while the query is empty, or null when the genre list is showing. */
    private val _genre = MutableStateFlow<GenreBrowse?>(null)
    val genre: StateFlow<GenreBrowse?> = _genre

    private var genreJob: Job? = null

    fun openGenre(choice: GenreChoice, type: MediaType = choice.types.first()) {
        val genreId = choice.idFor(type) ?: return
        _genre.value = GenreBrowse(choice, type, Loadable.Loading)
        genreJob?.cancel()
        genreJob = viewModelScope.launch {
            val titles = try {
                Loadable.Ready(repository.byGenre(type, genreId, ProviderCatalog.featured.map { it.second }))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Loadable.Failed(errorMessage(error))
            }
            // Only if the user is still on this genre and kind: answers can arrive out of order.
            _genre.value?.let { now ->
                if (now.choice == choice && now.type == type) _genre.value = now.copy(titles = titles)
            }
        }
    }

    fun closeGenre() {
        genreJob?.cancel()
        _genre.value = null
    }

    fun onQueryChange(text: String) {
        _query.value = text
        searchJob?.cancel()
        val trimmed = text.trim()
        if (trimmed.length < MIN_QUERY_LENGTH) {
            _results.value = Loadable.Ready(emptyList())
            return
        }
        // Loading from the first keystroke: an empty "ready" list here would read as
        // "no results" before any search has run.
        _results.value = Loadable.Loading
        searchJob = viewModelScope.launch {
            delay(DEBOUNCE_MS)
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

private const val RESULT_COLUMNS = 5
private const val KEYBOARD_SETTLE_MS = 120L

/** Google TV's voice input (the "Katniss" search app). */
private const val TV_VOICE_INPUT = "com.google.android.katniss"

private val FieldShape = ButtonShape

/**
 * Design B: the query on a fixed panel at the left, results in a grid at the right.
 * From the field, down goes to the voice button and right (past the last letter) goes
 * to the first result.
 */
@Composable
fun SearchScreen(viewModel: SearchViewModel, onSelect: (MediaSummary) -> Unit) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val fieldFocus = remember { FocusRequester() }
    val voiceFocus = remember { FocusRequester() }
    val firstResultFocus = remember { FocusRequester() }
    var fieldFocused by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    // Survives the trip to a title page, so Back returns to the results, not to the field.
    var lastFocusInResults by rememberSaveable { mutableStateOf(false) }

    // The grid as a whole is the target (it restores its last focused poster). Its first
    // item cannot be: a lazy grid drops it once scrolled away and the request is then lost.
    val goToResults: () -> Unit = {
        val landed = runCatching { firstResultFocus.requestFocus() }.getOrDefault(false)
        if (!landed) focusManager.moveFocus(FocusDirection.Right)
    }

    LaunchedEffect(Unit) {
        val backInResults = lastFocusInResults && runCatching { firstResultFocus.requestFocus() }.getOrDefault(false)
        if (!backInResults) runCatching { fieldFocus.requestFocus() }
    }

    // Google TV's keyboard pops back up by itself whenever the field regains the focus,
    // and then it takes the arrows meant for this screen. Arriving with an arrow closes
    // it; OK opens it again.
    val keyboard = LocalSoftwareKeyboardController.current
    var arrivedByArrow by remember { mutableStateOf(false) }
    LaunchedEffect(fieldFocused, arrivedByArrow) {
        if (fieldFocused && arrivedByArrow) {
            repeat(3) {
                delay(KEYBOARD_SETTLE_MS)
                keyboard?.hide()
            }
            arrivedByArrow = false
        }
    }

    // The field keeps its own cursor so "right" can leave it once the cursor is at the end.
    var fieldValue by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    LaunchedEffect(query) {
        // The query can change from outside the field (voice search).
        if (fieldValue.text != query) fieldValue = TextFieldValue(query, TextRange(query.length))
    }

    // Google TV's own voice input: it listens through the remote's microphone and hands
    // back text, so the app needs no microphone permission.
    var voiceNotice by remember { mutableStateOf<String?>(null) }
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !spoken.isNullOrBlank()) {
            viewModel.onQueryChange(spoken)
        }
    }
    val context = LocalContext.current
    val startVoiceSearch = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-AR")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Decí el nombre de una película o serie")
        // A TV can have several speech handlers (Google TV also ships a text-to-speech
        // one); without a package the system shows an "open with" chooser instead.
        if (context.packageManager.resolveActivity(Intent(intent).setPackage(TV_VOICE_INPUT), 0) != null) {
            intent.setPackage(TV_VOICE_INPUT)
        }
        voiceNotice = try {
            voiceLauncher.launch(intent)
            null
        } catch (_: ActivityNotFoundException) {
            "Este dispositivo no tiene búsqueda por voz. Escribí el título."
        }
    }

    val found = (results as? Loadable.Ready)?.value.orEmpty()
    val genre by viewModel.genre.collectAsStateWithLifecycle()
    // With no query the right side offers genres, so there is always something to go to.
    val browsingGenres = query.trim().length < 2
    val hasRightSide = found.isNotEmpty() || browsingGenres

    // The right side: text results, the genre list, or one genre's titles. Whatever is
    // there is a single focus group, so arriving from the panel restores the last item.
    val rightSide = Modifier
        // Only "left" may leave this side. With no grid under the kind buttons (loading,
        // failed or empty genre), "down" used to find the text field. This needs a focus
        // group of its own: on the restorer's group below, focusRestorer() installs its
        // own exit handler and this one was silently replaced (seen on the emulator).
        .focusProperties {
            onExit = { if (requestedFocusDirection != FocusDirection.Left) cancelFocusChange() }
        }
        .focusGroup()
        .focusRequester(firstResultFocus)
        .focusRestorer()
        .focusGroup()
        .onFocusChanged { if (it.hasFocus) lastFocusInResults = true }
        .onPreviewKeyEvent { event ->
            // Left from the first column lands on the field: same keyboard rule.
            if (event.key == Key.DirectionLeft && event.type == KeyEventType.KeyDown) arrivedByArrow = true
            false
        }

    // Opening or closing a genre removes the button that held the focus, and Compose then
    // drops it on the text field. The intent is recorded at the press, because by the time
    // the new content exists the focus has already moved away.
    var returnFocusToRight by remember { mutableStateOf(false) }
    LaunchedEffect(genre?.choice) {
        if (returnFocusToRight) {
            withFrameNanos { }
            runCatching { firstResultFocus.requestFocus() }
            returnFocusToRight = false
        }
    }
    val openGenre: (GenreChoice, MediaType) -> Unit = { choice, type ->
        returnFocusToRight = true
        viewModel.openGenre(choice, type)
    }
    BackHandler(enabled = genre != null && browsingGenres) {
        returnFocusToRight = true
        viewModel.closeGenre()
    }

    Row(
        modifier = Modifier.fillMaxSize().padding(start = ScreenPadding, top = ScreenPaddingVertical, end = ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(40.dp),
    ) {
        Column(modifier = Modifier.width(320.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Wordmark()
            Text("Buscar", style = Type.Display, modifier = Modifier.padding(top = 18.dp))
            Text("PELÍCULA O SERIE", style = Type.Label, color = Palette.TextTertiary)
            BasicTextField(
                value = fieldValue,
                onValueChange = {
                    fieldValue = it
                    if (it.text != query) viewModel.onQueryChange(it.text)
                },
                singleLine = true,
                textStyle = Type.BodyLarge.copy(fontSize = 18.sp, color = Palette.TextPrimary),
                cursorBrush = SolidColor(Palette.Accent),
                // The TV keyboard opens on OK only. Opening it whenever the field gets the focus
                // (coming back up from the voice button) would swallow the arrows meant for
                // the results.
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, showKeyboardOnFocus = false),
                // The keyboard's own search key: close it and hand the remote to the results.
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboard?.hide()
                        if (hasRightSide) goToResults()
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .focusRequester(fieldFocus)
                    // The same field in both states; only the outline colour follows the focus.
                    .onFocusChanged {
                        fieldFocused = it.isFocused
                        if (it.isFocused) lastFocusInResults = false
                    }
                    // A text field keeps the arrows for its own cursor, which would trap the
                    // remote inside it. Both key-down and key-up are taken so the field never
                    // sees half a key press; the move happens on key-down.
                    .onPreviewKeyEvent { event ->
                        val atEnd = fieldValue.selection.end >= fieldValue.text.length
                        val down = event.type == KeyEventType.KeyDown
                        when {
                            // OK opens the TV keyboard. Done by hand: with the keyboard kept
                            // closed on focus, the field no longer opens it by itself.
                            event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter -> {
                                if (event.type == KeyEventType.KeyUp) {
                                    arrivedByArrow = false
                                    keyboard?.show()
                                }
                                true
                            }
                            event.key == Key.DirectionDown -> {
                                if (down) runCatching { voiceFocus.requestFocus() }
                                true
                            }
                            // Past the last letter, "right" goes to the results (if any).
                            event.key == Key.DirectionRight && atEnd -> {
                                if (down && hasRightSide) goToResults()
                                true
                            }
                            else -> false
                        }
                    }
                    .background(Palette.SurfaceHigh, FieldShape)
                    .border(if (fieldFocused) 3.dp else 1.dp, if (fieldFocused) Palette.Accent else Palette.Outline, FieldShape)
                    .padding(horizontal = 18.dp),
                decorationBox = { field ->
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                        if (fieldValue.text.isEmpty()) {
                            Text("Título, por ejemplo “Rocky”", style = Type.BodyLarge.copy(fontSize = 18.sp), color = Palette.TextTertiary)
                        }
                        field()
                    }
                },
            )
            ActionButton(
                text = "Buscar por voz",
                icon = Glyphs.Mic,
                onClick = startVoiceSearch,
                modifier = Modifier.fillMaxWidth()
                    .focusRequester(voiceFocus)
                    .focusProperties {
                        up = fieldFocus
                    }
                    .onPreviewKeyEvent { event ->
                        val down = event.type == KeyEventType.KeyDown
                        when {
                            event.key == Key.DirectionRight && hasRightSide -> {
                                if (down) goToResults()
                                true
                            }
                            else -> {
                                if (event.key == Key.DirectionUp && down) arrivedByArrow = true
                                false
                            }
                        }
                    },
            )
            Text(
                text = "OK abre el teclado de la tele. ↓ pasa al botón de voz, → a los géneros o resultados.",
                style = Type.Meta,
                color = Palette.TextTertiary,
            )
            voiceNotice?.let { Text(it, style = Type.Meta, color = Palette.Accent) }
        }

        Column(modifier = Modifier.weight(1f).fillMaxSize()) {
            when (val current = results) {
                Loadable.Loading -> ResultsMessage("Buscando…")
                is Loadable.Failed -> ResultsMessage(current.message)
                is Loadable.Ready -> when {
                    current.value.isNotEmpty() -> {
                        Text(
                            text = if (current.value.size == 1) "1 RESULTADO" else "${current.value.size} RESULTADOS",
                            style = Type.Label,
                            color = Palette.TextTertiary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(RESULT_COLUMNS),
                            modifier = rightSide,
                            // Room for the focused poster's zoom and border at the edges.
                            contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 12.dp, bottom = ScreenPaddingVertical),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            itemsIndexed(current.value, key = { _, it -> "${it.mediaType}-${it.id}" }) { _, item ->
                                Column {
                                    PosterCard(
                                        item = item,
                                        onClick = { onSelect(item) },
                                        width = 88.dp,
                                    )
                                    PosterCaption(item)
                                }
                            }
                        }
                    }
                    query.trim().length >= 2 -> ResultsMessage("No encontramos resultados para “${query.trim()}”.")
                    else -> GenreBrowser(
                        browse = genre,
                        modifier = rightSide,
                        onOpen = openGenre,
                        onSelect = onSelect,
                    )
                }
            }
        }
    }
}

/** Platforms the genre lists are limited to, as a sentence for the header. */
private val GenreScope = ProviderCatalog.featured.map { it.first.name }.let { names ->
    names.dropLast(1).joinToString(", ") + " o " + names.last()
}

// Three, so the longest names ("Ciencia ficción", "Documental") fit on one line.
private const val GENRE_COLUMNS = 3

/**
 * What the right side shows while nothing is typed: a grid of genres, or the titles of
 * the chosen one. A way to find something to watch without typing on a remote.
 */
@Composable
private fun GenreBrowser(
    browse: GenreBrowse?,
    modifier: Modifier,
    onOpen: (GenreChoice, MediaType) -> Unit,
    onSelect: (MediaSummary) -> Unit,
) {
    if (browse == null) {
        Text("EXPLORAR POR GÉNERO", style = Type.Label, color = Palette.TextTertiary, modifier = Modifier.padding(top = 6.dp))
        Text(
            text = "Lo más popular incluido en $GenreScope. O escribí un título.",
            style = Type.Meta,
            color = Palette.TextTertiary,
            modifier = Modifier.padding(top = 4.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(GENRE_COLUMNS),
            modifier = modifier,
            // Room for the focused button's zoom at the edges.
            contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 14.dp, bottom = ScreenPaddingVertical),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(GenreCatalog.all, key = { _, it -> it.name }) { _, choice ->
                ActionButton(
                    text = choice.name,
                    icon = null,
                    onClick = { onOpen(choice, choice.types.first()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        return
    }

    Column(modifier = modifier) {
        Text(
            text = "${browse.choice.name.uppercase()} · INCLUIDO EN TUS PLATAFORMAS",
            style = Type.Label,
            color = Palette.TextTertiary,
            modifier = Modifier.padding(top = 6.dp),
        )
        Row(
            modifier = Modifier.padding(start = 6.dp, top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            browse.choice.types.forEach { type ->
                KindButton(
                    text = if (type == MediaType.MOVIE) "Películas" else "Series",
                    selected = type == browse.type,
                    onClick = { if (type != browse.type) onOpen(browse.choice, type) },
                )
            }
            Text("Atrás vuelve a los géneros.", style = Type.Meta, color = Palette.TextTertiary)
        }
        when (val titles = browse.titles) {
            Loadable.Loading -> ResultsMessage("Buscando…")
            is Loadable.Failed -> ResultsMessage(titles.message)
            is Loadable.Ready -> if (titles.value.isEmpty()) {
                ResultsMessage("No hay títulos de este género incluidos en $GenreScope.")
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(RESULT_COLUMNS),
                    contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 12.dp, bottom = ScreenPaddingVertical),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(titles.value, key = { _, it -> "${it.mediaType}-${it.id}" }) { _, item ->
                        Column {
                            PosterCard(item = item, onClick = { onSelect(item) }, width = 88.dp)
                            PosterCaption(item)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Movies / series switch. The same composable in both states, with only the colours
 * changing: swapping button types on selection would drop the remote's focus.
 */
@Composable
private fun KindButton(text: String, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.height(36.dp),
        shape = ButtonDefaults.shape(ButtonShape),
        colors = ButtonDefaults.colors(
            containerColor = if (selected) Palette.SurfaceHigh else Palette.Surface,
            contentColor = if (selected) Palette.Accent else Palette.TextSecondary,
            focusedContainerColor = Palette.Accent,
            focusedContentColor = Palette.AccentInk,
        ),
        scale = ButtonDefaults.scale(focusedScale = 1.05f),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        Text(text, style = Type.Body.copy(fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun ResultsMessage(text: String) {
    Text(text, style = Type.BodyLarge, color = Palette.TextSecondary, modifier = Modifier.padding(top = 6.dp))
}
