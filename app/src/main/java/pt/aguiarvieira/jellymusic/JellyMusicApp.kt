package pt.aguiarvieira.jellymusic

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.crossfade
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import pt.aguiarvieira.jellymusic.core.image.ImageIntegrityInterceptor
import java.io.File

/**
 * Also supplies the app-wide Coil [ImageLoader] (used by every `AsyncImage`, the widget and album
 * theming): its OkHttp client checks each cover arrived whole ([ImageIntegrityInterceptor]) before
 * Coil decodes or caches it.
 */
@HiltAndroidApp
class JellyMusicApp : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()
        // Covers cached before the integrity check could be cut off, and Coil would keep serving
        // them. The cache now lives in a new folder; drop the old one.
        Thread { File(cacheDir, LEGACY_IMAGE_CACHE).deleteRecursively() }.start()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val client = OkHttpClient.Builder()
            .addInterceptor(ImageIntegrityInterceptor())
            .build()
        return ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
            // Room for a few hundred decoded grid covers (~1 MB each), so scrolling back doesn't
            // fall through to a disk read + decode with the placeholder showing.
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, MEMORY_CACHE_PERCENT).build() }
            // Covers from disk or the network fade in over the placeholder; memory hits (and so
            // the shared-element cover on navigation) show instantly, as Coil skips the fade there.
            .crossfade(CROSSFADE_MS)
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, IMAGE_CACHE).toOkioPath())
                    .maxSizePercent(DISK_CACHE_PERCENT)
                    .build()
            }
            .build()
    }

    private companion object {
        /** Coil's default cache folder, which may hold covers cached before the integrity check. */
        const val LEGACY_IMAGE_CACHE = "image_cache"
        const val IMAGE_CACHE = "image_cache_v2"

        /** Coil's own default share of free disk space. */
        const val DISK_CACHE_PERCENT = 0.02

        /** Share of the app's memory for decoded covers (Coil's default is 0.15–0.25). */
        const val MEMORY_CACHE_PERCENT = 0.3

        const val CROSSFADE_MS = 150
    }
}
