package top.youzix.gal.ui.screens.settings

import androidx.compose.foundation.Image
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.youzix.gal.BuildConfig
import top.youzix.gal.R
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.components.GalPageScaffold
import top.youzix.gal.ui.icons.GalIcons
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AccessControl
import top.yukonga.miuix.kmp.icon.symbol.CloudFill
import top.yukonga.miuix.kmp.icon.symbol.Gift
import top.yukonga.miuix.kmp.icon.symbol.Security1
import top.yukonga.miuix.kmp.icon.symbol.SharedMembers
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 设置主页：入口卡列表 + 赞助作者弹窗。
 *
 * 与旧版相比补上了「网盘解析」「代理加速」两个入口（旧版这两个页面没有挂到主页，
 * 功能实际不可达），其余入口、文案与跳转行为保持一致。
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun SettingsHomeScreen(
    vm: GalViewModel,
    onBack: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenContent: () -> Unit,
    onOpenGeneral: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenPan: () -> Unit,
    onOpenProxy: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenThanks: () -> Unit,
) {
    var showReward by remember { mutableStateOf(false) }

    GalPageScaffold(title = "设置", onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            SettingsEntryCard(
                title = "外观",
                subtitle = "动态取色（莫奈取色）与深色模式",
                icon = GalIcons.theme,
                onClick = onOpenAppearance,
            )
            SettingsEntryCard(
                title = "内容",
                subtitle = "R18 内容开关、优先加载与仅加载 SearchGal",
                icon = MiuixIcons.Symbol.AccessControl,
                onClick = onOpenContent,
            )
            SettingsEntryCard(
                title = "通用",
                subtitle = "默认软件内访问、自动检查更新、下载重试",
                icon = GalIcons.settings,
                onClick = onOpenGeneral,
            )
            SettingsEntryCard(
                title = "权限",
                subtitle = "读取已安装应用、通知等权限的授予状态",
                icon = MiuixIcons.Symbol.Security1,
                onClick = onOpenPermissions,
            )
            SettingsEntryCard(
                title = "网盘解析",
                subtitle = "识别网盘分享链接，管理登录账号与支持站点",
                icon = MiuixIcons.Symbol.CloudFill,
                onClick = onOpenPan,
            )
            SettingsEntryCard(
                title = "代理加速",
                subtitle = "给 NextMoe 换线路，测速后选择更快的节点",
                icon = GalIcons.routes,
                onClick = onOpenProxy,
            )
            SettingsEntryCard(
                title = "赞助作者",
                subtitle = "觉得好用可以赞助一下，赞助后不会有额外的特殊功能 QAQ",
                icon = MiuixIcons.Symbol.Gift,
                onClick = { showReward = true },
            )
            SettingsEntryCard(
                title = "关于",
                subtitle = "版本 ${BuildConfig.VERSION_NAME} · 数据来自 NextMoe / VNDB / 月幕 / CnGal",
                icon = GalIcons.info,
                onClick = onOpenAbout,
            )
            SettingsEntryCard(
                title = "特别鸣谢",
                subtitle = "致谢为 GalNook 出力的小伙伴",
                icon = MiuixIcons.Symbol.SharedMembers,
                onClick = onOpenThanks,
            )
            Spacer(Modifier.height(28.dp))
        }
    }

    if (showReward) {
        OverlayDialog(
            show = true,
            title = "赞助作者",
            summary = "觉得好用可以赞助一下，赞助后不会有额外的特殊功能 QAQ",
            onDismissRequest = { showReward = false },
        ) {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.reward_qrcode),
                    contentDescription = "赞赏码",
                    modifier = Modifier.fillMaxWidth(),
                    contentScale = ContentScale.FillWidth,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(onClick = { showReward = false }) {
                    Text("关闭")
                }
            }
        }
    }
}

/** 设置入口卡：左侧图标、中间标题与副标题、右侧箭头。 */
@Composable
private fun SettingsEntryCard(
    title: String,
    subtitle: String,
    icon: VariableSymbol,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
        showIndication = true,
        onClick = onClick,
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
