package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class NexusApplication : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader {
        val okHttpClient = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addNetworkInterceptor { chain ->
                val original = chain.request()
                val reqBuilder = original.newBuilder()
                // Wikimedia Commons / Wikipedia thumbnails return HTTP 429 for default Dalvik/OkHttp UAs.
                // Supply a policy-compliant descriptive User-Agent across all Coil image requests.
                val existingUa = original.header("User-Agent").orEmpty()
                if (existingUa.isBlank() ||
                    existingUa.startsWith("Dalvik", ignoreCase = true) ||
                    existingUa.startsWith("okhttp", ignoreCase = true)
                ) {
                    reqBuilder.header("User-Agent", NEXUS_IMAGE_USER_AGENT)
                }
                if (original.header("Accept").isNullOrBlank()) {
                    reqBuilder.header("Accept", "image/avif,image/webp,image/png,image/jpeg,image/*,*/*;q=0.8")
                }
                chain.proceed(reqBuilder.build())
            }
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(okHttpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "coil_image_cache"))
                    .maxSizeBytes(80L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
    }

    companion object {
        const val NEXUS_IMAGE_USER_AGENT =
            "NEXUS-Search/4.0 (https://nexus.search; support@nexus.search)"
    }
}
