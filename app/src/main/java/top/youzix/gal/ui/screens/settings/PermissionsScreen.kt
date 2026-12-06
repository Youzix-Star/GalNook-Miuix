package top.youzix.gal.ui.screens.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.components.GalPageScaffold
import top.youzix.gal.ui.icons.GalIcons
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AddWindow
import top.yukonga.miuix.kmp.icon.symbol.MobileNetwork
import top.yukonga.miuix.kmp.icon.symbol.Notifications
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 权限页：摘要 + 五张权限卡（应用列表 / 通知 / 悬浮窗 / 网络 / 下载目录）。
 *
 * 应用列表与悬浮窗的状态在权限页里实时读取；从系统设置返回时会重新检查一次。
 */
@Composable
fun PermissionsScreen(vm: GalViewModel, onBack: () -> Unit) {
    val profile by vm.profile.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }

    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { refreshTick++ }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        refreshTick++
        vm.refreshInstalled(force = true)
    }

    val notificationGranted = remember(refreshTick) {
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
    }
    val overlayGranted = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val appListGranted = profile.appListGranted
    val grantedCount = listOf(appListGranted, notificationGranted, overlayGranted).count { it }

    fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { settingsLauncher.launch(intent) }
    }

    fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { settingsLauncher.launch(intent) }
    }

    GalPageScaffold(title = "权限", onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                insideMargin = PaddingValues(16.dp),
                colors = CardDefaults.defaultColors(
                    color = MiuixTheme.colorScheme.primaryContainer,
                    contentColor = MiuixTheme.colorScheme.onPrimaryContainer,
                ),
            ) {
                Text(
                    text = "已允许 $grantedCount / 3 项",
                    style = MiuixTheme.textStyles.title4,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "这些权限只在本机使用，不会上传任何数据，随时可以在系统设置里收回。",
                    style = MiuixTheme.textStyles.footnote1,
                )
            }

            Spacer(Modifier.height(14.dp))
            val appCount = profile.installed.count { !it.system }
            PermissionCard(
                title = "应用列表",
                description = "读取已安装应用的名称，用来判断这部作品是不是已经装在手机上。" +
                    "未允许时只能看到系统应用，检测不到游戏。",
                granted = appListGranted,
                grantedDetail = if (appCount > 0) "已允许（$appCount 个应用）" else "已允许",
                icon = GalIcons.list,
                action = if (appListGranted) "去设置" else "去授权",
                onAction = { openAppSettings() },
                extra = {
                    TextButton(
                        text = if (profile.scanning) "检测中…" else "重新检测",
                        enabled = !profile.scanning,
                        onClick = { vm.refreshInstalled(force = true) },
                    )
                },
            )

            Spacer(Modifier.height(12.dp))
            PermissionCard(
                title = "通知",
                description = "下载完成、攻略导入结果等提示会走系统通知。",
                granted = notificationGranted,
                icon = MiuixIcons.Symbol.Notifications,
                action = if (notificationGranted) "去设置" else "去授权",
                onAction = {
                    if (!notificationGranted && Build.VERSION.SDK_INT >= 33) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openAppSettings()
                    }
                },
            )

            Spacer(Modifier.height(12.dp))
            PermissionCard(
                title = "显示在其他应用上层",
                description = "悬浮攻略需要它：退到桌面、切进游戏之后窗口还在，可以拖动、长按任意一角缩放。",
                granted = overlayGranted,
                icon = MiuixIcons.Symbol.AddWindow,
                action = if (overlayGranted) "去设置" else "去授权",
                onAction = { openOverlaySettings() },
            )

            Spacer(Modifier.height(12.dp))
            PermissionCard(
                title = "网络",
                description = "访问 NextMoe、VNDB、SearchGal 等数据源，安装时已授予。",
                granted = true,
                grantedDetail = "已允许",
                icon = MiuixIcons.Symbol.MobileNetwork,
                action = null,
                onAction = {},
            )

            Spacer(Modifier.height(12.dp))
            PermissionCard(
                title = "下载目录",
                description = "文件保存在应用专属目录，不需要额外授权，卸载应用时一起删除。",
                granted = null,
                icon = GalIcons.folder,
                action = null,
                onAction = {},
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** 一条权限：图标 + 标题 + 状态徽章 + 用途 + 动作按钮。 */
@Composable
private fun PermissionCard(
    title: String,
    description: String,
    granted: Boolean?,
    icon: VariableSymbol,
    grantedDetail: String = "已允许",
    action: String?,
    onAction: () -> Unit,
    extra: (@Composable () -> Unit)? = null,
) {
    val badgeColor = when (granted) {
        true -> MiuixTheme.colorScheme.primaryContainer
        false -> MiuixTheme.colorScheme.errorContainer
        null -> MiuixTheme.colorScheme.surfaceContainerHighest
    }
    val badgeTextColor = when (granted) {
        true -> MiuixTheme.colorScheme.onPrimaryContainer
        false -> MiuixTheme.colorScheme.onErrorContainer
        null -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    val badgeText = when (granted) {
        true -> grantedDetail
        false -> "未允许"
        null -> "无需授权"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(16.dp),
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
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
            Spacer(Modifier.width(10.dp))
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MiuixTheme.textStyles.footnote1,
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = badgeColor,
                contentColor = badgeTextColor,
            ) {
                Text(
                    text = badgeText,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MiuixTheme.textStyles.footnote2,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        if (action != null || extra != null) {
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                extra?.invoke()
                if (action != null) {
                    TextButton(text = action, onClick = onAction)
                }
            }
        }
    }
}
