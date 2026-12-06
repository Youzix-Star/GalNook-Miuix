package top.youzix.gal.ui.screens.pan

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.youzix.gal.data.PanFile
import top.youzix.gal.data.PanResult
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalEmptyState
import top.youzix.gal.ui.components.GalPageScaffold
import top.youzix.gal.ui.icons.GalIcons
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 网盘分享链接的解析结果页。
 *
 * 网盘分享页本身是单页应用，用 WebView 打开时看到的往往是登录页、活动页或者白屏，
 * 跟「下载界面」没关系；所以点分享链接时不打开网页，直接在这里调各网盘的接口取直链，
 * 列文件名和大小，点「下载」进下载管理、点「复制」拿直链。
 *
 * 进入即解析；解析中 / 无结果 / Success / NeedLogin / Failure 五态。
 */
@Composable
fun PanResolveScreen(
    vm: GalViewModel,
    url: String,
    onClose: () -> Unit,
    onManageAccounts: () -> Unit,
) {
    val context = LocalContext.current
    var loading by remember(url) { mutableStateOf(true) }
    var result by remember(url) { mutableStateOf<PanResult?>(null) }

    LaunchedEffect(url) {
        loading = true
        result = runCatching { vm.resolvePan(url) }
            .getOrElse { error -> PanResult.Failure("", error.message ?: "解析失败") }
        loading = false
    }

    GalPageScaffold(title = "网盘解析", onBack = onClose) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = url,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(14.dp))
            when (val current = result) {
                null -> if (loading) {
                    ResolvingBlock()
                } else {
                    GalEmptyState(
                        title = "没有结果",
                        description = "这个链接没有解析出可下载的文件，可能链接已失效，或者要先在网盘里登录。",
                        icon = GalIcons.link,
                    )
                }
                is PanResult.Success -> ResolveSuccessBlock(
                    result = current,
                    onDownload = { file ->
                        val ok = vm.enqueueDownload(file.name, file.url, file.referer, file.cookie)
                        Toast.makeText(
                            context,
                            if (ok) "已加入下载：${file.name}" else "加入下载失败，检查一下下载目录能不能写",
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    onCopyLink = { file -> copyText(context, "直链", file.url, "直链已复制") },
                )
                is PanResult.NeedLogin -> ResolveNeedLoginBlock(
                    result = current,
                    onManageAccounts = onManageAccounts,
                )
                is PanResult.Failure -> ResolveFailureBlock(
                    result = current,
                    onCopyError = { copyText(context, "网盘解析错误", current.message, "错误信息已复制") },
                )
            }
        }
    }
}

/** 解析中：圆形进度 + 文案 + 不定长进度条。 */
@Composable
private fun ResolvingBlock() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(modifier = Modifier.size(22.dp), size = 22.dp)
        Spacer(Modifier.width(12.dp))
        Text(text = "正在取直链…", style = MiuixTheme.textStyles.body1)
    }
    Spacer(Modifier.height(12.dp))
    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
}

/** 解析成功：标题 + 可选说明 + 每个文件一张卡（下载 / 复制直链）。 */
@Composable
private fun ResolveSuccessBlock(
    result: PanResult.Success,
    onDownload: (PanFile) -> Unit,
    onCopyLink: (PanFile) -> Unit,
) {
    Text(
        text = "${result.site} · 共 ${result.files.size} 个文件",
        style = MiuixTheme.textStyles.title4,
    )
    if (result.note.isNotBlank()) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = result.note,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
    Spacer(Modifier.height(10.dp))
    result.files.forEach { file ->
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            cornerRadius = 12.dp,
            insideMargin = PaddingValues(12.dp),
            colors = CardDefaults.defaultColors(
                color = MiuixTheme.colorScheme.surfaceVariant,
                contentColor = MiuixTheme.colorScheme.onSurface,
            ),
        ) {
            Text(
                text = file.name,
                style = MiuixTheme.textStyles.body1,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (file.size.isBlank()) "大小未知" else file.size,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(text = "下载", onClick = { onDownload(file) })
                TextButton(text = "复制", onClick = { onCopyLink(file) })
            }
        }
    }
}

/** 需要登录：提示 + 跳「网盘账号」入口。 */
@Composable
private fun ResolveNeedLoginBlock(
    result: PanResult.NeedLogin,
    onManageAccounts: () -> Unit,
) {
    Text(text = "需要登录", style = MiuixTheme.textStyles.title4)
    Spacer(Modifier.height(4.dp))
    Text(
        text = result.message,
        style = MiuixTheme.textStyles.body2,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
    Spacer(Modifier.height(12.dp))
    Button(onClick = onManageAccounts) {
        Text("去登录网盘账号")
    }
}

/** 解析失败：错误色文案 + 复制错误信息。 */
@Composable
private fun ResolveFailureBlock(
    result: PanResult.Failure,
    onCopyError: () -> Unit,
) {
    Text(text = "解析失败", style = MiuixTheme.textStyles.title4)
    Spacer(Modifier.height(4.dp))
    Text(
        text = result.message,
        style = MiuixTheme.textStyles.body2,
        color = MiuixTheme.colorScheme.error,
    )
    Spacer(Modifier.height(12.dp))
    TextButton(text = "复制错误信息", onClick = onCopyError)
}

/** 复制文字到剪贴板并 Toast，和详情页 / 旧版解析页的写法保持一致。 */
private fun copyText(context: Context, label: String, text: String, toast: String) {
    runCatching {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    }
    Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
}
