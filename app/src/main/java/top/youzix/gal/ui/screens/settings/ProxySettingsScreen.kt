package top.youzix.gal.ui.screens.settings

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.components.GalPageScaffold
import top.youzix.gal.ui.icons.GalIcons
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 代理加速：添加候选线路、逐条测速、选用与删除，恢复官方直连。
 *
 * 候选线路只在内存里（ViewModel 不持久化），重启应用后需要重新添加。
 */
@Composable
fun ProxySettingsScreen(vm: GalViewModel, onBack: () -> Unit) {
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    var newApiUrl by remember { mutableStateOf("") }

    GalPageScaffold(title = "代理加速", onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = "给 NextMoe 请求换线路。测速会真实请求 works?limit=1 并记录毫秒。",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (settings.apiBase.isBlank()) {
                    "当前使用：官方直连"
                } else {
                    "当前使用：${settings.apiBase}"
                },
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    value = TextFieldValue(newApiUrl),
                    onValueChange = { newApiUrl = it.text },
                    modifier = Modifier.weight(1f),
                    label = "添加线路（https://…）",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        vm.addApiCandidate(newApiUrl)
                        newApiUrl = ""
                    },
                ) {
                    Text("添加")
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    enabled = !settings.speedTesting,
                    onClick = { vm.testApiCandidates() },
                ) {
                    Text(if (settings.speedTesting) "测速中…" else "开始测速")
                }
                Spacer(Modifier.width(8.dp))
                TextButton(
                    text = "恢复官方直连",
                    enabled = settings.apiBase.isNotBlank(),
                    onClick = { vm.setApiBase("") },
                )
            }
            Spacer(Modifier.height(8.dp))
            if (settings.apiCandidates.isEmpty()) {
                Text(
                    text = "还没有候选线路。在上面填入以 http 开头的线路地址，添加后可以测速并选用。",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else {
                settings.apiCandidates.forEach { base ->
                    ApiCandidateCard(
                        base = base,
                        milliseconds = settings.speedResults[base],
                        selected = settings.apiBase == base,
                        onUse = { vm.setApiBase(base) },
                        onDelete = { vm.removeApiCandidate(base) },
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun ApiCandidateCard(
    base: String,
    milliseconds: Long?,
    selected: Boolean,
    onUse: () -> Unit,
    onDelete: () -> Unit,
) {
    val status = when {
        milliseconds == null -> if (selected) "当前使用 · 未测速" else "未测速"
        milliseconds < 0 -> "不可用（超时或被拦截）"
        else -> (if (selected) "当前使用 · " else "") + "${milliseconds}ms"
    }
    val statusColor = if (milliseconds != null && milliseconds >= 0) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        colors = CardDefaults.defaultColors(
            color = if (selected) {
                MiuixTheme.colorScheme.secondaryContainer
            } else {
                MiuixTheme.colorScheme.surfaceContainer
            },
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = base,
                    style = MiuixTheme.textStyles.footnote1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(text = status, style = MiuixTheme.textStyles.footnote2, color = statusColor)
            }
            if (!selected) {
                TextButton(text = "使用", onClick = onUse)
            }
            IconButton(onClick = onDelete) {
                GalIcon(
                    symbol = GalIcons.delete,
                    contentDescription = "删除这条线路",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
