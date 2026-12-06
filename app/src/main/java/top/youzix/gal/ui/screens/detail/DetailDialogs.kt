package top.youzix.gal.ui.screens.detail

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import top.youzix.gal.core.ResourceSource
import top.youzix.gal.data.PushServer
import top.youzix.gal.ui.DetailState
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.icons.GalIcons
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val ApkStations = listOf("稻荷", "紫缘", "galgamex", "真红", "鲲", "touchgal")

private fun ResourceSource.mayContainApk(): Boolean {
    val p = platform.lowercase()
    return ApkStations.any { p.contains(it) }
}

private fun String.hostOf(url: String): String = runCatching {
    java.net.URI(url).host ?: url
}.getOrDefault(url)

/** "上次测速" relative time, Chinese. */
private fun agoText(speedAt: Long): String {
    if (speedAt <= 0) return "还没测过"
    val elapsed = System.currentTimeMillis() - speedAt
    val minutes = elapsed / 60000
    return when {
        minutes < 1 -> "刚刚"
        minutes < 60 -> "$minutes 分钟前"
        minutes < 60 * 24 -> "${minutes / 60} 小时前"
        else -> "${minutes / (60 * 24)} 天前"
    }
}

/**
 * Download dialog: NextMoe direct links with speed test, plus the SearchGal no-login mirror
 * list grouped by resource station (collapsed by default to keep the LazyColumn cheap).
 */
@Composable
fun DownloadDialog(
    vm: GalViewModel,
    state: DetailState,
    title: String,
    onlySearchGal: Boolean,
    expandedPlatforms: MutableMap<String, Boolean>,
    onClose: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val speedResults = state.speedResults
    val fastest = speedResults.filter { it.second >= 0 }.minByOrNull { it.second }
    val fastestUrl = fastest?.first?.substringAfter("|", "")
    val resources = state.resources

    OverlayDialog(
        show = true,
        title = "下载与免登录直链",
        onDismissRequest = onClose,
    ) {
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            if (!onlySearchGal && state.speedTesting) {
                item {
                    Text(
                        text = "正在给可用链接测速…",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            if (!onlySearchGal && !state.speedTesting && speedResults.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "上次测速：${agoText(state.speedAt)}",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(text = "重新测速", onClick = { vm.speedTestDownloads() })
                    }
                    Text(
                        text = fastest?.let { "最快：${it.first.substringBefore("|")}（${it.second} ms）" }
                            ?: "全部链接都不可用",
                        style = MiuixTheme.textStyles.footnote1,
                    )
                }
                items(speedResults, key = { it.first }) { result ->
                    val name = result.first.substringBefore("|")
                    val url = result.first.substringAfter("|", "")
                    val ms = result.second
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onClose()
                                onOpenUrl(url)
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = name,
                                style = MiuixTheme.textStyles.footnote1,
                                fontWeight = if (url == fastestUrl) FontWeight.Bold else FontWeight.Normal,
                            )
                            Text(
                                text = url.hostOf(url),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = if (ms < 0) "不可用" else "$ms ms",
                            style = MiuixTheme.textStyles.footnote2,
                            color = when {
                                ms < 0 -> MiuixTheme.colorScheme.error
                                url == fastestUrl -> MiuixTheme.colorScheme.primary
                                else -> MiuixTheme.colorScheme.onSurfaceVariantSummary
                            },
                        )
                        TextButton(
                            text = "打开",
                            onClick = {
                                onClose()
                                onOpenUrl(url)
                            },
                        )
                    }
                }
            }
            if (state.resourcesLoading && resources.isEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), size = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "正在从 SearchGal 聚合免登录直链（首次查询约 15–30 秒）…",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
            if (resources.isEmpty() && !state.resourcesLoading && speedResults.isEmpty()) {
                item {
                    Text(
                        text = "这部作品暂无免登录直链资源。可以下载「生肉硬盘版」再配一份汉化补丁。",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    TextButton(text = "重试", onClick = { vm.retryResources() })
                }
            }
            if (resources.isNotEmpty()) {
                item {
                    val total = resources.sumOf { it.items.size }
                    Text(
                        text = buildString {
                            append("共 $total 条免登录直链 · ${resources.size} 个资源站")
                            if (state.resourcesLoading) append("（仍在查询，站点陆续加入…）")
                        },
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                val apkStations = resources.filter { it.mayContainApk() }
                val otherStations = resources.filterNot { it.mayContainApk() }
                if (apkStations.isNotEmpty()) {
                    item {
                        Text(
                            text = "可能含有 APK 的资源站",
                            style = MiuixTheme.textStyles.footnote1,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
                items(apkStations, key = { it.platform }) { station ->
                    StationSection(
                        station = station,
                        title = title,
                        expanded = expandedPlatforms[station.platform] == true,
                        onToggle = { expandedPlatforms[station.platform] = expandedPlatforms[station.platform] != true },
                        onOpenUrl = { url ->
                            onClose()
                            onOpenUrl(url)
                        },
                    )
                }
                if (otherStations.isNotEmpty()) {
                    item {
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        Text(
                            text = "其他资源站",
                            style = MiuixTheme.textStyles.footnote1,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                items(otherStations, key = { it.platform }) { station ->
                    StationSection(
                        station = station,
                        title = title,
                        expanded = expandedPlatforms[station.platform] == true,
                        onToggle = { expandedPlatforms[station.platform] = expandedPlatforms[station.platform] != true },
                        onOpenUrl = { url ->
                            onClose()
                            onOpenUrl(url)
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(text = "关闭", onClick = onClose)
            if (!onlySearchGal && speedResults.isEmpty() && !state.speedTesting) {
                Button(enabled = !state.speedTesting, onClick = { vm.speedTestDownloads() }) {
                    Text("开始测速")
                }
            }
            if (fastestUrl != null) {
                Button(onClick = {
                    onClose()
                    onOpenUrl(fastestUrl)
                }) { Text("打开最快链接") }
            }
            TextButton(text = "重试", onClick = { vm.retryResources() })
        }
    }
}

@Composable
private fun StationSection(
    station: ResourceSource,
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    Column(Modifier.padding(vertical = 2.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = station.platform,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${station.items.size} 条",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.width(12.dp))
            GalIcon(
                symbol = if (expanded) GalIcons.expandLess else GalIcons.expandMore,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
        }
        if (expanded) {
            val sorted = station.items.sortedWith(
                compareByDescending<top.youzix.gal.core.ResourceItem> {
                    title.isNotBlank() && it.name.contains(title, ignoreCase = true)
                }.thenByDescending { it.name.contains("apk", ignoreCase = true) },
            ).take(40)
            sorted.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenUrl(item.url) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = item.name.ifBlank { "未命名资源" },
                            style = MiuixTheme.textStyles.footnote2,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.url.hostOf(item.url),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(text = "打开", onClick = { onOpenUrl(item.url) })
                }
            }
            if (station.items.size > 40) {
                Text(
                    text = "只显示前 40 条，共 ${station.items.size} 条；折叠后可切换其它站点。",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

/** LAN push dialog: exposes PushServer addresses and connected devices. */
@Composable
fun PushDialog(vm: GalViewModel, context: Context, onClose: () -> Unit) {
    var devices by remember { mutableStateOf(listOf<PushServer.DeviceInfo>()) }
    LaunchedEffect(Unit) {
        vm.pushEnsureStarted()
        while (true) {
            devices = vm.pushDevices()
            delay(2000)
        }
    }
    val addresses = vm.pushAddresses()
    OverlayDialog(
        show = true,
        title = "推送到局域网设备",
        onDismissRequest = onClose,
    ) {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            Text("局域网地址", style = MiuixTheme.textStyles.footnote1, fontWeight = FontWeight.SemiBold)
            if (addresses.isEmpty()) {
                Text(
                    "没有找到局域网地址，检查一下 Wi-Fi 是否连接",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else {
                addresses.forEachIndexed { index, ip ->
                    Text(
                        text = "http://$ip:8787",
                        style = MiuixTheme.textStyles.body2,
                        fontWeight = FontWeight.SemiBold,
                        color = if (index == 0) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (devices.isEmpty()) "已连接设备" else "已连接设备 · ${devices.size}",
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.SemiBold,
            )
            if (devices.isEmpty()) {
                Text(
                    "还没有设备打开这个地址；设备打开后会出现在这里，点它右侧的「推送」把当前作品发过去。",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else {
                devices.forEach { device ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(device.name, style = MiuixTheme.textStyles.body2, modifier = Modifier.weight(1f))
                        TextButton(
                            text = "推送",
                            onClick = {
                                vm.pushToDevice(device.did) { ok ->
                                    Toast.makeText(
                                        context,
                                        if (ok) "已推送到 ${device.name}" else "推送失败：作品信息还没加载完",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "已推送 ${vm.pushCount()} 部作品到推送页",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(
                text = "手机和访问设备要连同一个 Wi-Fi；推送只在应用运行期间共享，停止共享或退出应用后地址失效。",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(
                text = "复制地址",
                enabled = addresses.isNotEmpty(),
                onClick = {
                    if (addresses.isNotEmpty()) {
                        copyText(context, "推送地址", "http://${addresses.first()}:8787")
                        Toast.makeText(context, "地址已复制", Toast.LENGTH_SHORT).show()
                    }
                },
            )
            TextButton(text = "停止共享", onClick = onClose)
            Button(onClick = onClose) { Text("关闭") }
        }
    }
}
