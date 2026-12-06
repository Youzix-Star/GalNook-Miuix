package top.youzix.gal.ui.screens.profile

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.youzix.gal.data.CloudFiles
import top.youzix.gal.data.SupabaseAuth
import top.youzix.gal.ui.GalViewModel
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Watches the clipboard once per launch for GNSHARE tokens shared by other GalNook users.
 *
 * Runs after the splash screen has faded out; the same token is only ever asked about once
 * (recorded before the network lookup so a failed lookup does not keep nagging).
 */
@Composable
fun ShareClipboardHost(vm: GalViewModel) {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(Unit) {
        delay(1800)
        val base = SupabaseAuth.cloudBase() ?: return@LaunchedEffect
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return@LaunchedEffect
        val text = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        val token = CloudFiles.extractToken(text) ?: return@LaunchedEffect
        val prefs = context.getSharedPreferences("galnook.clip", Context.MODE_PRIVATE)
        if (prefs.getString("last", null) == token) return@LaunchedEffect
        prefs.edit().putString("last", token).apply()
        val info = runCatching {
            withContext(Dispatchers.IO) { CloudFiles.clipboardInfo(token) }
        }.getOrNull() ?: return@LaunchedEffect
        pending = info.first to "$base/files/dl/$token"
    }

    pending?.let { (name, url) ->
        OverlayDialog(
            show = true,
            title = "发现分享内容",
            summary = "检测到你复制的分享内容，是否下载资源「$name」？",
            onDismissRequest = { pending = null },
        ) {
            Row(
                modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(text = "取消", onClick = { pending = null })
                Button(onClick = {
                    pending = null
                    runCatching {
                        val ok = vm.enqueueDownload(name, url)
                        Toast.makeText(
                            context,
                            if (ok) "已加入下载管理" else "加入下载管理失败，稍后再试",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }.onFailure {
                        Toast.makeText(context, "下载失败：${it.message}", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("下载") }
            }
        }
    }
}
