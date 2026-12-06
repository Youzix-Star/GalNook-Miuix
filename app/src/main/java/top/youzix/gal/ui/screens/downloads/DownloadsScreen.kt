package top.youzix.gal.ui.screens.downloads

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import top.youzix.gal.data.DownloadTask
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalEmptyState
import top.youzix.gal.ui.components.GalPageScaffold
import top.youzix.gal.ui.icons.GalIcons
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 下载页：列出下载引擎的全部任务，进度 / 速度 / 剩余时间都来自定时刷新。
 *
 * 行为对照旧版 DownloadsScreen：页面可见时每 1200ms 调一次 [GalViewModel.refreshDownloads]，
 * 读 `downloads` 与 `downloadSpeeds` 两个 StateFlow；「清除已完成」只在有已完成 / 失败任务时出现。
 * 「移除」在旧版会直接删掉已下载文件，这里补一层确认弹窗（规格 §15 的建议）。
 */
@Composable
fun DownloadsScreen(vm: GalViewModel, onBack: () -> Unit) {
    val tasks by vm.downloads.collectAsStateWithLifecycle()
    val speeds by vm.downloadSpeeds.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // 待确认移除的任务；移除会连已下载的文件一起删掉，先问一次。
    var pendingRemove by remember { mutableStateOf<DownloadTask?>(null) }

    // 页面可见时轮询系统下载管理器，进度条与状态才会动。
    LaunchedEffect(Unit) {
        while (true) {
            vm.refreshDownloads()
            delay(1200)
        }
    }

    GalPageScaffold(
        title = "下载",
        onBack = onBack,
        actions = {
            if (tasks.any { it.finished || it.failed }) {
                TextButton(
                    text = "清除已完成",
                    onClick = { vm.clearFinishedDownloads() },
                )
            }
        },
    ) { padding ->
        if (tasks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                GalEmptyState(
                    title = "还没有下载任务",
                    description = "在作品详情页点右下角「下载」，选一条直链就会在这里显示进度。",
                    icon = GalIcons.download,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(tasks, key = { it.id }) { task ->
                    DownloadTaskCard(
                        task = task,
                        speed = speeds[task.id] ?: 0L,
                        onOpen = {
                            val error = vm.openDownloaded(context, task.id)
                            if (error != null) Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                        },
                        onResume = { vm.resumeDownload(task.id) },
                        onPause = { vm.pauseDownload(task.id) },
                        onRemove = { pendingRemove = task },
                    )
                }
            }
        }
    }

    val removing = pendingRemove
    if (removing != null) {
        OverlayDialog(
            show = true,
            title = "移除下载任务",
            summary = "「${removing.title}」会被移除，已经下载的文件也会一起删掉，这一步不能撤销。",
            onDismissRequest = { pendingRemove = null },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(text = "取消", onClick = { pendingRemove = null })
                Button(
                    onClick = {
                        vm.removeDownload(removing.id)
                        pendingRemove = null
                    },
                ) {
                    Text("移除")
                }
            }
        }
    }
}

/** 单条下载任务卡：标题、进度条、状态行、Wi-Fi 暂停提示、速度行与操作按钮。 */
@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    speed: Long,
    onOpen: () -> Unit,
    onResume: () -> Unit,
    onPause: () -> Unit,
    onRemove: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(14.dp),
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
    ) {
        Text(
            text = task.title,
            style = MiuixTheme.textStyles.title4,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { if (task.finished) 1f else task.progress },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = buildString {
                        append(task.statusLabel)
                        // 状态行只在真正下载中时标分片数，暂停 / 失败时这个数字没意义。
                        if (task.status == 1) {
                            append(if (task.segments > 1) " · ${task.segments} 分片" else " · 单线程")
                        }
                        if (task.total > 0) {
                            append(" · ${(task.progress * 100).toInt()}%")
                            append(" · ${formatBytes(task.bytes)} / ${formatBytes(task.total)}")
                        }
                    },
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                if (task.wifiPaused) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "已暂停：当前是移动流量且文件超过 100MB，连接 Wi-Fi 后点继续，或点「继续」用流量下载",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.error,
                    )
                }
                if (!task.finished && !task.failed) {
                    // 速度与剩余时间一直显示：还没算出速度时写「正在连接」，
                    // 有速度就同时给剩多少时间，不让这两行一会儿有一会儿没有。
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            if (speed > 0) {
                                append(formatBytes(speed))
                                append("/s")
                                if (task.total > task.bytes) {
                                    append(" · 剩余 ")
                                    append(formatEta((task.total - task.bytes) / speed))
                                } else {
                                    append(" · 总大小未知")
                                }
                            } else {
                                append("正在连接…")
                            }
                        },
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
            }
            TextButton(
                text = when {
                    task.finished -> "打开"
                    task.paused || task.failed -> "继续"
                    else -> "暂停"
                },
                onClick = when {
                    task.finished -> onOpen
                    task.paused || task.failed -> onResume
                    else -> onPause
                },
            )
            TextButton(text = "移除", onClick = onRemove)
        }
    }
}

/** 1.2 MB / 640 KB 这类可读大小（规格第 11 节）。 */
private fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format("%.2f GB", bytes / 1073741824.0)
    bytes >= 1L shl 20 -> String.format("%.1f MB", bytes / 1048576.0)
    bytes >= 1024L -> String.format("%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}

/** 剩余时间：小于 1 分钟写秒，小于 1 小时写分:秒，再长写时:分:秒（规格第 11 节）。 */
private fun formatEta(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    return when {
        s < 60 -> "${s} 秒"
        s < 3600 -> String.format("%d:%02d", s / 60, s % 60)
        else -> String.format("%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
    }
}
