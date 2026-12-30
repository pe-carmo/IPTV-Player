package com.pcarmo.iptvplayer

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class App :
    Application(),
    ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader {
        val imageHttpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val request =
                        chain
                            .request()
                            .newBuilder()
                            .header("User-Agent", USER_AGENT)
                            .build()
                    chain.proceed(request)
                }.build()

        return ImageLoader
            .Builder(this@App)
            .okHttpClient(imageHttpClient)
            .allowRgb565(true)
            .memoryCache {
                MemoryCache.Builder(this@App).maxSizePercent(0.20).build()
            }.diskCache {
                DiskCache
                    .Builder()
                    .directory(this@App.cacheDir.resolve("image_cache"))
                    .maxSizeBytes(75L * 1024 * 1024)
                    .build()
            }.crossfade(false)
            .respectCacheHeaders(false)
            .build()
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
