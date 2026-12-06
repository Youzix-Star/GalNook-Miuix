package top.youzix.gal.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.components.GalPageScaffold
import top.youzix.gal.ui.icons.GalIcons
import top.youzix.gal.ui.theme.GalPalettes
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 外观设置：动态取色、5 套内置配色、跟随系统、深色模式、预测性返回。
 *
 * 选内置配色会自动关闭动态取色（旧行为），否则选了配色也看不到变化。
 */
@Composable
fun AppearanceSettingsScreen(vm: GalViewModel, onBack: () -> Unit) {
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    var showPaletteDialog by remember { mutableStateOf(false) }
    val systemDark = isSystemInDarkTheme()
    val followSystem = settings.darkMode !in listOf("light", "dark")
    val currentPalette = GalPalettes.getOrElse(settings.paletteIndex) { GalPalettes.first() }

    GalPageScaffold(title = "外观", onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            SwitchRow(
                title = "动态取色（莫奈取色）",
                subtitle = "Android 12+ 从壁纸生成配色；关掉用下面的内置配色",
                checked = settings.dynamicColor,
                onChange = { vm.setDynamicColor(it) },
            )
            Spacer(Modifier.height(8.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 16.dp,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
                showIndication = true,
                onClick = { showPaletteDialog = true },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(text = "内置颜色", style = MiuixTheme.textStyles.footnote1)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "关闭动态取色后生效；选配色会自动关闭动态取色",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Color(currentPalette.seed)),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = currentPalette.name,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(4.dp))
                    GalIcon(
                        symbol = GalIcons.forward,
                        contentDescription = "切换配色",
                        modifier = Modifier.size(20.dp),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            SwitchRow(
                title = "跟随系统外观",
                subtitle = "打开后随手机的深色设置自动切换",
                checked = followSystem,
                onChange = { on ->
                    vm.setDarkMode(if (on) "system" else if (systemDark) "dark" else "light")
                },
            )
            SwitchRow(
                title = "深色模式",
                subtitle = if (followSystem) "打开会关闭「跟随系统外观」" else "关闭则使用浅色主题",
                checked = settings.darkMode == "dark",
                onChange = { on -> vm.setDarkMode(if (on) "dark" else "light") },
            )
            SwitchRow(
                title = "预测性返回",
                subtitle = "Android 13+ 返回手势跟随系统动画；关闭后由应用自己处理返回",
                checked = settings.predictiveBack,
                onChange = { vm.setPredictiveBack(it) },
            )
            Spacer(Modifier.height(28.dp))
        }
    }

    if (showPaletteDialog) {
        OverlayDialog(
            show = true,
            title = "内置颜色",
            summary = "选一套配色会关闭动态取色；5 套配色对应 5 个主题 seed。",
            onDismissRequest = { showPaletteDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                GalPalettes.forEachIndexed { index, palette ->
                    val selected = index == settings.paletteIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                vm.setPalette(index)
                                if (settings.dynamicColor) vm.setDynamicColor(false)
                                showPaletteDialog = false
                            }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(Color(palette.seed)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(text = palette.name, style = MiuixTheme.textStyles.footnote1)
                            Text(
                                text = palette.hint,
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        if (selected) {
                            GalIcon(
                                symbol = GalIcons.check,
                                contentDescription = "当前配色",
                                modifier = Modifier.size(20.dp),
                                tint = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(text = "关闭", onClick = { showPaletteDialog = false })
            }
        }
    }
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
