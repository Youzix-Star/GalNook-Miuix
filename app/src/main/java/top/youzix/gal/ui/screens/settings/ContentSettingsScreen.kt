package top.youzix.gal.ui.screens.settings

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalChip
import top.youzix.gal.ui.components.GalPageScaffold
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 内容设置：R18 开关（3 秒倒计时确认）、优先加载三选一、仅加载 SearchGal。
 */
@Composable
fun ContentSettingsScreen(vm: GalViewModel, onBack: () -> Unit) {
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    var showNsfwDialog by remember { mutableStateOf(false) }
    var nsfwCountdown by remember { mutableIntStateOf(3) }

    // 开启 R18 之前必须等满 3 秒，确认按钮在此之前不可点；关闭不需要确认。
    LaunchedEffect(showNsfwDialog) {
        if (showNsfwDialog) {
            nsfwCountdown = 3
            while (nsfwCountdown > 0) {
                delay(1000)
                nsfwCountdown -= 1
            }
        }
    }

    GalPageScaffold(title = "内容", onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            SectionTitle("下载")
            SwitchRow(
                title = "显示 R18 内容",
                subtitle = "关闭后请求会过滤 nsfw 作品",
                checked = settings.nsfw,
                onChange = { on ->
                    if (on) {
                        showNsfwDialog = true
                    } else {
                        vm.setNsfw(false)
                    }
                },
            )
            Spacer(Modifier.height(18.dp))
            SectionTitle("优先加载")
            Text(
                text = "「全部」列表前 16 行先放选中的来源；混合则沿用现在的两源混排。",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("mix" to "混合", "nextmoe" to "NextMoe", "vndb" to "VNDB").forEach { (value, label) ->
                    GalChip(
                        text = label,
                        selected = settings.loadPriority == value,
                        onClick = { vm.setLoadPriority(value) },
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            SwitchRow(
                title = "仅加载 SearchGal",
                subtitle = "开启后下载只查设置里的 SearchGal 实例，不再用内置线路补缺",
                checked = settings.onlySearchGal,
                onChange = { vm.setOnlySearchGal(it) },
            )
            Spacer(Modifier.height(28.dp))
        }
    }

    if (showNsfwDialog) {
        OverlayDialog(
            show = true,
            title = "开启 R18 内容",
            summary = "R18 作品可能包含成人向描写，长期接触可能影响身心健康。" +
                "开启后列表与详情会显示这部分内容，随时可以再关掉。",
            onDismissRequest = { showNsfwDialog = false },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(text = "取消", onClick = { showNsfwDialog = false })
                Button(
                    enabled = nsfwCountdown <= 0,
                    onClick = {
                        showNsfwDialog = false
                        vm.setNsfw(true)
                    },
                ) {
                    Text(if (nsfwCountdown > 0) "请稍候 ${nsfwCountdown}s" else "我已了解，开启")
                }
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
