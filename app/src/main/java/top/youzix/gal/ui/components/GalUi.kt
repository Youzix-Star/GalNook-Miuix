package top.youzix.gal.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import top.youzix.gal.core.AppError
import top.youzix.gal.core.Source
import top.youzix.gal.core.WorkRating
import top.youzix.gal.core.WorkSummary
import top.youzix.gal.core.primaryRating
import top.youzix.gal.ui.icons.GalIcons
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Renders one Miuix variable-weight symbol with the current content color. */
@Composable
fun GalIcon(
    symbol: VariableSymbol,
    contentDescription: String?,
    modifier: Modifier = Modifier.size(24.dp),
    tint: Color = LocalContentColor.current,
    weight: Float = SymbolWeights.Regular,
) {
    Symbol(
        symbol = symbol,
        contentDescription = contentDescription,
        modifier = modifier,
        weight = weight,
        tint = tint,
    )
}

/** Standard page top app bar with an optional back button. */
@Composable
fun GalTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    scrollBehavior: top.yukonga.miuix.kmp.basic.ScrollBehavior? = null,
    bottomContent: @Composable () -> Unit = {},
) {
    TopAppBar(
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    GalIcon(GalIcons.back, contentDescription = "返回", modifier = Modifier.size(24.dp))
                }
            }
        },
        actions = actions,
        scrollBehavior = scrollBehavior,
        bottomContent = bottomContent,
    )
}

/** Page scaffold used by almost every screen. */
@Composable
fun GalPageScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val scrollBehavior = top.yukonga.miuix.kmp.basic.MiuixScrollBehavior()
    Scaffold(
        modifier = modifier,
        topBar = {
            GalGlassTopAppBar(
                title = title,
                subtitle = subtitle,
                onBack = onBack,
                actions = actions,
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = bottomBar,
        content = content,
    )
}

/** App cover image with the original 12dp corner radius and a graceful placeholder. */
@Composable
fun GalCoverImage(
    url: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    cornerRadius: Int = 12,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius.dp))
            .background(MiuixTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isNullOrBlank()) {
            GalIcon(
                GalIcons.image,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        } else {
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/** Rating pill: one source only, mirroring the original "no cross-source averaging" rule. */
@Composable
fun GalRatingPill(rating: WorkRating?, modifier: Modifier = Modifier) {
    if (rating == null) {
        Text(
            text = "暂无评分",
            modifier = modifier,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        return
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MiuixTheme.colorScheme.secondaryContainer,
        contentColor = MiuixTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = rating.display,
                style = MiuixTheme.textStyles.footnote2,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = rating.scaleLabel,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = rating.sourceLabel,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

/** Section header with a main title, subtitle and optional trailing content. */
@Composable
fun GalSectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MiuixTheme.textStyles.title3)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        trailing?.invoke()
    }
}

/** Pill chip used for sorting/filtering. */
@Composable
fun GalChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (selected) {
            MiuixTheme.colorScheme.secondaryContainer
        } else {
            MiuixTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (selected) {
            MiuixTheme.colorScheme.onSecondaryContainer
        } else {
            MiuixTheme.colorScheme.onSurfaceContainerHigh
        },
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            style = MiuixTheme.textStyles.footnote1,
            maxLines = 1,
        )
    }
}

@Composable
fun GalLoadingBox(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
fun GalEmptyState(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    icon: VariableSymbol = GalIcons.search,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GalIcon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(12.dp))
        Text(text = title, style = MiuixTheme.textStyles.title4)
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

/** Error dialog with the original "copy error report" affordance. */
@Composable
fun GalErrorDialog(
    error: AppError?,
    onDismiss: () -> Unit,
    networkHint: Boolean = false,
    onRetry: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val msg = error ?: return
    OverlayDialog(
        show = true,
        title = msg.title,
        summary = buildString {
            append(msg.detail.take(1200))
            if (networkHint) {
                appendLine()
                appendLine()
                append("如果一直失败，通常是当前网络到不了数据源：可以试试开启 VPN，或切换到其他网络后再重试。")
            }
        },
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextButton(
                text = "复制错误信息",
                onClick = {
                    runCatching {
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(ClipData.newPlainText("GalNook 错误", msg.copyable()))
                    }
                    onDismiss()
                },
            )
            Button(
                onClick = {
                    onDismiss()
                    onRetry?.invoke()
                },
            ) {
                Text("关闭")
            }
        }
    }
}

/** 3:4 work card for the fixed three-column grid. */
@Composable
fun GalWorkGridCard(
    work: WorkSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        GalCoverImage(
            url = work.coverUrl,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = work.titleZh ?: work.title,
            style = MiuixTheme.textStyles.footnote1,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        GalRatingPill(primaryRating(work.ratings))
    }
}

/** Wide card for horizontal lists (recently played / weekly / highest). */
@Composable
fun GalWorkWideCard(
    work: WorkSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .width(148.dp)
            .clickable(onClick = onClick),
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(10.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surfaceContainer,
        ),
    ) {
        GalCoverImage(
            url = work.coverUrl,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = work.titleZh ?: work.title,
            style = MiuixTheme.textStyles.footnote1,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        GalRatingPill(primaryRating(work.ratings))
    }
}

/** Data-source hint strip mirroring the original home screen. */
@Composable
fun GalSourceHint(source: Source, fallbackReason: String?) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        cornerRadius = 8.dp,
        insideMargin = PaddingValues(8.dp),
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainerHigh),
    ) {
        Text(
            text = "数据来源：${source.label}",
            style = MiuixTheme.textStyles.footnote1,
        )
        if (!fallbackReason.isNullOrBlank()) {
            Text(
                text = "主源不可用，已自动切换次源：${fallbackReason.take(120)}",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

/** Simple blocking dialog with a single confirm action. */
@Composable
fun GalNoticeDialog(
    show: Boolean,
    title: String,
    message: String,
    confirmText: String = "知道了",
    onDismiss: () -> Unit,
    onConfirm: (() -> Unit)? = null,
) {
    if (!show) return
    OverlayDialog(
        show = true,
        title = title,
        summary = message,
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = {
                    onDismiss()
                    onConfirm?.invoke()
                },
            ) {
                Text(confirmText)
            }
        }
    }
}

/** Gradient dot + dual-line title used as the home top bar navigation slot. */
@Composable
fun GalBrandMark() {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(50))
            .background(
                Brush.linearGradient(
                    listOf(
                        MiuixTheme.colorScheme.primary,
                        MiuixTheme.colorScheme.tertiaryContainer,
                    ),
                ),
            ),
    )
}
