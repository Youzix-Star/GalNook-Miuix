package top.youzix.gal.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.components.GalPageScaffold
import top.youzix.gal.ui.icons.GalIcons
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Temporary page used by routes that have not been rebuilt with Miuix yet.
 * It is replaced screen-by-screen during the UI rewrite; keeping it around makes the
 * navigation graph complete while the work is in progress.
 */
@Composable
fun GalPlaceholderScreen(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
) {
    GalPageScaffold(
        title = title,
        subtitle = subtitle.orEmpty(),
        onBack = onBack,
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GalIcon(
                    symbol = GalIcons.settings,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Miuix OS4 界面重写中",
                    style = MiuixTheme.textStyles.title4,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "这个页面正在从 Material3 迁移到 Miuix 玻璃风格。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
