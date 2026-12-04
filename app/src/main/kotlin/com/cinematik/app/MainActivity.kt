package com.cinematik.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.darkColorScheme
import com.cinematik.app.data.Http
import com.cinematik.app.data.MediaSummary
import com.cinematik.app.data.MediaType
import com.cinematik.app.data.TmdbRepository
import com.cinematik.app.data.WikidataRepository
import com.cinematik.app.ui.CenteredMessage
import com.cinematik.app.ui.DetailScreen
import com.cinematik.app.ui.DetailViewModel
import com.cinematik.app.ui.HomeScreen
import com.cinematik.app.ui.HomeViewModel
import com.cinematik.app.ui.Palette
import com.cinematik.app.ui.cinematikTypography
import com.cinematik.app.ui.SearchScreen
import com.cinematik.app.ui.SearchViewModel
import com.cinematik.app.ui.SeasonsScreen
import com.cinematik.app.ui.SeasonsViewModel

class MainActivity : ComponentActivity() {

    private val http by lazy { Http.client(Http.okHttp(applicationContext)) }
    private val repository by lazy {
        val proxy = BuildConfig.TMDB_PROXY_URL
        TmdbRepository(BuildConfig.TMDB_API_KEY, http, proxy.ifEmpty { TmdbRepository.TMDB_URL })
    }
    private val wikidata by lazy { WikidataRepository(http) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Palette.Accent,
                    background = Palette.Background,
                    onBackground = Palette.TextPrimary,
                    surface = Palette.Background,
                    onSurface = Palette.TextPrimary,
                    surfaceVariant = Palette.Surface,
                    onSurfaceVariant = Palette.TextSecondary,
                ),
                typography = cinematikTypography(),
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RectangleShape,
                    colors = SurfaceDefaults.colors(
                        containerColor = Palette.Background,
                        contentColor = Palette.TextPrimary,
                    ),
                ) {
                    if (BuildConfig.TMDB_API_KEY.isBlank() && BuildConfig.TMDB_PROXY_URL.isEmpty()) {
                        CenteredMessage("Falta configurar TMDB: agregá tmdb.proxyUrl o tmdb.apiKey en local.properties y recompilá.")
                    } else {
                        AppNavigation(repository, wikidata, initialDetailRoute(intent))
                    }
                }
            }
        }
    }
}

/**
 * Lets a launcher row, a notification or `adb` open one title directly:
 * `am start -n com.cinematik.app/.MainActivity --es type movie --ei id 1366`.
 */
private fun initialDetailRoute(intent: Intent?): String? {
    val type = MediaType.fromPath(intent?.getStringExtra(EXTRA_TYPE)) ?: return null
    val id = intent?.getIntExtra(EXTRA_ID, -1)?.takeIf { it > 0 } ?: return null
    return "detail/${type.path}/$id"
}

private const val EXTRA_TYPE = "type"
private const val EXTRA_ID = "id"

@Composable
private fun AppNavigation(repository: TmdbRepository, wikidata: WikidataRepository, initialRoute: String?) {
    val navController = rememberNavController()
    LaunchedEffect(initialRoute) {
        if (initialRoute != null) navController.navigate(initialRoute)
    }
    val openDetail: (MediaSummary) -> Unit = { item ->
        navController.navigate("detail/${item.mediaType}/${item.id}")
    }

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                viewModel = viewModel { HomeViewModel(repository) },
                onSearch = { navController.navigate("search") },
                onSelect = openDetail,
            )
        }
        composable("search") {
            SearchScreen(viewModel = viewModel { SearchViewModel(repository) }, onSelect = openDetail)
        }
        composable(
            route = "detail/{type}/{id}",
            arguments = listOf(
                navArgument("type") { type = NavType.StringType },
                navArgument("id") { type = NavType.IntType },
            ),
        ) { entry ->
            val type = MediaType.fromPath(entry.arguments?.getString("type"))
            val id = entry.arguments?.getInt("id")
            if (type == null || id == null) {
                CenteredMessage("No encontramos ese título.")
            } else {
                DetailScreen(
                    viewModel = viewModel { DetailViewModel(repository, wikidata, type, id) },
                    onOpenSeasons = { navController.navigate("seasons/$id") },
                )
            }
        }
        composable(
            route = "seasons/{id}",
            arguments = listOf(navArgument("id") { type = NavType.IntType }),
        ) { entry ->
            val id = entry.arguments?.getInt("id") ?: 0
            SeasonsScreen(viewModel = viewModel { SeasonsViewModel(repository, id) })
        }
    }
}
