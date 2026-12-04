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

// Release signing. keystore.properties (git-ignored) points at the keystore, which lives
// outside the repository. Without it, `release` cannot be assembled; `fast` still can.
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use(::load)
}
val hasReleaseKey = keystoreProperties.getProperty("storeFile")?.let { file(it).exists() } == true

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

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // The build that gets distributed: optimized, and signed with the owner's key.
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("release")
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

// A release that leaves this machine must go through the proxy: built in direct mode it
// would carry the TMDB key inside the APK. Checked while configuring, so it cannot be
// skipped by an up-to-date task.
if (tmdbProxyUrl.isEmpty() && gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) }) {
    throw GradleException(
        "Release builds need tmdb.proxyUrl in local.properties (or TMDB_PROXY_URL); " +
            "without it the TMDB key would be compiled into the APK.",
    )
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
