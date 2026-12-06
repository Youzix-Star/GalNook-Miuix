package top.youzix.gal.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.youzix.gal.BuildConfig
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.LocalGalBackdrop
import top.youzix.gal.ui.theme.GalPalettes
import top.youzix.gal.ui.theme.LocalGalDarkTheme
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Minimal OS4-style settings page for the first milestone: appearance controls plus an about
 * block. Everything else from the old GalNook settings suite is intentionally left out.
 */
@Composable
fun GalSettingsScreen(
    vm: GalViewModel,
    onOpenAbout: () -> Unit,
) {
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val backdrop = LocalGalBackdrop.current
    val scrollBehavior = MiuixScrollBehavior()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
            contentPadding = PaddingValues(bottom = 120.dp),
        ) {
            item { Spacer(Modifier.height(112.dp)) }
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        text = "外观",
                        style = MiuixTheme.textStyles.title3,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 20.dp,
                        insideMargin = PaddingValues(16.dp),
                        colors = CardDefaults.defaultColors(
                            color = MiuixTheme.colorScheme.surfaceContainerHigh,
                        ),
                    ) {
                        SwitchRow(
                            title = "动态取色（莫奈取色）",
                            subtitle = "Android 12+ 从壁纸生成配色；关掉后使用下面的内置配色",
                            checked = settings.dynamicColor,
                            onCheckedChange = { vm.setDynamicColor(it) },
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(text = "内置颜色", style = MiuixTheme.textStyles.footnote1)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GalPalettes.forEachIndexed { index, palette ->
                                VibeChip(
                                    label = palette.name,
                                    selected = settings.paletteIndex == index && !settings.dynamicColor,
                                    onClick = {
                                        vm.setPalette(index)
                                        if (settings.dynamicColor) vm.setDynamicColor(false)
                                    },
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(text = "深色模式", style = MiuixTheme.textStyles.footnote1)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DarkMode.entries.forEach { mode ->
                                VibeChip(
                                    label = mode.label,
                                    selected = settings.darkMode == mode.value,
                                    onClick = { vm.setDarkMode(mode.value) },
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        SwitchRow(
                            title = "预测性返回",
                            subtitle = "Android 13+ 的返回手势跟随系统动画",
                            checked = settings.predictiveBack,
                            onCheckedChange = { vm.setPredictiveBack(it) },
                        )
                    }

                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = "关于",
                        style = MiuixTheme.textStyles.title3,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenAbout),
                        cornerRadius = 20.dp,
                        insideMargin = PaddingValues(16.dp),
                        colors = CardDefaults.defaultColors(
                            color = MiuixTheme.colorScheme.surfaceContainerHigh,
                        ),
                    ) {
                        Text(text = "GalNook", style = MiuixTheme.textStyles.title4)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "版本 ${BuildConfig.VERSION_NAME} · 包名 ${BuildConfig.APPLICATION_ID}",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "界面基于 Miuix 0.9.5-rc04（OS4 玻璃设计语言）重写；交互与动效思路参考 Melox（GPLv3）。",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "整体以 GPLv3 发布，上游 GalNook 为 MIT 协议，声明见仓库 NOTICE。",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = "当前为精简重写版：只保留首页与设置，作品详情、搜索、下载等功能后续补充。",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }

        GlassTopAppBar(
            title = "设置",
            backdrop = backdrop,
            scrollBehavior = scrollBehavior,
            style = GlassDefaults.style(LocalGalDarkTheme.current),
            actions = {
                IconButton(onClick = {}) {
                    top.yukonga.miuix.kmp.symbol.Symbol(
                        symbol = top.youzix.gal.ui.icons.GalIcons.info,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
            },
        )
    }
}

private enum class DarkMode(val value: String, val label: String) {
    System("system", "跟随系统"),
    Light("light", "浅色"),
    Dark("dark", "深色"),
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MiuixTheme.textStyles.footnote1)
            Text(
                text = subtitle,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun VibeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) MiuixTheme.colorScheme.secondaryContainer
                else MiuixTheme.colorScheme.surfaceContainer,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MiuixTheme.colorScheme.onSecondaryContainer
            else MiuixTheme.colorScheme.onSurface,
        )
    }
}
