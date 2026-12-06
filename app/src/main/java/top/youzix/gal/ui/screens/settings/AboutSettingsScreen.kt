package top.youzix.gal.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.youzix.gal.BuildConfig
import top.youzix.gal.data.ReleaseInfo
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.UpdateState
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.components.GalPageScaffold
import top.youzix.gal.ui.icons.GalIcons
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val GROUP_URL = "https://qm.qq.com/q/MoM4mBUfeg"
private const val GITHUB_URL = "https://github.com/Xiao-youyu/GalNook.git"

/** 关于页：版本卡、交流群 / GitHub 外链、检查更新、复制版本信息、更新弹窗与底部铭句。 */
@Composable
fun AboutSettingsScreen(vm: GalViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val update by vm.update.collectAsStateWithLifecycle()

    GalPageScaffold(title = "关于", onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                insideMargin = PaddingValues(16.dp),
                colors = CardDefaults.defaultColors(
                    color = MiuixTheme.colorScheme.primaryContainer,
                    contentColor = MiuixTheme.colorScheme.onPrimaryContainer,
                ),
            ) {
                Text(text = "GalNook", style = MiuixTheme.textStyles.headline2)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${BuildConfig.VERSION_NAME} · versionCode ${BuildConfig.VERSION_CODE}" +
                        " · 包名 ${context.packageName}",
                    style = MiuixTheme.textStyles.footnote2,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Galgame 作品库、攻略路线与个人游玩记录。" +
                        "只做信息索引与展示，不提供、不托管、不传播任何游戏本体或补丁文件。",
                    style = MiuixTheme.textStyles.footnote1,
                )
            }

            Spacer(Modifier.height(12.dp))
            LinkCard(
                title = "GalNook 交流群",
                subtitle = "点击用浏览器打开，加入 QQ 群反馈问题、催更或提需求",
                icon = GalIcons.share,
                url = GROUP_URL,
            )
            Spacer(Modifier.height(10.dp))
            LinkCard(
                title = "GitHub",
                subtitle = "点击用浏览器打开，源码、更新日志与问题反馈都在仓库里",
                icon = GalIcons.link,
                url = GITHUB_URL,
            )

            Spacer(Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    text = if (update.checking) "正在检查更新…" else "检查更新",
                    enabled = !update.checking,
                    onClick = { vm.checkUpdate() },
                )
                TextButton(
                    text = "复制版本信息",
                    onClick = { copyVersionInfo(context) },
                )
            }

            Spacer(Modifier.height(28.dp))
            Text(
                text = "時よ止まれ、お前は美しい",
                modifier = Modifier.fillMaxWidth(),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun LinkCard(
    title: String,
    subtitle: String,
    icon: VariableSymbol,
    url: String,
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
        showIndication = true,
        onClick = { openExternalUrl(context, url) },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                GalIcon(
                    symbol = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MiuixTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(text = title, style = MiuixTheme.textStyles.title4)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            GalIcon(
                symbol = GalIcons.forward,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun UpdateDialog(vm: GalViewModel, state: UpdateState, info: ReleaseInfo?) {
    val context = LocalContext.current
    val pageUrl = info?.pageUrl
    OverlayDialog(
        show = true,
        title = when {
            state.checking -> "正在检查更新"
            state.hasUpdate && info != null -> "发现新版本 ${info.tag}"
            info != null -> "已是最新版本"
            else -> "检查更新失败"
        },
        onDismissRequest = { vm.dismissUpdate() },
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            when {
                state.checking -> {
                    Text(
                        text = "正在读取 GitHub Release…",
                        style = MiuixTheme.textStyles.footnote1,
                    )
                }
                info != null -> {
                    Text(
                        text = "发布时间：" + info.publishedAt.take(10).ifBlank { "未知" },
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = info.body.ifBlank { "这个版本没有写更新说明。" },
                        style = MiuixTheme.textStyles.footnote1,
                    )
                    if (state.downloading) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = buildString {
                                append(if (state.progress >= 0) "下载中 ${state.progress}%" else "下载中…")
                                if (state.totalBytes > 0) {
                                    append(" · ")
                                    append(
                                        "%.1f MB / %.1f MB".format(
                                            state.downloadedBytes / 1048576.0,
                                            state.totalBytes / 1048576.0,
                                        ),
                                    )
                                }
                            },
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                    if (state.downloaded) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (state.installing) {
                                "安装包已下载完成，已拉起系统安装器。"
                            } else {
                                "安装包已下载完成，点「安装」拉起系统安装器。"
                            },
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                    if (state.error != null && !state.downloading) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = state.error.orEmpty(),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.error,
                        )
                    }
                }
                else -> {
                    Text(
                        text = state.error ?: "网络不可用，稍后再试。",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
            if (state.hasUpdate && info?.apkUrl != null) {
                Button(
                    enabled = !state.downloading,
                    onClick = {
                        val savedPath = state.savedPath
                        if (savedPath != null && !state.installing) {
                            runCatching { vm.installApk(context, savedPath) }
                                .onFailure {
                                    Toast.makeText(
                                        context,
                                        "无法拉起安装器：${it.message ?: "未知错误"}",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                        } else {
                            vm.downloadUpdate(context)
                        }
                    },
                ) {
                    Text(
                        text = when {
                            state.downloading -> if (state.progress >= 0) {
                                "下载中 ${state.progress}%"
                            } else {
                                "下载中…"
                            }
                            state.savedPath != null && !state.installing -> "安装"
                            else -> "应用内下载"
                        },
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!pageUrl.isNullOrBlank()) {
                    TextButton(
                        text = "浏览器打开",
                        onClick = { openExternalUrl(context, pageUrl) },
                    )
                }
                TextButton(text = "关闭", onClick = { vm.dismissUpdate() })
            }
        }
    }
}

private fun copyVersionInfo(context: Context) {
    val applicationInfo = context.applicationInfo
    val text = buildString {
        append("GalNook ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n")
        append("package ${context.packageName}\n")
        append("minSdk ${applicationInfo.minSdkVersion} / targetSdk ${applicationInfo.targetSdkVersion}")
    }
    runCatching {
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("GalNook 版本信息", text))
    }
    Toast.makeText(context, "版本信息已复制", Toast.LENGTH_SHORT).show()
}

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.onFailure {
        Toast.makeText(context, "没有可用的浏览器", Toast.LENGTH_SHORT).show()
    }
}
