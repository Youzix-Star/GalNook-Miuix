package top.youzix.gal

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import top.youzix.gal.data.GalDatabase
import top.youzix.gal.data.GalRepository
import top.youzix.gal.data.SettingsStore
import top.youzix.gal.ui.theme.GalNookTheme
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
                // Coil3 has no disk cache by default; give it one so covers do not
                // get re-downloaded on every cold start.
                .diskCache {
                    coil3.disk.DiskCache.Builder()
                        .directory(top.youzix.gal.util.PathUtil.path(context.cacheDir.resolve("image_cache").absolutePath))
                        .maxSizeBytes(256L * 1024 * 1024)
                        .build()
                }
                .build()
        }
    }
}

/**
 * Temporary shell while the Miuix OS4 UI is being rebuilt from scratch.
 * The final host (navigation, glass scaffold, billing of screens) replaces this
 * composable in the UI rewrite commits.
 */
@Composable
private fun GalNookShell() {
    GalNookTheme {
        Scaffold(
            topBar = {
                TopAppBar(title = "GalNook")
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "GalNook",
                    style = MiuixTheme.textStyles.title1,
                )
                Text(
                    text = "Miuix OS4 界面重写中",
                    style = MiuixTheme.textStyles.body2,
                )
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GalNookShell()
        }
    }
}
