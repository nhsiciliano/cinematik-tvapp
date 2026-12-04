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
                        if (found.isNotEmpty()) goToResults()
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
                                if (down && found.isNotEmpty()) goToResults()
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
                            event.key == Key.DirectionRight && found.isNotEmpty() -> {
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
                text = "OK abre el teclado de la tele. ↓ pasa al botón de voz, → a los resultados.",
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
                            // Left from the first column lands on the field: same keyboard rule.
                            modifier = Modifier
                                .focusRequester(firstResultFocus)
                                .focusRestorer()
                                .focusGroup()
                                .onFocusChanged { if (it.hasFocus) lastFocusInResults = true }
                                .onPreviewKeyEvent { event ->
                                    if (event.key == Key.DirectionLeft && event.type == KeyEventType.KeyDown) arrivedByArrow = true
                                    false
                                },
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
                    else -> ResultsMessage("Escribí al menos dos letras. Los resultados aparecen acá.")
                }
            }
        }
    }
}

@Composable
private fun ResultsMessage(text: String) {
    Text(text, style = Type.BodyLarge, color = Palette.TextSecondary, modifier = Modifier.padding(top = 6.dp))
}
