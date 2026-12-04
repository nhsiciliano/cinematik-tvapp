package com.cinematik.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.Typography
import coil3.compose.AsyncImage
import com.cinematik.app.R
import com.cinematik.app.data.MediaSummary
import com.cinematik.app.data.TmdbImages
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.DpRect
import androidx.tv.material3.TabDefaults

/** Design B ("Pestañas"): one dp on screen is one px of the 960×540 mockups. */
object Palette {
    val Background = Color(0xFF0A1119)
    val Surface = Color(0xFF141E2A)
    val SurfaceHigh = Color(0xFF1D2B3B)
    val TextPrimary = Color(0xFFF4F7FA)
    val TextSecondary = Color(0xFFAEBBC8)
    val TextTertiary = Color(0xFF8696A7)

    /** Focus and the active tab. Text on it uses [AccentInk]. */
    val Accent = Color(0xFF01B4E4)
    val AccentInk = Color(0xFF03141E)
    val Green = Color(0xFF90CEA1)
    val Outline = Color(0x52FFFFFF)

    /** Dark yellows of the CINEMATIK wordmark plate, light to dark. Brand only, not UI accents. */
    val BrandLight = Color(0xFFE0AE0C)
    val Brand = Color(0xFFC08F08)
    val BrandDark = Color(0xFF8A6504)
}

/** Horizontal screen margin that keeps content inside the TV overscan-safe area. */
val ScreenPadding = 48.dp

/** Vertical overscan-safe margin. */
val ScreenPaddingVertical = 27.dp

// Static instances cut from the variable Manrope (OFL, license in assets/licenses): resource
// fonts ignored the weight axis on the TV and every weight came out as the thinnest one.
val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

/** The type scale of the design, in one place. */
object Type {
    val Display = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.01).em)
    val Headline = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 32.sp)
    val Title = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, lineHeight = 22.sp)
    val Body = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 22.sp)
    val BodyLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp)
    val Strong = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, lineHeight = 18.sp)
    val Meta = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 17.sp)
    val Small = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp)
    val Label = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.08.em)
    val Tagline = Body.copy(fontStyle = FontStyle.Italic)
}

/** TV Material's own scale, moved to Manrope so stock components match the rest. */
fun cinematikTypography(): Typography {
    val base = Typography()
    fun TextStyle.m() = copy(fontFamily = Manrope)
    return Typography(
        displayLarge = base.displayLarge.m(), displayMedium = base.displayMedium.m(), displaySmall = base.displaySmall.m(),
        headlineLarge = base.headlineLarge.m(), headlineMedium = base.headlineMedium.m(), headlineSmall = base.headlineSmall.m(),
        titleLarge = base.titleLarge.m(), titleMedium = base.titleMedium.m(), titleSmall = base.titleSmall.m(),
        bodyLarge = base.bodyLarge.m(), bodyMedium = base.bodyMedium.m(), bodySmall = base.bodySmall.m(),
        labelLarge = base.labelLarge.m(), labelMedium = base.labelMedium.m(), labelSmall = base.labelSmall.m(),
    )
}

val PosterShape = RoundedCornerShape(12.dp)
val ButtonShape = RoundedCornerShape(10.dp)

/** Line icons drawn from 24×24 paths, tinted by [Icon]. */
object Glyphs {
    val Search = line("M11 4a7 7 0 1 0 0 14a7 7 0 1 0 0-14M20 20l-4-4")
    val Mic = line("M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3zM5 11a7 7 0 0 0 14 0M12 18v3")
    val Open = line("M7 17L17 7M9 7h8v8")
    val Info = line("M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M12 11v5M12 8h.01")
    val Seasons = line("M9 6h11M9 12h11M9 18h11M4.5 6h.01M4.5 12h.01M4.5 18h.01")
    val App = line("M8 4h8a4 4 0 0 1 4 4v8a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4V8a4 4 0 0 1 4-4zM9 12h6M12 9v6")
    val Play: ImageVector = ImageVector.Builder(
        name = "play", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(pathData = addPathNodes("M7 4.5l13 7.5-13 7.5z"), fill = SolidColor(Color.White)).build()

    private fun line(path: String): ImageVector = ImageVector.Builder(
        name = path.take(8), defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(path),
        fill = null,
        stroke = SolidColor(Color.White),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
}

/**
 * The app's mark is the name alone, no icon: a dark-yellow plate with CINEMATIK cut out
 * of it, so the letters are whatever the app shows behind them. The launcher banner
 * (banner.png in the res/drawable density folders) is the same mark with the letters in [Palette.Background].
 */
@Composable
fun Wordmark(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            // Offscreen layer so the letters erase the plate only, not the screen under it.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .background(
                Brush.linearGradient(listOf(Palette.BrandLight, Palette.Brand, Palette.BrandDark)),
                RoundedCornerShape(5.dp),
            )
            .padding(horizontal = 12.dp, vertical = 3.dp),
    ) {
        Text(
            text = "CINEMATIK",
            style = Type.Headline.copy(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.1.em),
            color = Color.Black,
            modifier = Modifier.graphicsLayer { blendMode = BlendMode.DstOut },
        )
    }
}

/** TMDB-style user score: a ring filled to the percentage, green from 70, yellow from 40, red below. */
@Composable
fun ScoreRing(voteAverage: Double?, size: Dp, modifier: Modifier = Modifier) {
    val percent = voteAverage?.takeIf { it > 0 }?.let { (it * 10).roundToInt().coerceIn(0, 100) }
    val (arc, track) = when {
        percent == null -> Color(0xFF6B7785) to Color(0xFF2C343D)
        percent >= 70 -> Color(0xFF21D07A) to Color(0xFF204529)
        percent >= 40 -> Color(0xFFD2D531) to Color(0xFF423D0F)
        else -> Color(0xFFDB2360) to Color(0xFF571435)
    }
    val numberSize = with(LocalDensity.current) { (size * 0.34f).toSp() }
    val signSize = with(LocalDensity.current) { (size * 0.16f).toSp() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .semantics { contentDescription = percent?.let { "Puntuación de usuarios $it %" } ?: "Sin puntuación" }
            .drawBehind {
                drawCircle(Color(0xFF081C22))
                val stroke = size.toPx() * 0.065f
                val inset = stroke / 2 + size.toPx() * 0.07f
                val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                if (percent != null) {
                    drawArc(arc, -90f, 360f * percent / 100f, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            },
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = percent?.toString() ?: "—",
                style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = numberSize, color = Color.White),
            )
            if (percent != null) {
                Text(
                    text = "%",
                    style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = signSize, color = Color.White),
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** Ring plus "Puntuación de usuarios" and the vote count, as the title page shows it. */
@Composable
fun UserScore(voteAverage: Double?, voteCount: Int?, ringSize: Dp = 48.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        ScoreRing(voteAverage, ringSize)
        Column {
            Text("Puntuación de usuarios", style = Type.Strong)
            Text(
                text = voteCount?.takeIf { it > 0 }?.let { "${Formats.count(it)} ${if (it == 1) "voto" else "votos"}" } ?: "Sin votos todavía",
                style = Type.Meta,
                color = Palette.TextTertiary,
            )
        }
    }
}

sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Failed(val message: String) : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>
}

/**
 * A poster that can take the focus: sky-blue border and a slight zoom when focused.
 * [onFocused] fires when the remote lands on it.
 */
@Composable
fun PosterCard(
    item: MediaSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 92.dp,
    onFocused: (() -> Unit)? = null,
) {
    Card(
        onClick = onClick,
        modifier = modifier
            .width(width)
            .aspectRatio(2f / 3f)
            .then(if (onFocused != null) Modifier.onFocusChanged { if (it.isFocused) onFocused() } else Modifier),
        shape = CardDefaults.shape(PosterShape),
        colors = CardDefaults.colors(containerColor = Palette.Surface),
        border = CardDefaults.border(focusedBorder = Border(BorderStroke(3.dp, Palette.Accent), shape = PosterShape)),
        scale = CardDefaults.scale(focusedScale = 1.06f),
    ) {
        val poster = TmdbImages.poster(item.posterPath)
        if (poster != null) {
            AsyncImage(
                model = poster,
                contentDescription = item.displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(modifier = Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = item.displayTitle,
                    style = Type.Strong,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Title and year (and "Serie") under a poster in a grid. */
@Composable
fun PosterCaption(item: MediaSummary, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(top = 8.dp)) {
        Text(item.displayTitle, style = Type.Meta.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
        val sub = listOfNotNull(item.year, "Serie".takeIf { item.mediaType == "tv" }).joinToString(" · ")
        if (sub.isNotEmpty()) Text(sub, style = Type.Small, color = Palette.TextTertiary)
    }
}

/**
 * The one button look of the app: dark fill, sky-blue fill with dark text when focused.
 * The same composable in every state, so the focus never lands on a disappearing node.
 */
@Composable
fun ActionButton(
    text: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(40.dp),
        shape = ButtonDefaults.shape(ButtonShape),
        colors = ButtonDefaults.colors(
            containerColor = Palette.Surface,
            contentColor = Palette.TextPrimary,
            focusedContainerColor = Palette.Accent,
            focusedContentColor = Palette.AccentInk,
            pressedContainerColor = Palette.Accent,
            pressedContentColor = Palette.AccentInk,
        ),
        scale = ButtonDefaults.scale(focusedScale = 1.05f),
        contentPadding = PaddingValues(start = 14.dp, end = 16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text, style = Type.Body.copy(fontWeight = FontWeight.Bold))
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
        Text(text = text, style = Type.BodyLarge, color = Palette.TextSecondary, textAlign = TextAlign.Center)
        if (actionLabel != null) {
            // Nothing else on this screen can hold the focus; without this the first OK is lost.
            val actionFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { actionFocus.requestFocus() } }
            ActionButton(text = actionLabel, icon = null, onClick = onAction, modifier = Modifier.focusRequester(actionFocus))
        }
    }
}

/** Required by TMDB's terms: their notice, plus JustWatch credit wherever availability is shown. */
@Composable
fun Attribution(modifier: Modifier = Modifier, showJustWatch: Boolean = false) {
    val justWatch = if (showJustWatch) "Disponibilidad por plataforma: JustWatch.  ·  " else ""
    Text(
        // TMDB's terms require saying the app is not endorsed by them; the wording is ours.
        text = "${justWatch}Información obtenida de TMDB. Esta app no está avalada ni certificada por TMDB.",
        style = Type.Small,
        color = Palette.TextTertiary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Thin rule between the tab bar and its panel. */
@Composable
fun Divider(modifier: Modifier = Modifier) {
    Box(modifier = modifier.height(1.dp).background(Color(0x1AFFFFFF)))
}

object Formats {
    private val argentina: Locale = Locale.forLanguageTag("es-AR")
    private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", argentina)

    fun count(value: Int): String = NumberFormat.getIntegerInstance(argentina).format(value)

    /** "1 h 59 min", "53 min", "1 h". */
    fun runtime(minutes: Int?): String? {
        val total = minutes?.takeIf { it > 0 } ?: return null
        val hours = total / 60
        val rest = total % 60
        return when {
            hours == 0 -> "$rest min"
            rest == 0 -> "$hours h"
            else -> "$hours h $rest min"
        }
    }

    /** "15 ene 2023" from TMDB's "2023-01-15"; the raw text when it does not parse. */
    fun date(iso: String?): String? {
        val text = iso?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { LocalDate.parse(text).format(dayMonthYear).replace(".", "") }.getOrDefault(text)
    }
}

fun errorMessage(error: Throwable): String =
    "No pudimos cargar la información. Revisá la conexión e intentá de nuevo.\n(${error.javaClass.simpleName})"

/** A title's backdrop, top right, fading into the background to the left and below. */
@Composable
fun TitleBackdrop(path: String?, alpha: Float = 1f) {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.align(Alignment.TopEnd).width(700.dp).height(394.dp)) {
            AsyncImage(
                model = TmdbImages.backdrop(path),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = alpha,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        0f to Palette.Background,
                        0.35f to Palette.Background.copy(alpha = 0.75f),
                        0.8f to Palette.Background.copy(alpha = 0.25f),
                    ),
                ),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0.3f to Color.Transparent, 0.62f to Palette.Background),
                ),
            )
        }
    }
}

/** Sky-blue pill behind the tab while the bar has the focus; a short underline when it does not. */
@Composable
fun TabIndicator(position: DpRect?, rowHasFocus: Boolean) {
    if (position == null) return
    if (rowHasFocus) {
        Box(
            Modifier.fillMaxSize().wrapContentSize(Alignment.TopStart)
                .offset(x = position.left, y = position.top)
                .size(position.right - position.left, position.bottom - position.top)
                .background(Palette.Accent, ButtonShape),
        )
    } else {
        Box(
            Modifier.fillMaxSize().wrapContentSize(Alignment.TopStart)
                .offset(x = position.left + 14.dp, y = position.bottom - 3.dp)
                .size(position.right - position.left - 28.dp, 3.dp)
                .background(Palette.Accent, RoundedCornerShape(2.dp)),
        )
    }
}

/** Tab text: dim when idle, bright when selected, dark on the sky-blue pill when focused. */
@Composable
fun cinematikTabColors() = TabDefaults.pillIndicatorTabColors(
    contentColor = Palette.TextTertiary,
    inactiveContentColor = Palette.TextTertiary,
    selectedContentColor = Palette.TextPrimary,
    focusedContentColor = Palette.AccentInk,
)
