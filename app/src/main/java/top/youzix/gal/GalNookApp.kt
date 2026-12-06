package top.youzix.gal

import android.app.Application
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import top.youzix.gal.data.GalDatabase
import top.youzix.gal.data.GalRepository
import top.youzix.gal.data.SettingsStore

class GalNookApp : Application() {
    lateinit var repository: GalRepository
        private set
    lateinit var settings: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        top.youzix.gal.data.PanAccounts.init(this)
        top.youzix.gal.data.CrashHandler.install(this)
        settings = SettingsStore(this)
        top.youzix.gal.data.SupabaseAuth.init(this, settings)
        val db = GalDatabase(this)
        repository = GalRepository(db)
        SingletonImageLoader.setSafe { context ->
            ImageLoader.Builder(context)
                .components { add(OkHttpNetworkFetcherFactory()) }
                .crossfade(true)
                // Coil3 has no disk cache by default; give it one so covers are not
                // downloaded again on every cold start.
                .diskCache {
                    coil3.disk.DiskCache.Builder()
                        .directory(
                            top.youzix.gal.util.PathUtil.path(
                                context.cacheDir.resolve("image_cache").absolutePath,
                            ),
                        )
                        .maxSizeBytes(256L * 1024 * 1024)
                        .build()
                }
                .build()
        }
    }
}
