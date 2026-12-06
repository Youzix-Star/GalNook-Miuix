package top.youzix.gal.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import kotlin.math.roundToInt
import top.youzix.gal.data.DownloadCenter
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalChip
import top.youzix.gal.ui.components.GalPageScaffold
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 通用设置：界面、下载、数据源三段。
 *
 * 开关、滑块、chips 全部即时保存；只有下载路径对话框和两个数据源输入框有显式「保存」。
 */
@Composable
fun GeneralSettingsScreen(vm: GalViewModel, onBack: () -> Unit) {
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showPathDialog by remember { mutableStateOf(false) }
    val ymgalField = rememberTextFieldState(settings.ymgalClientId)
    val searchGalField = rememberTextFieldState(settings.searchGalBaseUrl)

    GalPageScaffold(title = "通用", onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            SectionTitle("界面")
            SwitchRow(
                title = "隐藏状态栏（沉浸顶栏）",
                subtitle = "默认开启，状态栏向下滑可临时呼出；关掉后顶部恢复系统状态栏",
                checked = settings.hideStatusBar,
                onChange = { vm.setHideStatusBar(it) },
            )
            SwitchRow(
                title = "默认软件内访问",
                subtitle = "开启后点下载链接直接用应用内浏览器打开，不再弹窗询问",
                checked = settings.openInApp,
                onChange = { vm.setOpenInApp(it) },
            )
            SwitchRow(
                title = "自动检查更新",
                subtitle = "每次进入应用检查一次新版本；关掉后只能手动在关于页检查",
                checked = settings.autoCheckUpdate,
                onChange = { vm.setAutoCheckUpdate(it) },
            )

            Spacer(Modifier.height(16.dp))
            SectionTitle("下载")
            SwitchRow(
                title = "多线程分片下载",
                subtitle = "默认关闭，所有下载都单线程；开启后支持 Range 的直链按多分片并发，速度更快，" +
                    "断点续传与暂停继续不受影响",
                checked = settings.multiThreadDownload,
                onChange = { vm.setMultiThreadDownload(it) },
            )
            SwitchRow(
                title = "大文件仅 Wi-Fi 提示",
                subtitle = "移动流量下超过 100MB 的下载自动暂停并通知，连接 Wi-Fi 后在下载页点继续，" +
                    "或点「继续」选择用流量下载",
                checked = settings.wifiGuard,
                onChange = { vm.setWifiGuard(it) },
            )
            if (settings.multiThreadDownload) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(text = "分片并发数", style = MiuixTheme.textStyles.footnote1)
                        Text(
                            text = "每个下载任务同时拉取的分片数量（2–16，默认 8）",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Slider(
                            value = settings.downloadSegments.toFloat(),
                            onValueChange = { vm.setDownloadSegments(it.roundToInt()) },
                            valueRange = 2f..16f,
                            steps = 13,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "${settings.downloadSegments} 片",
                        style = MiuixTheme.textStyles.footnote1,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(text = "下载路径", style = MiuixTheme.textStyles.footnote1)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = vm.downloadDirPath(),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                TextButton(text = "修改", onClick = { showPathDialog = true })
            }
            SwitchRow(
                title = "失败后重试检测",
                subtitle = "某条线路检测失败时再检测一次，达到设定次数才判定不可用",
                checked = settings.downloadRetry,
                onChange = { vm.setDownloadRetry(it) },
            )
            if (settings.downloadRetry) {
                Text(
                    text = "重试次数",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..5).forEach { count ->
                        GalChip(
                            text = "$count 次",
                            selected = settings.downloadRetryCount == count,
                            onClick = { vm.setDownloadRetryCount(count) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionTitle("数据源")
            TextField(
                state = ymgalField,
                modifier = Modifier.fillMaxWidth(),
                label = "月幕 client_id（可空，留空用公共凭证）",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            Spacer(Modifier.height(12.dp))
            TextField(
                state = searchGalField,
                modifier = Modifier.fillMaxWidth(),
                label = "SearchGal 实例地址（2DFan 等资源聚合）",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    vm.setYmgalCredentials(ymgalField.text.toString(), "")
                    vm.setSearchGalBaseUrl(searchGalField.text.toString())
                    Toast.makeText(context, "已保存", Toast.LENGTH_SHORT).show()
                },
            ) {
                Text("保存")
            }
            Spacer(Modifier.height(28.dp))
        }
    }

    if (showPathDialog) {
        DownloadPathDialog(
            initial = vm.downloadDirPath(),
            onDismiss = { showPathDialog = false },
            onSave = { path ->
                vm.setDownloadDir(path)
                showPathDialog = false
                Toast.makeText(context, "已保存", Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@Composable
private fun DownloadPathDialog(
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val field = rememberTextFieldState(initial)
    OverlayDialog(
        show = true,
        title = "下载路径",
        onDismissRequest = onDismiss,
    ) {
        TextField(
            state = field,
            modifier = Modifier.fillMaxWidth(),
            label = "完整文件夹路径",
            useLabelAsPlaceholder = true,
            lineLimits = TextFieldLineLimits.SingleLine,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "文件夹不存在会自动创建；不可写时自动退回应用私有目录。默认 ${DownloadCenter.DEFAULT_DIR}",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(text = "取消", onClick = onDismiss)
            Button(onClick = { onSave(field.text.toString()) }) {
                Text("保存")
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(bottom = 4.dp),
        style = MiuixTheme.textStyles.title3,
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MiuixTheme.textStyles.footnote1)
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
