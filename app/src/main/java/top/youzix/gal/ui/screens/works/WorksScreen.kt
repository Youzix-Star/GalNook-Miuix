package top.youzix.gal.ui.screens.works

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import top.youzix.gal.core.Tag
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.WorksFilter
import top.youzix.gal.ui.components.GalChip
import top.youzix.gal.ui.components.GalGlassTopAppBar
import top.youzix.gal.ui.components.GalEmptyState
import top.youzix.gal.ui.components.GalErrorDialog
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.components.GalLoadingBox
import top.youzix.gal.ui.components.GalWorkGridCard
import top.youzix.gal.ui.icons.GalIcons
import top.youzix.gal.ui.navigation.GalRoute
import top.yukonga.miuix.kmp.nav.transition.navTransitionSource
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

private enum class SearchMode(val label: String) {
    Work("作品"),
    Company("会社 / 发行商"),
    Tag("标签"),
}

private val SortOptions = listOf(
    "all" to "全部",
    "popularity" to "热度",
    "rating_nextmoe" to "NextMoe 评分",
    "rating_vndb" to "VNDB 评分",
    "rating_erogamescape" to "批评空间评分",
)

/** Terms that make the app ask whether R18 content should be enabled. */
private val R18Keywords = listOf(
    "r18", "18禁", "成人", "里番", "エロ", "えっち", "凌辱", "调教", "調教", "痴汉", "痴漢",
    "触手", "觸手", "寝取", "ntr", "中出", "痴女", "露出", "兽", "獸", "孕", "近亲", "近親",
    "淫", "肉", "萝莉", "蘿莉", "少女", "强制", "強制", "异种", "異種",
)

private fun looksR18(text: String): Boolean {
    val lower = text.lowercase()
    return R18Keywords.any { lower.contains(it) }
}

/**
 * Works tab: search + mode chips + sort chips + three-column grid with cursor pagination
 * and a bottom-sheet style filter panel.
 */
@Composable
fun WorksScreen(
    vm: GalViewModel,
    onOpenWork: (String) -> Unit,
    onOpenContentSettings: () -> Unit,
    onOpenTag: (String, String) -> Unit,
) {
    val state by vm.works.collectAsStateWithLifecycle()
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val tagSearch by vm.tagSearch.collectAsStateWithLifecycle()
    val companySearch by vm.companySearch.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val scrollBehavior = MiuixScrollBehavior()

    var searchMode by rememberSaveable { mutableStateOf(SearchMode.Work) }
    var showFilter by remember { mutableStateOf(false) }
    var filterDraft by remember { mutableStateOf(WorksFilter()) }
    var r18Asked by remember { mutableStateOf("") }
    var r18Prompt by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        vm.loadFilterVocabulary()
        vm.ensureWorksLoaded()
    }
    LaunchedEffect(searchMode, state.query) {
        if (searchMode == SearchMode.Work) return@LaunchedEffect
        if (state.query.isBlank()) {
            if (searchMode == SearchMode.Tag) vm.searchTags("") else vm.searchCompanies("")
            return@LaunchedEffect
        }
        delay(500)
        if (searchMode == SearchMode.Tag) vm.searchTags(state.query) else vm.searchCompanies(state.query)
    }
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last ->
                val s = vm.works.value
                if (s.cursor != null && !s.loadingMore && !s.loading && s.items.isNotEmpty() &&
                    last >= s.items.size - 6
                ) {
                    vm.loadMoreWorks()
                }
            }
    }

    fun onQueryChanged(text: String) {
        vm.setQuery(text)
        if (settings.nsfw || text.length < 2 || text == r18Asked) return
        if (looksR18(text)) {
            r18Asked = text
            r18Prompt = text
        } else {
            vm.probeR18(text) { hit ->
                if (hit) {
                    r18Asked = text
                    r18Prompt = text
                }
            }
        }
    }

    Scaffold(
        topBar = {
            GalGlassTopAppBar(title = "作品", scrollBehavior = scrollBehavior)
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // ---- Search row ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextField(
                    value = androidx.compose.ui.text.input.TextFieldValue(state.query),
                    onValueChange = { onQueryChanged(it.text) },
                    modifier = Modifier.weight(1f),
                    label = "搜索作品标题",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    leadingIcon = {
                        GalIcon(
                            symbol = GalIcons.search,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    vm.setQuery("")
                                    vm.reloadWorks()
                                },
                            ) {
                                GalIcon(
                                    symbol = GalIcons.clear,
                                    contentDescription = "清空",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.reloadWorks() }),
                )
                Spacer(Modifier.width(8.dp))
                Box {
                    IconButton(
                        onClick = {
                            filterDraft = state.filter
                            showFilter = true
                        },
                    ) {
                        GalIcon(symbol = GalIcons.filter, contentDescription = "筛选")
                    }
                    if (state.filter.activeCount > 0) {
                        Text(
                            text = state.filter.activeCount.toString(),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .clip(RoundedCornerShape(50))
                                .background(MiuixTheme.colorScheme.primary)
                                .padding(horizontal = 4.dp),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }

            // ---- Search mode chips ----
            if (state.query.isNotBlank() || state.filter.companyId != null) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(SearchMode.entries) { mode ->
                        GalChip(
                            text = mode.label,
                            selected = searchMode == mode,
                            onClick = { searchMode = mode },
                        )
                    }
                    if (state.filter.companyId != null) {
                        item {
                            GalChip(
                                text = "会社：${state.filter.companyName ?: "已选"}",
                                selected = true,
                                onClick = {
                                    vm.clearCompanyFilter()
                                    searchMode = SearchMode.Work
                                },
                            )
                        }
                    }
                }
            }

            // ---- Sort chips ----
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(SortOptions) { (key, label) ->
                    GalChip(
                        text = label,
                        selected = state.sort == key,
                        onClick = { vm.setSort(key) },
                    )
                }
            }

            // ---- Content ----
            when (searchMode) {
                SearchMode.Tag -> TagHitList(
                    modifier = Modifier.weight(1f),
                    loading = tagSearch.loading,
                    error = tagSearch.error,
                    hits = tagSearch.hits,
                    onOpenTag = onOpenTag,
                )
                SearchMode.Company -> CompanyHitList(
                    modifier = Modifier.weight(1f),
                    loading = companySearch.loading,
                    error = companySearch.error,
                    hits = companySearch.hits,
                    onOpenCompany = { id, name ->
                        vm.openCompany(id, name)
                        searchMode = SearchMode.Work
                    },
                )
                SearchMode.Work -> {
                    if (state.loading) {
                        GalLoadingBox(Modifier.weight(1f))
                    } else if (state.items.isEmpty()) {
                        GalEmptyState(
                            modifier = Modifier.weight(1f),
                            title = "没有匹配的作品",
                            description = "换个关键词，或清掉筛选条件再试。",
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            state = gridState,
                        ) {
                            items(state.items, key = { it.id }) { work ->
                                GalWorkGridCard(
                                    work = work,
                                    onClick = { onOpenWork(work.id) },
                                    modifier = Modifier.navTransitionSource(
                                        route = GalRoute.Detail(work.id),
                                        cornerRadius = 12.dp,
                                        containerColor = MiuixTheme.colorScheme.surface,
                                    ),
                                )
                            }
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(56.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val footer = when {
                                        state.loadingMore -> "正在加载后面 8 行…"
                                        state.cursor == null && state.items.size > 8 -> "已经到底了，共 ${state.items.size} 部"
                                        else -> ""
                                    }
                                    if (footer.isNotBlank()) {
                                        Text(
                                            text = footer,
                                            style = MiuixTheme.textStyles.footnote2,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ---- Filter panel ----
        if (showFilter) {
            OverlayDialog(
                show = true,
                title = "筛选",
                onDismissRequest = { showFilter = false },
            ) {
                Column(
                    Modifier
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    FilterSection(
                        title = "语言 / 汉化",
                        options = listOf(
                            "ja" to "日语", "zh-Hans" to "简中", "zh-Hant" to "繁中",
                            "en" to "英语", "ko" to "韩语",
                        ),
                        selected = filterDraft.olang,
                        onSelect = { filterDraft = filterDraft.copy(olang = it) },
                    )
                    FilterSection(
                        title = "平台",
                        options = listOf(
                            "win" to "Windows", "and" to "Android", "ios" to "iOS",
                            "psv" to "PS Vita", "ps4" to "PS4", "swi" to "Switch",
                        ),
                        selected = filterDraft.platform,
                        onSelect = { filterDraft = filterDraft.copy(platform = it) },
                    )
                    FilterSection(
                        title = "年份",
                        options = (2026 downTo 2020).map { it.toString() to it.toString() },
                        selected = filterDraft.year?.toString(),
                        onSelect = { key -> filterDraft = filterDraft.copy(year = key?.toIntOrNull()) },
                    )
                    FilterSection(
                        title = "评分下限",
                        options = listOf("8.0" to "≥ 8.0", "7.0" to "≥ 7.0", "6.0" to "≥ 6.0"),
                        selected = filterDraft.minScore?.toString(),
                        onSelect = { key -> filterDraft = filterDraft.copy(minScore = key?.toDoubleOrNull()) },
                    )
                    FilterSection(
                        title = "标签",
                        options = state.tags.take(30).map { it.id to it.name },
                        selected = filterDraft.tagId,
                        onSelect = { key ->
                            val tag = state.tags.firstOrNull { it.id == key }
                            filterDraft = filterDraft.copy(
                                tagId = key,
                                tagName = tag?.name,
                            )
                        },
                    )
                    if (state.tags.isEmpty()) {
                        Text(
                            text = "标签还在加载…",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    top.yukonga.miuix.kmp.basic.TextButton(
                        text = "重置",
                        onClick = {
                            showFilter = false
                            vm.applyFilter(WorksFilter())
                        },
                    )
                    top.yukonga.miuix.kmp.basic.Button(
                        onClick = {
                            showFilter = false
                            vm.applyFilter(filterDraft)
                        },
                    ) {
                        Text("应用筛选")
                    }
                }
            }
        }

        // ---- R18 prompt ----
        val prompt = r18Prompt
        if (prompt != null) {
            OverlayDialog(
                show = true,
                title = "检测到 R18 关键词",
                summary = "「$prompt」是 R18 作品，当前未开启 R18 显示，相关内容会被过滤。要到「内容」页开启吗？",
                onDismissRequest = { r18Prompt = null },
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    top.yukonga.miuix.kmp.basic.TextButton(
                        text = "暂不开启",
                        onClick = { r18Prompt = null },
                    )
                    top.yukonga.miuix.kmp.basic.Button(
                        onClick = {
                            r18Prompt = null
                            onOpenContentSettings()
                        },
                    ) {
                        Text("去内容页开启")
                    }
                }
            }
        }

        GalErrorDialog(
            error = state.error,
            onDismiss = { vm.reloadWorks() },
            networkHint = true,
        )
    }
}

@Composable
private fun FilterSection(
    title: String,
    options: List<Pair<String, String>>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(text = title, style = MiuixTheme.textStyles.footnote1)
        Spacer(Modifier.height(6.dp))
        options.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (key, label) ->
                    Box(Modifier.weight(1f)) {
                        GalChip(
                            text = label,
                            selected = selected == key,
                            onClick = { onSelect(if (selected == key) null else key) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun TagHitList(
    modifier: Modifier,
    loading: Boolean,
    error: String?,
    hits: List<Tag>,
    onOpenTag: (String, String) -> Unit,
) {
    when {
        loading -> GalLoadingBox(modifier)
        error != null -> GalEmptyState(
            modifier = modifier,
            title = "搜索标签失败",
            description = error,
        )
        hits.isEmpty() -> GalEmptyState(
            modifier = modifier,
            title = "输入标签名开始搜索",
            description = "如「猎奇」「姐系」「纯爱」「拔作」；点标签即可查看含该标签的全部作品。",
        )
        else -> LazyColumn(modifier = modifier) {
            items(hits, key = { it.id }) { tag ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenTag(tag.id, tag.name) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tag.name,
                        modifier = Modifier.weight(1f),
                        style = MiuixTheme.textStyles.body2,
                    )
                    if (tag.isSexual) {
                        Text(
                            text = "R18 标签",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.error,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    GalIcon(
                        GalIcons.forward,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                top.yukonga.miuix.kmp.basic.HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MiuixTheme.colorScheme.dividerLine,
                )
            }
        }
    }
}

@Composable
private fun CompanyHitList(
    modifier: Modifier,
    loading: Boolean,
    error: String?,
    hits: List<top.youzix.gal.data.NextMoeClient.CompanyHit>,
    onOpenCompany: (String, String) -> Unit,
) {
    when {
        loading -> GalLoadingBox(modifier)
        error != null -> GalEmptyState(modifier = modifier, title = "搜索会社失败", description = error)
        hits.isEmpty() -> GalEmptyState(
            modifier = modifier,
            title = "输入会社名开始搜索",
            description = "支持会社 / 发行商 / 开发商名，如「柚子社」「Key」；点会社即可查看它的作品。",
        )
        else -> LazyColumn(modifier = modifier) {
            items(hits, key = { it.id }) { hit ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenCompany(hit.id, hit.name) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(text = hit.name, style = MiuixTheme.textStyles.body2)
                        hit.latin?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                text = it,
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    GalIcon(
                        GalIcons.forward,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                top.yukonga.miuix.kmp.basic.HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MiuixTheme.colorScheme.dividerLine,
                )
            }
        }
    }
}
