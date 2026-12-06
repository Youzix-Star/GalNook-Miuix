package top.youzix.gal.ui.screens.detail

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import top.youzix.gal.core.Character
import top.youzix.gal.core.Relation
import top.youzix.gal.core.WalkthroughSummary
import top.youzix.gal.core.WorkDetail
import top.youzix.gal.data.GallerySaver
import top.youzix.gal.data.NextMoeClient
import top.youzix.gal.ui.DetailState
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalCoverImage
import top.youzix.gal.ui.components.GalChip
import top.youzix.gal.ui.components.GalEmptyState
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.components.GalLoadingBox
import top.youzix.gal.ui.icons.GalIcons
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun DetailTabContent(
    vm: GalViewModel,
    state: DetailState,
    detail: WorkDetail,
    tab: Int,
    settingsNsfw: Boolean,
    introExpanded: Boolean,
    onToggleIntro: () -> Unit,
    onOpenTag: (String, String) -> Unit,
    onOpenRoutes: (String) -> Unit,
    onOpenCharacter: (Character) -> Unit,
    onOpenWork: (String) -> Unit,
) {
    when (tab) {
        0 -> OverviewTab(detail, introExpanded, onToggleIntro, onOpenTag)
        1 -> GalleryTab(vm, detail.summary.id, settingsNsfw)
        2 -> CharactersTab(detail, onOpenCharacter)
        3 -> RelationsTab(detail.relations, onOpenWork)
        4 -> GuideTab(vm, state, detail, onOpenRoutes)
    }
}

// ---------------------------------------------------------------------------
// Overview
// ---------------------------------------------------------------------------

@Composable
private fun OverviewTab(
    detail: WorkDetail,
    introExpanded: Boolean,
    onToggleIntro: () -> Unit,
    onOpenTag: (String, String) -> Unit,
) {
    var tagsExpanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        SectionTitle("简介")
        Spacer(Modifier.height(8.dp))
        val intro = detail.intro
        if (intro.isNullOrBlank()) {
            Text(
                text = "这部作品暂时没有简介。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        } else {
            Text(
                text = intro,
                style = MiuixTheme.textStyles.body2,
                maxLines = if (introExpanded) Int.MAX_VALUE else 7,
                overflow = TextOverflow.Ellipsis,
            )
            val zh = detail.intros.firstOrNull { it.lang == "zh-Hans" }
            if (zh?.isMachine == true) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "机器翻译 · 来源 ${zh.source ?: "NextMoe"}",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            if (intro.length > 140) {
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        text = if (introExpanded) "加载更少" else "加载更多",
                        onClick = onToggleIntro,
                    )
                }
            }
        }

        if (detail.tags.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            SectionTitle("标签")
            Spacer(Modifier.height(8.dp))
            val shown = if (!tagsExpanded && detail.tags.size > 13) detail.tags.take(12) else detail.tags
            shown.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { tag ->
                        Box(Modifier.weight(1f)) {
                            SurfaceChip(text = tag.name) { onOpenTag(tag.id, tag.name) }
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(6.dp))
            }
            if (!tagsExpanded && detail.tags.size > 13) {
                TextButton(
                    text = "更多 +",
                    onClick = { tagsExpanded = true },
                )
            }
        }
        if (!detail.seriesName.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "系列：${detail.seriesName}",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun SurfaceChip(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MiuixTheme.colorScheme.onSurfaceContainerHigh,
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.title4,
        fontWeight = FontWeight.SemiBold,
    )
}

// ---------------------------------------------------------------------------
// Gallery
// ---------------------------------------------------------------------------

@Composable
private fun GalleryTab(vm: GalViewModel, workId: String, nsfw: Boolean) {
    val context = LocalContext.current
    var shots by remember(workId) { mutableStateOf(emptyList<NextMoeClient.WorkScreenshot>()) }
    var cursor by remember(workId) { mutableStateOf<String?>(null) }
    var loading by remember(workId) { mutableStateOf(true) }
    var loadingMore by remember(workId) { mutableStateOf(false) }
    var error by remember(workId) { mutableStateOf<String?>(null) }
    var firstTick by remember(workId) { mutableIntStateOf(0) }
    var moreTick by remember(workId) { mutableIntStateOf(0) }
    var viewer by remember(workId) { mutableStateOf<NextMoeClient.WorkScreenshot?>(null) }

    LaunchedEffect(workId, firstTick) {
        loading = true
        error = null
        vm.loadScreenshots(workId, nsfw) { list, next, err ->
            shots = list
            cursor = next
            error = err
            loading = false
        }
    }
    LaunchedEffect(moreTick) {
        if (moreTick == 0) return@LaunchedEffect
        val c = cursor ?: return@LaunchedEffect
        loadingMore = true
        vm.loadMoreScreenshots(workId, nsfw, c) { list, next, err ->
            shots = shots + list
            cursor = next
            if (err != null) error = err
            loadingMore = false
        }
    }

    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        when {
            loading -> {
                GalLoadingBox()
                Text(
                    text = "正在加载作品截图（NextMoe）…",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            error != null && shots.isEmpty() -> {
                Text(
                    text = "截图加载失败：$error",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.error,
                )
                TextButton(text = "重试", onClick = { firstTick++ })
            }
            shots.isEmpty() -> GalEmptyState(
                title = "暂无截图",
                description = "NextMoe 没有收录这部作品的 CG 截图。",
            )
            else -> {
                Text(
                    text = "共 ${shots.size} 张 · 点开查看，可保存到相册",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(10.dp))
                shots.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { shot ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { viewer = shot },
                            ) {
                                AsyncImage(
                                    model = shot.url,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                }
                if (cursor != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        if (loadingMore) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), size = 14.dp)
                            Spacer(Modifier.width(6.dp))
                        }
                        TextButton(text = "加载更多", enabled = !loadingMore, onClick = { moreTick++ })
                    }
                }
                Text(
                    text = "截图来自 Getchu · VNDB · DLsite（经 NextMoe·未萌 API）。",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }

    viewer?.let { shot ->
        ImageViewerDialog(
            url = shot.url,
            onClose = { viewer = null },
            onSave = {
                val err = GallerySaver.save(context, shot.url)
                Toast.makeText(context, err ?: "已保存到相册 Pictures/GalNook", Toast.LENGTH_SHORT).show()
            },
            onCopy = {
                copyText(context, "图片链接", shot.url)
                Toast.makeText(context, "链接已复制", Toast.LENGTH_SHORT).show()
            },
        )
    }
}

// ---------------------------------------------------------------------------
// Characters
// ---------------------------------------------------------------------------

@Composable
private fun CharactersTab(detail: WorkDetail, onOpenCharacter: (Character) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        if (detail.characters.isEmpty()) {
            GalEmptyState(
                title = "暂无角色",
                description = "NextMoe 没有返回这部作品的角色列表。",
            )
            return@Column
        }
        SectionTitle("角色 · ${detail.characters.size}")
        Spacer(Modifier.height(12.dp))
        detail.characters.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { character ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenCharacter(character) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        GalCoverImage(
                            url = character.imageUrl,
                            modifier = Modifier.size(84.dp),
                            cornerRadius = 18,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = character.name,
                            style = MiuixTheme.textStyles.footnote1,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
fun CharacterDetailOverlay(
    vm: GalViewModel,
    character: Character,
    workTitle: String,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var stickers by remember { mutableStateOf(emptyList<NextMoeClient.Sticker>()) }
    var loadingStickers by remember { mutableStateOf(true) }
    var stickerViewer by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(character.id) {
        vm.loadStickers(character.id) { list ->
            stickers = list
            loadingStickers = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    GalIcon(GalIcons.back, contentDescription = "返回")
                }
                Spacer(Modifier.width(4.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = character.name.ifBlank { "角色" },
                        style = MiuixTheme.textStyles.title4,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "所属 $workTitle",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                Row {
                    GalCoverImage(
                        url = character.bustUrl ?: character.imageUrl,
                        modifier = Modifier
                            .width(128.dp)
                            .height(180.dp),
                        cornerRadius = 14,
                    )
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(
                            text = character.name,
                            style = MiuixTheme.textStyles.headline2,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(8.dp))
                        character.cvs.forEach { cv ->
                            Box(
                                modifier = Modifier
                                    .padding(bottom = 4.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(MiuixTheme.colorScheme.primaryContainer)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "CV · $cv",
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 16.dp,
                    colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
                ) {
                    Text(text = "角色简介", style = MiuixTheme.textStyles.title4)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = character.intro?.takeIf { it.isNotBlank() }
                            ?: "NextMoe 没有提供这个角色的简介文本。",
                        style = MiuixTheme.textStyles.body2,
                    )
                }
                Spacer(Modifier.height(16.dp))
                SectionTitle("表情包")
                when {
                    loadingStickers -> {
                        GalLoadingBox()
                        Text(
                            text = "正在从鲲 Galgame 表情包站查询…",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    stickers.isEmpty() -> Text(
                        text = "这个角色还没有收录表情包。",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    else -> {
                        Text(
                            text = "${stickers.size} 张 · 点开可保存到相册",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.height(8.dp))
                        stickers.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { sticker ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { stickerViewer = sticker.url },
                                    ) {
                                        AsyncImage(
                                            model = sticker.thumbUrl,
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                        )
                                    }
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        stickerViewer?.let { url ->
            ImageViewerDialog(
                url = url,
                onClose = { stickerViewer = null },
                onSave = {
                    val err = GallerySaver.save(context, url)
                    Toast.makeText(context, err ?: "已保存到相册 Pictures/GalNook", Toast.LENGTH_SHORT).show()
                },
                onCopy = {
                    copyText(context, "图片链接", url)
                    Toast.makeText(context, "图片链接已复制", Toast.LENGTH_SHORT).show()
                },
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Relations
// ---------------------------------------------------------------------------

private val RelationGroups = listOf(
    "sequel_of" to "续作",
    "adaptation_of" to "动画化 / 改编",
    "fandisc_of" to "FD（Fan Disc）",
    "side_story_of" to "外传",
    "same_setting" to "同世界观",
    "alternative_version" to "不同演绎",
    "shares_character" to "角色出演",
)

@Composable
private fun RelationsTab(relations: List<Relation>, onOpenWork: (String) -> Unit) {
    val distinct = relations.distinctBy { it.workId }
    if (distinct.isEmpty()) {
        GalEmptyState(
            title = "暂无关联作品",
            description = "NextMoe 没有收录这部作品的关联条目。",
        )
        return
    }
    val known = RelationGroups.associate { it.first to it.second }
    val orderedKeys = RelationGroups.map { it.first }
    val groups = distinct.groupBy { if (it.relationType in known) it.relationType else "other" }
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        (orderedKeys + "other").forEach { key ->
            val list = groups[key] ?: return@forEach
            if (list.isEmpty()) return@forEach
            val label = known[key] ?: "其它关联"
            Text(
                text = "$label · ${list.size}",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
            )
            list.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { relation ->
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onOpenWork(relation.workId) },
                            cornerRadius = 16.dp,
                            colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
                        ) {
                            GalCoverImage(
                                url = relation.coverUrl,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.72f),
                                contentDescription = relation.title,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = relation.title,
                                style = MiuixTheme.textStyles.footnote1,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (relation.phrase.isNotBlank()) {
                                Text(
                                    text = relation.phrase,
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Guide tab (walkthroughs)
// ---------------------------------------------------------------------------

@Composable
private fun GuideTab(
    vm: GalViewModel,
    state: DetailState,
    detail: WorkDetail,
    onOpenRoutes: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        when {
            state.walkthroughLoading -> GalLoadingBox()
            state.walkthroughError != null -> {
                Text(
                    text = "攻略接口没有返回数据，可以重试一次。",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                TextButton(text = "重试", onClick = { vm.loadWalkthroughs(detail.summary.id) })
            }
            state.walkthroughs.isEmpty() -> GalEmptyState(
                title = "暂无攻略",
                description = "NextMoe 这部作品没有收录 walkthrough。",
            )
            else -> {
                Text(
                    text = "选择角色：点进去看这条角色线的结局与选项，导入后离线可看。",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(8.dp))
                val rows = state.walkthroughs
                    .flatMap { wt -> wt.characters.map { wt to it } }
                    .distinctBy { it.second.name }
                rows.forEach { (wt, character) ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { vm.previewWalkthrough(wt, character.key) },
                        cornerRadius = 18.dp,
                        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = character.name,
                                    style = MiuixTheme.textStyles.title4,
                                )
                                Text(
                                    text = "${wt.source.ifBlank { "NextMoe" }} · 结局 ${wt.endingCount} · 选项段 ${wt.segmentCount}",
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            TextButton(
                                text = "导入",
                                enabled = !state.routeImporting,
                                onClick = { vm.importSelected(detail.summary.id, wt, setOf(character.key)) },
                            )
                            GalIcon(
                                GalIcons.forward,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(
                        text = if (state.routeImporting) "导入中…" else "全部导入",
                        enabled = !state.routeImporting,
                        onClick = { state.walkthroughs.firstOrNull()?.let { vm.importSelected(detail.summary.id, it, emptySet()) } },
                    )
                    TextButton(text = "打开攻略", onClick = { onOpenRoutes(detail.summary.id) })
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Full-screen image viewer
// ---------------------------------------------------------------------------

@Composable
fun ImageViewerDialog(
    url: String,
    onClose: () -> Unit,
    onSave: () -> Unit,
    onCopy: () -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .padding(20.dp),
        ) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Fit,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    TextButton(text = "保存到相册", onClick = onSave)
                    TextButton(text = "复制链接", onClick = onCopy)
                    TextButton(text = "关闭", onClick = onClose)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Walkthrough preview dialog
// ---------------------------------------------------------------------------

@Composable
fun WalkthroughPreviewDialog(vm: GalViewModel, state: DetailState, workId: String) {
    val wt = state.previewWalkthrough ?: return
    var selected by remember(wt.id, state.previewCharacter) {
        mutableStateOf(
            state.previewCharacter?.let { setOf(it) } ?: emptySet(),
        )
    }
    OverlayDialog(
        show = true,
        title = "预览角色线路",
        onDismissRequest = { vm.closePreview() },
    ) {
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            if (state.previewLoading) {
                GalLoadingBox()
            } else {
                val preview = state.preview
                if (preview == null) {
                    Text("攻略加载失败，关掉重试一次。", style = MiuixTheme.textStyles.footnote1)
                } else {
                    Text(
                        text = "结局 ${preview.summary.endingCount} · 选项段 ${preview.summary.segmentCount} · 勾选要导入的角色",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(8.dp))
                    val characters = preview.summary.characters.filter {
                        state.previewCharacter == null || it.key == state.previewCharacter
                    }
                    characters.forEach { character ->
                        val sectionCount = preview.segments.count { it.sectionKey != null }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (character.key in selected) {
                                        selected - character.key
                                    } else {
                                        selected + character.key
                                    }
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GalIcon(
                                if (character.key in selected) GalIcons.check else GalIcons.close,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = if (character.key in selected) {
                                    MiuixTheme.colorScheme.primary
                                } else {
                                    MiuixTheme.colorScheme.outline
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(character.name, style = MiuixTheme.textStyles.footnote1)
                                Text(
                                    "$sectionCount 个选项段",
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(text = "取消", onClick = { vm.closePreview() })
            Button(
                enabled = !state.previewLoading && !state.routeImporting,
                onClick = { vm.importSelected(workId, wt, selected) },
            ) {
                Text(if (selected.isEmpty()) "全部导入" else "导入选中 ${selected.size} 条")
            }
        }
    }
}
