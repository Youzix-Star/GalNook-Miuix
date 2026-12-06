package top.youzix.gal

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.app.ActivityCompat
import top.youzix.gal.data.PushServer
import top.youzix.gal.ui.GalNookRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PushServer.init(applicationContext)
        setContent {
            GalNookRoot(application as GalNookApp)
        }
        requestLegacyStoragePermissionIfNeeded()
    }

    /** Android 12 and below need WRITE_EXTERNAL_STORAGE to write the public Download folder. */
    private fun requestLegacyStoragePermissionIfNeeded() {
        if (Build.VERSION.SDK_INT > 32) return
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            runCatching { ActivityCompat.requestPermissions(this, arrayOf(permission), 1001) }
        }
    }
}
