package com.cinematik.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.cinematik.app.data.MediaSummary
import com.cinematik.app.data.TmdbImages

object Palette {
    val Background = Color(0xFF0E1014)
    val Surface = Color(0xFF1A1D24)
    val Accent = Color(0xFFF5B841)
    val TextPrimary = Color(0xFFF2F2F2)
    val TextSecondary = Color(0xFFA9AFBC)
}

/** Horizontal screen margin that keeps content inside the TV overscan-safe area. */
val ScreenPadding = 48.dp

sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Failed(val message: String) : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>
}

@Composable
fun PosterCard(item: MediaSummary, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(onClick = onClick, modifier = modifier.width(140.dp).aspectRatio(2f / 3f)) {
        val poster = TmdbImages.poster(item.posterPath)
        if (poster != null) {
            AsyncImage(
                model = poster,
                contentDescription = item.displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize().background(Palette.Surface).padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = item.displayTitle,
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun MediaRow(title: String, items: List<MediaSummary>, onSelect: (MediaSummary) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = ScreenPadding),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = ScreenPadding, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(items, key = { "${it.mediaType}-${it.id}" }) { item ->
                PosterCard(item = item, onClick = { onSelect(item) })
            }
        }
    }
}

@Composable
fun CenteredMessage(text: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Column(
        modifier = Modifier.fillMaxSize().padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (actionLabel != null) {
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

/** Required by TMDB's terms: their notice, plus JustWatch credit wherever availability is shown. */
@Composable
fun Attribution(modifier: Modifier = Modifier, showJustWatch: Boolean = false) {
    val justWatch = if (showJustWatch) " Disponibilidad por plataforma: JustWatch." else ""
    Text(
        text = "Este producto usa la API de TMDB pero no está avalado ni certificado por TMDB.$justWatch",
        style = MaterialTheme.typography.labelSmall,
        color = Palette.TextSecondary,
        modifier = modifier,
    )
}

fun errorMessage(error: Throwable): String =
    "No pudimos cargar la información. Revisá la conexión e intentá de nuevo.\n(${error.javaClass.simpleName})"
