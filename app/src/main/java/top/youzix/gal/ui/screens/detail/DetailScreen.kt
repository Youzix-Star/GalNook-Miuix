package top.youzix.gal.ui.screens.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import top.youzix.gal.core.Character
import top.youzix.gal.core.PlayState
import top.youzix.gal.core.WorkDetail
import top.youzix.gal.core.primaryRating
import top.youzix.gal.data.GallerySaver
import top.youzix.gal.ui.DetailState
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalCoverImage
import top.youzix.gal.ui.components.GalErrorDialog
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.components.GalLoadingBox
import top.youzix.gal.ui.components.GalRatingPill
import top.youzix.gal.ui.icons.GalIcons
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.nav.transition.navTransitionSource
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val DetailTabs = listOf("概览", "画廊", "角色", "关联", "攻略")

/**
 * Work detail page.
 *
 * Layout follows the original: no top app bar, a blurred banner background, cover + meta,
 * five fixed tabs and a contextual FAB. Opening this route uses Miuix's component-expansion
 * transition, triggered by `navTransitionSource` on the tapped card.
 */
@Composable
fun DetailScreen(
    vm: GalViewModel,
    workId: String,
    onBack: () -> Unit,
    onOpenRoutes: (String) -> Unit,
    onOpenTag: (String, String) -> Unit,
    onOpenBrowser: (String) -> Unit,
    onOpenWork: (String) -> Unit,
) {
    val state by vm.detail.collectAsStateWithLifecycle()
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(workId) { vm.openDetail(workId) }

    var tab by rememberSaveable { mutableStateOf(0) }
    var introExpanded by remember { mutableStateOf(false) }
    var showDownload by remember { mutableStateOf(false) }
    var showPush by remember { mutableStateOf(false) }
    var pendingOpenUrl by remember { mutableStateOf<String?>(null) }
    var characterDetail by remember { mutableStateOf<Character?>(null) }
    val expandedPlatforms = remember { mutableStateMapOf<String, Boolean>() }

    val detail = state.detail

    Box(Modifier.fillMaxSize()) {
        // Fixed blurred banner background.
        if (detail != null) {
            GalCoverImage(
                url = detail.bannerUrl ?: detail.summary.coverUrl,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(18.dp),
                cornerRadius = 0,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MiuixTheme.colorScheme.surface.copy(alpha = 0.72f),
                                MiuixTheme.colorScheme.surface.copy(alpha = 0.94f),
                                MiuixTheme.colorScheme.surface,
                            ),
                        ),
                    ),
            )
        } else {
            Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface))
        }

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            floatingActionButton = {
                if (detail != null) {
                    val installed = state.installedGame
                    if (installed != null) {
                        Button(
                            onClick = {
                                if (!vm.openInstalled(installed.packageName)) {
                                    Toast.makeText(context, "打不开「${installed.label}」，可能已被卸载", Toast.LENGTH_SHORT).show()
                                }
                            },
                        ) {
                            GalIcon(GalIcons.play, contentDescription = null, modifier = Modifier.size(20.dp), tint = MiuixTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text("打开")
                        }
                    } else {
                        Button(
                            colors = ButtonDefaults.buttonColors(
                                color = MiuixTheme.colorScheme.primaryContainer,
                                contentColor = MiuixTheme.colorScheme.onPrimaryContainer,
                            ),
                            onClick = {
                                vm.ensureResources()
                                showDownload = true
                            },
                        ) {
                            GalIcon(GalIcons.download, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("下载")
                        }
                    }
                }
            },
        ) { padding ->
            when {
                detail == null && state.error == null -> {
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        GalLoadingBox()
                    }
                }
                detail == null && state.error != null -> {
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("没拿到这部作品的数据", style = MiuixTheme.textStyles.title4)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "可能是网络或数据源暂时不可用，可以重试一次。",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { vm.openDetail(workId) }) { Text("重试") }
                        }
                    }
                }
                detail != null -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .windowInsetsPadding(WindowInsets.statusBars),
                    ) {
                        item {
                            DetailNavRow(onBack = onBack, onPush = { showPush = true })
                        }
                        item { DetailHeader(detail) }
                        item {
                            StatusRow(
                                detail = detail,
                                state = state,
                                onSetState = { vm.setState(workId, it) },
                            )
                        }
                        item {
                            TabRow(
                                tabs = DetailTabs,
                                selectedTabIndex = tab,
                                onTabSelected = { tab = it },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        item {
                            DetailTabContent(
                                vm = vm,
                                state = state,
                                detail = detail,
                                tab = tab,
                                settingsNsfw = settings.nsfw,
                                introExpanded = introExpanded,
                                onToggleIntro = { introExpanded = !introExpanded },
                                onOpenTag = onOpenTag,
                                onOpenRoutes = onOpenRoutes,
                                onOpenCharacter = { characterDetail = it },
                                onOpenWork = onOpenWork,
                            )
                        }
                        item { Spacer(Modifier.height(96.dp)) }
                    }
                }
            }
        }

        // Full-screen character sheet (no route change, like the original overlay).
        characterDetail?.let { character ->
            CharacterDetailOverlay(
                vm = vm,
                character = character,
                workTitle = detail?.summary?.titleZh ?: detail?.summary?.title.orEmpty(),
                onClose = { characterDetail = null },
            )
        }
    }

    // ---- Dialogs ---------------------------------------------------------
    GalErrorDialog(
        error = state.error,
        onDismiss = {
            if (state.detail == null) onBack() else vm.openDetail(workId)
        },
    )
    if (showDownload && detail != null) {
        DownloadDialog(
            vm = vm,
            state = state,
            title = detail.summary.titleZh ?: detail.summary.title,
            onlySearchGal = settings.onlySearchGal,
            expandedPlatforms = expandedPlatforms,
            onClose = { showDownload = false },
            onOpenUrl = { url -> pendingOpenUrl = url },
        )
    }
    state.installedGame?.let { installed ->
        if (state.installedPrompt) {
            OverlayDialog(
                show = true,
                title = "检测到本机已安装",
                summary = "手机上找到「${installed.label}」，和这部作品有 ${(installed.score * 100).toInt()}% 相似。如果就是这部，确认后详情页的「下载」会变成「打开」；确认结果会一直保存，不再重复询问。",
                onDismissRequest = { vm.dismissInstalled(installed.packageName) },
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(text = "不是", onClick = { vm.dismissInstalled(installed.packageName) })
                    Button(onClick = {
                        vm.confirmInstalled(
                            installed.packageName,
                            detail?.summary?.titleZh ?: detail?.summary?.title.orEmpty(),
                        )
                    }) { Text("是这部") }
                }
            }
        }
    }
    val openUrl = pendingOpenUrl
    if (openUrl != null) {
        OverlayDialog(
            show = true,
            title = "打开下载链接",
            summary = "用浏览器打开，还是在应用内打开？\n应用内打开会留在 GalNook 里，需要登录的站点也能直接操作。",
            onDismissRequest = { pendingOpenUrl = null },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(
                    text = "浏览器打开",
                    onClick = {
                        pendingOpenUrl = null
                        openExternal(context, openUrl)
                    },
                )
                Button(onClick = {
                    pendingOpenUrl = null
                    onOpenBrowser(openUrl)
                }) { Text("应用内打开") }
            }
        }
    }
    state.routeImportMessage?.let { msg ->
        OverlayDialog(
            show = true,
            title = if (msg.startsWith("导入失败")) "导入失败" else "导入完成",
            summary = msg,
            onDismissRequest = { vm.clearImportMessage() },
        ) {
            Button(onClick = { vm.clearImportMessage() }) { Text("好") }
        }
    }
    WalkthroughPreviewDialog(vm = vm, state = state, workId = workId)
    if (showPush) {
        PushDialog(vm = vm, context = context, onClose = {
            vm.pushStop()
            showPush = false
        })
    }
}

@Composable
private fun DetailNavRow(onBack: () -> Unit, onPush: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            GalIcon(GalIcons.back, contentDescription = "返回")
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onPush) {
            GalIcon(GalIcons.share, contentDescription = "推送")
        }
    }
}

@Composable
private fun DetailHeader(detail: WorkDetail) {
    val summary = detail.summary
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text(
            text = summary.titleZh ?: summary.title,
            style = MiuixTheme.textStyles.headline2,
            fontWeight = FontWeight.SemiBold,
        )
        if (!summary.titleZh.isNullOrBlank() && summary.titleZh != summary.title) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = summary.title,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Transparent,
                shadowElevation = 0.dp,
            ) {
                GalCoverImage(
                    url = summary.coverUrl,
                    modifier = Modifier
                        .width(150.dp)
                        .height(214.dp),
                    cornerRadius = 20,
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(214.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "发布时间",
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Text(
                        text = summary.releaseDate ?: "未知",
                        style = MiuixTheme.textStyles.body2,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "评分",
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(2.dp))
                    val rating = primaryRating(summary.ratings)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (rating != null) {
                            Text(
                                text = "${rating.score.toInt()}${rating.scaleLabel}",
                                style = MiuixTheme.textStyles.title3,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.width(8.dp))
                            StarRow(score = (rating.score / rating.scale * 5).toDouble())
                        } else {
                            Text(
                                text = "暂无评分",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
                detail.contentRating?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = "分级：$it",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}

@Composable
private fun StarRow(score: Double) {
    Row {
        repeat(5) { index ->
            val filled = score >= index + 1
            val half = !filled && score >= index + 0.5
            GalIcon(
                symbol = GalIcons.star,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = if (filled || half) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.outline,
            )
        }
    }
}

@Composable
private fun StatusRow(
    detail: WorkDetail,
    state: DetailState,
    onSetState: (PlayState) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = { expanded = true },
            colors = ButtonDefaults.buttonColors(
                color = MiuixTheme.colorScheme.secondaryContainer,
                contentColor = MiuixTheme.colorScheme.onSecondaryContainer,
            ),
        ) {
            Text(state.record.state.label, fontSize = 14.sp)
        }
        Spacer(Modifier.weight(1f))
        GalRatingPill(primaryRating(detail.summary.ratings))
    }
    if (expanded) {
        OverlayDialog(
            show = true,
            title = "游玩状态",
            onDismissRequest = { expanded = false },
        ) {
            Column {
                PlayState.entries.forEach { playState ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                expanded = false
                                onSetState(playState)
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(playState.label, style = MiuixTheme.textStyles.body2)
                        Spacer(Modifier.weight(1f))
                        if (state.record.state == playState) {
                            GalIcon(GalIcons.check, contentDescription = null, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun openExternal(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.onFailure {
        Toast.makeText(context, "没有可用的浏览器", Toast.LENGTH_SHORT).show()
    }
}

internal fun copyText(context: Context, label: String, text: String) {
    runCatching {
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
