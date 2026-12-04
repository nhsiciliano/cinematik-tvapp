import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Two ways to reach TMDB, both configured in the git-ignored local.properties (or the
// environment variable in brackets):
//   tmdb.proxyUrl [TMDB_PROXY_URL]  our proxy (see proxy/). The key stays on the server and
//                                   is NOT compiled into the APK. Required for any build
//                                   that leaves this machine.
//   tmdb.apiKey   [TMDB_API_KEY]    talks to TMDB directly; the key ends up inside the APK.
//                                   For local development only.
// When both are set the proxy wins, so a key can never ship by accident alongside it.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}
val tmdbProxyUrl: String =
    (localProperties.getProperty("tmdb.proxyUrl") ?: System.getenv("TMDB_PROXY_URL") ?: "")
        .trim().let { if (it.isEmpty() || it.endsWith("/")) it else "$it/" }
val tmdbApiKey: String =
    if (tmdbProxyUrl.isNotEmpty()) "" else localProperties.getProperty("tmdb.apiKey") ?: System.getenv("TMDB_API_KEY") ?: ""

android {
    namespace = "com.cinematik.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.cinematik.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "TMDB_API_KEY", "\"$tmdbApiKey\"")
        buildConfigField("String", "TMDB_PROXY_URL", "\"$tmdbProxyUrl\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Release code (optimized, not debuggable) signed with the debug key, to measure
        // real speed on a TV without a release keystore: ./gradlew :app:installFast
        create("fast") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.tv.material)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
