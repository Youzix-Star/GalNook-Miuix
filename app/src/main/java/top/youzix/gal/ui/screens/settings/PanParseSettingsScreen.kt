package top.youzix.gal.ui.screens.settings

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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.youzix.gal.data.PanAccounts
import top.youzix.gal.data.PanResolver
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalPageScaffold
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 网盘解析：总开关、网盘账号入口、支持站点状态。
 *
 * 主页原本没有这个入口，本次重写补上；「管理网盘账号」交给上层路由接线。
 */
@Composable
fun PanParseSettingsScreen(
    vm: GalViewModel,
    onBack: () -> Unit,
    onManageAccounts: () -> Unit,
) {
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val loggedInCount = PanResolver.sites.count { PanAccounts.isLoggedIn(it.id) }

    GalPageScaffold(title = "网盘解析", onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            SwitchRow(
                title = "识别网盘分享链接",
                subtitle = "开启后，在应用里点到受支持的网盘分享链接会弹窗询问是否解析，" +
                    "解析在应用内完成，列出文件后可直接下载或复制直链",
                checked = settings.panParse,
                onChange = { vm.setPanParse(it) },
            )

            Spacer(Modifier.height(18.dp))
            SectionTitle("网盘账号")
            Text(
                text = "需要登录才能取直链的网盘，在应用内登录页登录一次即可（登录页按桌面端访问）。" +
                    "只保存登录后的 Cookie 与本地令牌，不保存账号密码，退出登录即清除。",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onManageAccounts) {
                    Text("管理网盘账号")
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (loggedInCount == 0) "还没登录任何网盘" else "已登录 $loggedInCount 家",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }

            Spacer(Modifier.height(18.dp))
            SectionTitle("支持的站点")
            PanResolver.sites.forEach { site ->
                val loggedIn = PanAccounts.isLoggedIn(site.id)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = site.name,
                        modifier = Modifier.weight(1f),
                        style = MiuixTheme.textStyles.footnote1,
                    )
                    Text(
                        text = when {
                            loggedIn -> "已登录"
                            site.builtIn -> "免登录可解析"
                            else -> "需要登录"
                        },
                        style = MiuixTheme.textStyles.footnote2,
                        color = if (loggedIn || site.builtIn) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "说明：解析全部在应用内完成，不使用任何第三方解析接口；" +
                    "下载用应用内多线程分片下载器（2–16 分片，断点续传），" +
                    "进度、速度和剩余时间都在「下载」页显示。",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(28.dp))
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
