package top.youzix.gal.ui.screens.pan

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.youzix.gal.data.PanAccounts
import top.youzix.gal.data.PanResolver
import top.youzix.gal.data.PanSite
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalPageScaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 每一行网盘站点的快照：登录态直接读本机 SharedPreferences，退出后靠 version 重建。 */
private data class PanAccountRow(
    val site: PanSite,
    val canLogin: Boolean,
    val loggedIn: Boolean,
)

/**
 * 网盘账号：列出 [PanResolver.sites] 的登录状态，逐站提供「登录 / 退出」。
 *
 * 只有 [PanAccounts.loginUrls] 里有的站点能登录，其余站点显示「内置 / —」。
 * 退出登录会同时清掉本机 Cookie 与 WebView 里的 Cookie，然后重建整页刷新状态。
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun PanAccountsScreen(
    vm: GalViewModel,
    onBack: () -> Unit,
    onLogin: (siteId: String) -> Unit,
) {
    // 退出登录后改这个值就会重建列表，状态立刻刷新。
    var version by remember { mutableIntStateOf(0) }
    val rows = remember(version) {
        PanResolver.sites.map { site ->
            PanAccountRow(
                site = site,
                canLogin = PanAccounts.loginUrls.containsKey(site.id),
                loggedIn = PanAccounts.isLoggedIn(site.id),
            )
        }
    }

    GalPageScaffold(title = "网盘账号", onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(
                text = "登录后，应用内浏览器打开该网盘的分享页就能直接解析出直链，不需要外部解析接口。" +
                    "Cookie 只保存在本机，退出登录会一并清掉。",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(14.dp))
            rows.forEach { row ->
                PanAccountItem(
                    row = row,
                    onLogin = { onLogin(row.site.id) },
                    onLogout = {
                        PanAccounts.clear(row.site.id)
                        PanAccounts.clearWebViewCookie(row.site.id)
                        version++
                    },
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = "点「登录」会在应用内打开该网盘的登录页（按桌面端访问），在页面里登录完成后，回到这里点" +
                    "「保存登录状态」，应用就会把登录 Cookie 存到本机。只保存登录后的 Cookie 与 123 云盘的本地令牌，" +
                    "不保存账号密码。",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "免登录就能解析的分享（蓝奏云、公开的夸克 / UC 分享）不登录也能用；百度、115、123 这类" +
                    "必须先登录的分享，登录后才会给出直链。",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

/** 一站一行：左侧站点名 + 状态，右侧登录 / 退出，不可登录的站点只显示文字。 */
@Composable
private fun PanAccountItem(
    row: PanAccountRow,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
) {
    val statusLabel = when {
        row.loggedIn -> "已登录"
        row.site.builtIn -> "免登录可解析"
        row.canLogin -> "未登录"
        else -> "暂未内置解析"
    }
    val statusColor = if (row.loggedIn || row.site.builtIn) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = row.site.name,
                style = MiuixTheme.textStyles.title4,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = statusLabel,
                style = MiuixTheme.textStyles.footnote1,
                color = statusColor,
            )
        }
        when {
            row.canLogin && row.loggedIn -> TextButton(text = "退出", onClick = onLogout)
            row.canLogin -> TextButton(text = "登录", onClick = onLogin)
            row.site.builtIn -> Text(
                text = "内置",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            else -> Text(
                text = "—",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}
