package com.cinematik.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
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
import com.cinematik.app.data.MediaSummary
import com.cinematik.app.data.MediaType
import com.cinematik.app.data.TmdbRepository
import com.cinematik.app.ui.CenteredMessage
import com.cinematik.app.ui.DetailScreen
import com.cinematik.app.ui.DetailViewModel
import com.cinematik.app.ui.HomeScreen
import com.cinematik.app.ui.HomeViewModel
import com.cinematik.app.ui.Palette
import com.cinematik.app.ui.SearchScreen
import com.cinematik.app.ui.SearchViewModel

class MainActivity : ComponentActivity() {

    private val repository by lazy { TmdbRepository(BuildConfig.TMDB_API_KEY) }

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
                ),
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RectangleShape,
                    colors = SurfaceDefaults.colors(
                        containerColor = Palette.Background,
                        contentColor = Palette.TextPrimary,
                    ),
                ) {
                    if (BuildConfig.TMDB_API_KEY.isBlank()) {
                        CenteredMessage("Falta la clave de TMDB: agregá tmdb.apiKey en local.properties y recompilá.")
                    } else {
                        AppNavigation(repository)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppNavigation(repository: TmdbRepository) {
    val navController = rememberNavController()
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
                DetailScreen(viewModel = viewModel { DetailViewModel(repository, type, id) })
            }
        }
    }
}
