package com.cinematik.app.data

import android.content.Context
import android.os.SystemClock
import android.util.Log
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import okhttp3.Cache
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.File

object Http {

    private const val TAG = "CinematikNet"
    private const val DISK_CACHE_BYTES = 20L * 1024 * 1024

    /**
     * One client for the whole app. TMDB answers with `Cache-Control: public, max-age`,
     * so the disk cache alone makes repeat visits to a title work without the network.
     */
    fun okHttp(context: Context): OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(File(context.cacheDir, "http"), DISK_CACHE_BYTES))
        .addInterceptor(timingLogger)
        .build()

    fun client(okHttp: OkHttpClient): HttpClient = HttpClient(OkHttp) {
        expectSuccess = true
        engine { preconfigured = okHttp }
        install(ContentNegotiation) { json(TmdbJson) }
    }

    /** `adb logcat -s CinematikNet` shows where load time goes. Never logs the query (it holds the key). */
    private val timingLogger = Interceptor { chain ->
        val request = chain.request()
        val start = SystemClock.elapsedRealtime()
        val response = chain.proceed(request)
        val source = if (response.networkResponse == null) "cache" else "network"
        Log.d(TAG, "${request.url.host}${request.url.encodedPath} ${response.code} $source ${SystemClock.elapsedRealtime() - start}ms")
        response
    }
}
