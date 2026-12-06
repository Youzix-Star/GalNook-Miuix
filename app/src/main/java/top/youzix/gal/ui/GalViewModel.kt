package top.youzix.gal.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import top.youzix.gal.core.AppError
import top.youzix.gal.core.Character
import top.youzix.gal.core.Company
import top.youzix.gal.core.PlayState
import top.youzix.gal.core.Review
import top.youzix.gal.core.Route
import top.youzix.gal.core.RouteNode
import top.youzix.gal.core.CnGalEntry
import top.youzix.gal.core.Http
import top.youzix.gal.core.ResourceSource
import top.youzix.gal.core.RouteSourceStatus
import top.youzix.gal.core.YmgalGame
import top.youzix.gal.core.Source
import top.youzix.gal.core.WalkthroughSummary
import top.youzix.gal.core.Tag
import top.youzix.gal.core.UserRecord
import top.youzix.gal.core.WorkDetail
import top.youzix.gal.core.WorkSummary
import top.youzix.gal.data.GalRepository
import top.youzix.gal.data.SettingsStore
import top.youzix.gal.data.SupabaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 本机安装的应用与本地作品库匹配上的一条。 */
data class LocalState(
    val games: List<top.youzix.gal.data.LocalGame> = emptyList(),
    val query: String = "",
    val favoritesOnly: Boolean = false,
    val scanning: Boolean = false,
    val message: String? = null,
    /** 排序：recent 最近游玩 / title 名称 / playtime 时长 / added 添加时间。 */
    val sort: String = "recent",
) {
    val visible: List<top.youzix.gal.data.LocalGame>
        get() {
            val filtered = games.filter {
                (!favoritesOnly || it.favorite) && (query.isBlank() || it.title.contains(query, ignoreCase = true))
            }
            return when (sort) {
                "title" -> filtered.sortedBy { it.title }
                "playtime" -> filtered.sortedByDescending { it.playSeconds }
                "added" -> filtered.sortedByDescending { it.addedAt }
                else -> filtered.sortedWith(compareByDescending<top.youzix.gal.data.LocalGame> { it.lastPlayedAt }.thenByDescending { it.addedAt })
            }
        }
}

data class UpdateState(
    val checking: Boolean = false,
    val info: top.youzix.gal.data.ReleaseInfo? = null,
    val error: String? = null,
    val show: Boolean = false,
    val hasUpdate: Boolean = false,
    /** 这个版本被用户跳过过，弹窗里给出恢复提示。 */
    val skipped: Boolean = false,
    val downloading: Boolean = false,
    val downloaded: Boolean = false,
    val progress: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val installing: Boolean = false,
    val savedPath: String? = null,
)

data class TagWorksState(
    val tagId: String? = null,
    val tagName: String = "",
    val loading: Boolean = false,
    val works: List<top.youzix.gal.core.WorkSummary> = emptyList(),
    val error: String? = null,
)

data class TagSearchState(
    val query: String = "",
    val loading: Boolean = false,
    val hits: List<top.youzix.gal.core.Tag> = emptyList(),
    val error: String? = null,
)

data class CompanySearchState(
    val query: String = "",
    val loading: Boolean = false,
    val hits: List<top.youzix.gal.data.NextMoeClient.CompanyHit> = emptyList(),
    val error: String? = null,
)

data class InstalledWork(
    val workId: String,
    val title: String,
    val app: top.youzix.gal.data.InstalledGame,
)

data class HomeState(
    val installed: List<top.youzix.gal.data.InstalledGame> = emptyList(),
    val installedWorks: List<InstalledWork> = emptyList(),
    val loading: Boolean = true,
    val recommendations: List<WorkSummary> = emptyList(),
    val recent: List<WorkSummary> = emptyList(),
    val weekly: List<WorkSummary> = emptyList(),
    val highest: List<WorkSummary> = emptyList(),
    val source: Source = Source.NEXTMOE,
    val fallbackReason: String? = null,
    val error: AppError? = null,
)

data class WorksFilter(
    val tagId: String? = null,
    val tagName: String? = null,
    val companyId: String? = null,
    val companyName: String? = null,
    val olang: String? = null,
    val platform: String? = null,
    val year: Int? = null,
    val contentRating: String? = null,
    val minScore: Double? = null,
) {
    val activeCount: Int
        get() = listOfNotNull(tagId, companyId, olang, platform, year, contentRating, minScore).size
}

data class WorksState(
    val initialized: Boolean = false,
    val query: String = "",
    val sort: String = "all",
    val filter: WorksFilter = WorksFilter(),
    val items: List<WorkSummary> = emptyList(),
    val cursor: String? = null,
    /** 「全部」模式下 VNDB 的下一页页号。 */
    val vndbPage: Int = 1,
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val tags: List<Tag> = emptyList(),
    val companies: List<Company> = emptyList(),
    val error: AppError? = null,
    val source: Source = Source.NEXTMOE,
    val fallbackReason: String? = null,
)

data class DetailState(
    val loading: Boolean = true,
    val supplementLoading: Boolean = false,
    /** 资源站（SearchGal）单独一个加载位：详情页其它补充数据在跑时不能把这次查询挡掉。 */
    val resourcesLoading: Boolean = false,
    val ymgal: YmgalGame? = null,
    val cngal: CnGalEntry? = null,
    val resources: List<ResourceSource> = emptyList(),
    val downloads: List<Pair<String, String>> = emptyList(),
    val detail: WorkDetail? = null,
    val record: UserRecord = UserRecord(""),
    val reviews: List<Review> = emptyList(),
    val walkthroughs: List<WalkthroughSummary> = emptyList(),
    val walkthroughLoading: Boolean = false,
    val walkthroughError: String? = null,
    val walkthroughR18Only: Boolean = false,
    val speedResults: List<Pair<String, Long>> = emptyList(),
    val speedTesting: Boolean = false,
    /** 上次测速时间（0 表示没测过），用于弹窗里显示「上次测速」与重新测速。 */
    val speedAt: Long = 0,
    /** 本机检测到的同名应用（>=60% 相似），用于把「下载」换成「打开」。 */
    val installedGame: top.youzix.gal.data.InstalledGame? = null,
    /** 首次检测到但用户还没确认过，需要弹窗询问。 */
    val installedPrompt: Boolean = false,
    /** 攻略预览：先看角色和选项段，再决定导入哪些。 */
    val preview: top.youzix.gal.core.WalkthroughChart? = null,
    val previewLoading: Boolean = false,
    val previewWalkthrough: top.youzix.gal.core.WalkthroughSummary? = null,
    /** 从角色卡进入预览时只显示这个角色的线路。 */
    val previewCharacter: String? = null,
    val routeImporting: Boolean = false,
    val routeImportMessage: String? = null,
    val error: AppError? = null,
)

data class RoutesState(
    val workId: String? = null,
    val workTitle: String = "",
    val characters: List<Character> = emptyList(),
    val routes: List<Route> = emptyList(),
    val selectedRoute: Route? = null,
    val nodes: List<RouteNode> = emptyList(),
    val walkthroughs: List<WalkthroughSummary> = emptyList(),
    val walkthroughError: String? = null,
    val walkthroughR18Only: Boolean = false,
    val sources: List<RouteSourceStatus> = emptyList(),
    val allRoutes: List<Pair<Route, String>> = emptyList(),
    val importing: Boolean = false,
    val loading: Boolean = false,
    val error: AppError? = null,
)

data class ProfileState(
    val installed: List<top.youzix.gal.data.InstalledGame> = emptyList(),
    val appListGranted: Boolean = false,
    val scanning: Boolean = false,
    val favorites: Int = 0,
    val played: Int = 0,
    val reviews: Int = 0,
    val tab: PlayState = PlayState.PLAYED,
    val entries: List<Pair<WorkSummary, UserRecord>> = emptyList(),
    val dynamicColor: Boolean = true,
    val paletteIndex: Int = 0,
    /** 预测性返回（Android 13+ 由系统动画接管返回手势）。 */
    val predictiveBack: Boolean = true,
    val darkMode: String = "system",
    val apiBaseUrl: String = "",
    val ymgalClientId: String = "",
    val nsfw: Boolean = false,
    val userName: String = "本地用户",
    val avatarPath: String? = null,
    /** 登录状态下优先展示的云端昵称 / 头像地址；未登录为 null。 */
    val cloudName: String? = null,
    val cloudAvatarUrl: String? = null,
)

data class SettingsState(
    val hideStatusBar: Boolean = false,
    val localColumns: Int = 0,
    /** 上次停留在哪个一级页面：home / local。 */
    val lastMode: String = "home",
    val dynamicColor: Boolean = true,
    val paletteIndex: Int = 0,
    /** 预测性返回（Android 13+ 由系统动画接管返回手势）。 */
    val predictiveBack: Boolean = true,
    val darkMode: String = "system",
    val nsfw: Boolean = false,
    val loadPriority: String = "mix",
    val onlySearchGal: Boolean = false,
    val openInApp: Boolean = false,
    val autoCheckUpdate: Boolean = true,
    val apiBaseUrl: String = "",
    val ymgalClientId: String = "",
    val ymgalClientSecret: String = "",
    val searchGalBaseUrl: String = top.youzix.gal.data.SearchGalClient.DEFAULT_BASE,
    val userName: String = "本地用户",
    val avatarPath: String? = null,
    val apiBase: String = "",
    val apiCandidates: List<String> = emptyList(),
    val speedResults: Map<String, Long> = emptyMap(),
    val speedTesting: Boolean = false,
    val disclaimerAccepted: Boolean = true,
    val downloadRetry: Boolean = false,
    val downloadRetryCount: Int = 2,
    val panParse: Boolean = true,
    val multiThreadDownload: Boolean = false,
    val downloadSegments: Int = 8,
    val wifiGuard: Boolean = true,
    val downloadDir: String = "",
    val panApiBase: String = "",
    val panApiKey: String = "",
    val supabaseEndpoint: String = "",
    val supabaseProxyHost: String = "",
    val supabaseProxyPort: Int = 0,
)

/** 内置候选线路：开源版不内置，用户可在设置页自行添加线路。 */
private val DEFAULT_API_CANDIDATES = listOf<String>()

class GalViewModel(
    private val repo: GalRepository,
    private val settings: SettingsStore,
    private val installedApps: top.youzix.gal.data.InstalledApps,
    private val downloadCenter: top.youzix.gal.data.DownloadCenter,
    private val localCache: top.youzix.gal.data.LocalCache,
) : ViewModel() {

    private val _home = MutableStateFlow(HomeState())
    val home: StateFlow<HomeState> = _home.asStateFlow()

    private val _works = MutableStateFlow(WorksState())
    private val _companySearch = MutableStateFlow(CompanySearchState())
    val companySearch: StateFlow<CompanySearchState> = _companySearch.asStateFlow()

    private val _tagSearch = MutableStateFlow(TagSearchState())
    val tagSearch: StateFlow<TagSearchState> = _tagSearch.asStateFlow()
    val works: StateFlow<WorksState> = _works.asStateFlow()

    private val updateChecker = top.youzix.gal.data.UpdateChecker()


    private val _local = MutableStateFlow(LocalState())
    val local: StateFlow<LocalState> = _local

    private val _update = MutableStateFlow(UpdateState())
    val update: StateFlow<UpdateState> = _update

    private val _tagWorks = MutableStateFlow(TagWorksState())
    val tagWorks: StateFlow<TagWorksState> = _tagWorks

    private val _detail = MutableStateFlow(DetailState())

    /** 后台预热的资源站查询；用户点「下载」时先等它，避免同一部作品并发查两遍。 */
    private var prefetchJob: kotlinx.coroutines.Job? = null
    val detail: StateFlow<DetailState> = _detail.asStateFlow()

    private val _routes = MutableStateFlow(RoutesState())
    val routes: StateFlow<RoutesState> = _routes.asStateFlow()

    private val _profile = MutableStateFlow(ProfileState())
    val profile: StateFlow<ProfileState> = _profile.asStateFlow()

    private val _settings = MutableStateFlow(
        SettingsState(
            hideStatusBar = settings.hideStatusBar,
            dynamicColor = settings.dynamicColor,
            paletteIndex = settings.paletteIndex,
            lastMode = settings.lastMode,
            predictiveBack = settings.predictiveBack,
            darkMode = settings.darkMode,
            nsfw = settings.nsfw,
            apiBaseUrl = settings.apiBaseUrl,
            ymgalClientId = settings.ymgalClientId,
            ymgalClientSecret = settings.ymgalClientSecret,
            userName = settings.userName,
            downloadRetry = settings.downloadRetry,
            downloadRetryCount = settings.downloadRetryCount,
            localColumns = settings.localColumns,
            loadPriority = settings.loadPriority,
            onlySearchGal = settings.onlySearchGal,
            openInApp = settings.openInApp,
            autoCheckUpdate = settings.autoCheckUpdate,
            panParse = settings.panParse,
            multiThreadDownload = settings.multiThreadDownload,
            downloadSegments = settings.downloadSegments,
            wifiGuard = settings.wifiGuard,
            downloadDir = settings.downloadDir,
            panApiBase = settings.panApiBase,
            panApiKey = settings.panApiKey,
            supabaseEndpoint = settings.supabaseEndpoint,
            supabaseProxyHost = settings.supabaseProxyHost,
            supabaseProxyPort = settings.supabaseProxyPort,
        ),
    )
    val settingsState: StateFlow<SettingsState> = _settings.asStateFlow()

    private val _downloads = MutableStateFlow<List<top.youzix.gal.data.DownloadTask>>(emptyList())
    private val _downloadSpeeds = MutableStateFlow<Map<Long, Long>>(emptyMap())
    val downloadSpeeds: StateFlow<Map<Long, Long>> = _downloadSpeeds
    val downloads: StateFlow<List<top.youzix.gal.data.DownloadTask>> = _downloads.asStateFlow()

    init {
        repo.nsfw = settings.nsfw
        repo.loadPriority = settings.loadPriority
        repo.searchGalBaseUrl = settings.searchGalBaseUrl
        repo.setApiBase(settings.apiBase)
        _settings.update {
            it.copy(
                apiBase = settings.apiBase,
                avatarPath = settings.avatarPath,
                apiCandidates = DEFAULT_API_CANDIDATES,
                disclaimerAccepted = settings.disclaimerAccepted,
            )
        }
        refreshDownloads()
        // 不在启动时全盘扫描已装应用（包管理器遍历 + 标题相似度匹配是启动最重的一步），
        // 挪到「我的」页首次进入时由 refreshProfile 触发。
        refreshHome()
        refreshProfile()
    }

    // ---------------- home ----------------

    fun refreshHome() {
        _home.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    // 四个来源并行请求：串行时总耗时是四次往返之和，热门一块经常要等几秒；
                    // 并行后首屏时间约等于最慢的那一路。
                    kotlinx.coroutines.coroutineScope {
                        val popular = async { repo.recommend("popularity", 12) }
                        val weekly = async { repo.recommend("rating_nextmoe", 12) }
                        val highest = async { repo.recommend("rating_vndb", 12) }
                        val recent = async { repo.recent(5) }
                        Quad(popular.await(), weekly.await(), highest.await(), recent.await(), repo.lastSource, repo.lastFallbackReason)
                    }
                }
            }
            result.onSuccess { q ->
                _home.update {
                    it.copy(
                        loading = false,
                        recommendations = q.popular,
                        weekly = q.weekly,
                        highest = q.highest,
                        recent = q.recent,
                        source = q.source,
                        fallbackReason = q.reason,
                        error = null,
                    )
                }
            }.onFailure { t -> _home.update { it.copy(loading = false, error = AppError.from(t)) } }
        }
    }

    private data class Quad(
        val popular: List<WorkSummary>,
        val weekly: List<WorkSummary>,
        val highest: List<WorkSummary>,
        val recent: List<WorkSummary>,
        val source: Source,
        val reason: String?,
    )

    // ---------------- works ----------------

    fun setQuery(q: String) {
        _works.update { it.copy(query = q) }
    }

    /** 搜到的作品是不是 R18：命中时界面弹窗询问是否开启 R18 显示。 */
    // ---------- 本地模式 ----------

    fun refreshLocal(context: android.content.Context) {
        val games = runCatching { top.youzix.gal.data.LocalGameStore(context).all() }.getOrDefault(emptyList())
        _local.update { it.copy(games = games) }
    }

    fun setLocalQuery(query: String) = _local.update { it.copy(query = query) }

    fun toggleLocalFavorites() = _local.update { it.copy(favoritesOnly = !it.favoritesOnly) }

    fun clearLocalMessage() = _local.update { it.copy(message = null) }

    fun saveLocalGame(context: android.content.Context, game: top.youzix.gal.data.LocalGame) {
        viewModelScope.launch {
            val store = top.youzix.gal.data.LocalGameStore(context)
            val all = withContext(Dispatchers.IO) {
                val merged = store.all().filterNot { it.id == game.id } + game
                store.save(merged)
                merged.sortedByDescending { it.addedAt }
            }
            _local.update { it.copy(games = all) }
        }
    }

    fun removeLocalGame(context: android.content.Context, id: String) {
        viewModelScope.launch {
            val store = top.youzix.gal.data.LocalGameStore(context)
            val all = withContext(Dispatchers.IO) {
                val left = store.all().filterNot { it.id == id }
                store.save(left)
                left
            }
            _local.update { it.copy(games = all, message = "已移除") }
        }
    }

    /** 批量设置收藏状态：多选操作里一次改一批。 */
    /** 备份本地库到用户选的 JSON 文件；返回错误文案，成功返回 null。 */
    fun exportLocalLibrary(context: android.content.Context, uri: android.net.Uri): String? = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(top.youzix.gal.data.LocalGameStore(context).exportText().toByteArray())
        } ?: error("无法写入所选文件")
    }.exceptionOrNull()?.let { "导出失败（${it.javaClass.simpleName}）" }

    /** 从 JSON 备份恢复，按路径去重；返回新增条数，失败返回 -1。 */
    fun importLocalLibrary(context: android.content.Context, uri: android.net.Uri): Int {
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
        }.getOrNull() ?: return -1
        val store = top.youzix.gal.data.LocalGameStore(context)
        val incoming = store.parseText(text) ?: return -1
        val existing = store.all()
        val paths = existing.map { it.path }.toSet()
        val added = incoming.filter { it.path.isBlank() || it.path !in paths }
        if (added.isNotEmpty()) store.save(existing + added)
        refreshLocal(context)
        _local.update { it.copy(message = "已导入 ${added.size} 部作品，跳过 ${incoming.size - added.size} 条重复") }
        return added.size
    }

    /** 批量匹配封面：逐条走封面源，全部结束后刷新。 */
    fun matchLocalCovers(context: android.content.Context, ids: Set<String>) {
        viewModelScope.launch {
            ids.forEach { id -> matchLocalCover(context, id) }
            refreshLocal(context)
            _local.update { it.copy(message = "已为 ${ids.size} 部作品匹配封面") }
        }
    }

    fun setLocalFavoriteBatch(context: android.content.Context, ids: Set<String>, favorite: Boolean) {
        ids.forEach { id ->
            val game = _local.value.games.firstOrNull { it.id == id } ?: return@forEach
            saveLocalGame(context, game.copy(favorite = favorite))
        }
    }

    fun toggleLocalFavorite(context: android.content.Context, id: String) {
        val game = _local.value.games.firstOrNull { it.id == id } ?: return
        saveLocalGame(context, game.copy(favorite = !game.favorite))
    }

    fun scanLocal(context: android.content.Context, uri: android.net.Uri, onResult: (List<top.youzix.gal.data.ScanCandidate>) -> Unit) {
        _local.update { it.copy(scanning = true) }
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) {
                runCatching { top.youzix.gal.data.LocalScanner(context).scan(uri) }.getOrDefault(emptyList())
            }
            _local.update { it.copy(scanning = false) }
            onResult(found)
        }
    }

    fun addScanned(context: android.content.Context, list: List<top.youzix.gal.data.ScanCandidate>) {
        viewModelScope.launch {
            val store = top.youzix.gal.data.LocalGameStore(context)
            val all = withContext(Dispatchers.IO) {
                val existing = store.all()
                val added = list.filter { c -> existing.none { it.path == c.path } }
                    .map { c ->
                        top.youzix.gal.data.LocalGame(
                            title = c.title,
                            path = c.path,
                            engine = c.engine,
                            launchMode = c.engine,
                        )
                    }
                val merged = existing + added
                store.save(merged)
                merged.sortedByDescending { it.addedAt }
            }
            _local.update { it.copy(games = all, message = "已添加 ${list.size} 个本地游戏") }
        }
    }

    fun matchLocalCover(context: android.content.Context, id: String) {
        val game = _local.value.games.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { repo.matchCover(game.title) }.getOrDefault(null to "匹配失败") }
            val url = result.first
            if (url.isNullOrBlank()) {
                _local.update { it.copy(message = "封面匹配失败：${result.second}") }
                return@launch
            }
            saveLocalGame(context, game.copy(coverUrl = url))
            _local.update { it.copy(message = "封面来自 ${result.second}") }
        }
    }

    /** 启动本地游戏：按启动方式找已安装的运行环境，找不到就如实说明缺什么。 */
    fun startLocalGame(context: android.content.Context, id: String) {
        val game = _local.value.games.firstOrNull { it.id == id } ?: return
        saveLocalGame(context, game.copy(lastPlayedAt = System.currentTimeMillis(), launchCount = game.launchCount + 1))
        val pm = context.packageManager
        val candidates = when (game.launchMode) {
            "Android" -> listOf(game.launchTarget).filter { it.isNotBlank() }
            "PC", "Ren'Py" -> listOf("com.winlator", "com.winlator.cmod")
            "ONScripter" -> listOf("com.yuri.ons", "org.onscripter.ons", "com.onscripter.ons")
            "Tyrano" -> listOf("com.tyranoscript.tyrano", "tyrano.android")
            "Artemis" -> listOf("com.artemis.engine")
            else -> listOf("org.tvp.kirikiri2", "com.tvp.kirikiri2", "kr.kirikiri.krkr2", "com.krkrz.krkrsdl2")
        }
        val target = candidates.firstOrNull { p ->
            p.isNotBlank() && runCatching { pm.getLaunchIntentForPackage(p) }.getOrNull() != null
        }
        if (target == null) {
            _local.update {
                it.copy(
                    message = "未检测到「${game.launchMode}」运行环境，请先安装对应模拟器（期望包名：${candidates.joinToString(" / ")}）",
                )
            }
            return
        }
        val intent = runCatching { pm.getLaunchIntentForPackage(target) }.getOrNull()
        if (intent == null) {
            _local.update { it.copy(message = "这个运行环境没有可启动的入口") }
            return
        }
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { t -> _local.update { it.copy(message = "启动失败：${t.message}") } }
        saveLocalGame(context, game.copy(lastPlayedAt = System.currentTimeMillis()))
    }

    fun addLocalPlaytime(context: android.content.Context, id: String, seconds: Long) {
        if (seconds <= 0) return
        val game = _local.value.games.firstOrNull { it.id == id } ?: return
        // 按天累计，统计页才能画最近 7 天。
        val day = java.time.LocalDate.now().toString()
        val log = game.playLog.toMutableMap().apply { this[day] = (this[day] ?: 0L) + seconds }
        saveLocalGame(context, game.copy(playSeconds = game.playSeconds + seconds, playLog = log))
    }

    fun setLocalSort(sort: String) = _local.update { it.copy(sort = sort) }

    fun probeR18(query: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val hit = withContext(Dispatchers.IO) { runCatching { repo.probeR18(query) }.getOrDefault(false) }
            if (hit) onResult(true)
        }
    }

    /** 当前版本号（来自 BuildConfig，不写死）。 */
    private fun currentVersion(): String = top.youzix.gal.BuildConfig.VERSION_NAME
        .removePrefix("Beta-")
        .removePrefix("v")
        .removePrefix("V")

    fun setSort(sort: String) {
        _works.update { it.copy(sort = sort) }
        reloadWorks()
    }

    fun applyFilter(filter: WorksFilter) {
        _works.update { it.copy(filter = filter) }
        reloadWorks()
    }

    fun reloadWorks() {
        val s = _works.value
        // initialized 在发起时立即置位：表示「列表已经初始化过」，之后从详情页返回
        // 或切换 tab 回来都不再自动重新搜索（否则每次都只拿回第一页 24 个）。
        _works.update { it.copy(loading = true, error = null, cursor = null, initialized = true) }
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val f = s.filter
                    if (s.sort == "all" && s.query.isBlank() && f.tagId == null && f.companyId == null &&
                        f.olang == null && f.contentRating == null && f.platform == null &&
                        f.year == null && f.minScore == null
                    ) {
                        val (all, next, vp) = repo.worksAll(null, 1)
                        return@withContext Triple(all, next, vp)
                    }
                    val (items, cursor) = repo.search(
                        query = s.query.ifBlank { null },
                        sort = s.sort,
                        cursor = null,
                        tagId = f.tagId,
                        companyId = f.companyId,
                        olang = f.olang,
                        contentRating = f.contentRating,
                        platform = f.platform,
                        year = f.year,
                        minScore = f.minScore,
                    )
                    Triple(items, cursor, 2)
                }
            }
            result.onFailure { t ->
                _works.update { it.copy(loading = false, loadingMore = false, initialized = true, error = AppError.from(t)) }
            }
            result.onSuccess { (items, cursor, vndbPage) ->
                _works.update {
                    it.copy(
                        loading = false, items = items, cursor = cursor,
                        vndbPage = vndbPage,
                        source = repo.lastSource, fallbackReason = repo.lastFallbackReason, error = null,
                    )
                }
            }.onFailure { t -> _works.update { it.copy(loading = false, error = AppError.from(t)) } }
        }
    }

    /** 标签搜索（搜索页「标签」模式）：NextMoe 跨实体搜索 object=tag。 */
    fun searchTags(q: String) {
        if (q.isBlank()) {
            _tagSearch.value = TagSearchState(query = q)
            return
        }
        _tagSearch.value = TagSearchState(query = q, loading = true)
        viewModelScope.launch {
            val hits = runCatching {
                withContext(Dispatchers.IO) { repo.searchTags(q) }
            }.getOrDefault(emptyList())
            _tagSearch.value =
                if (hits.isEmpty()) {
                    TagSearchState(query = q, loading = false, error = "没有匹配的标签，试试更短或更常见的词")
                } else {
                    TagSearchState(query = q, loading = false, hits = hits)
                }
        }
    }

    /** 会社/发行商/开发商搜索：走 NextMoe 的跨实体搜索（object=company）。 */
    fun searchCompanies(q: String) {
        if (q.isBlank()) {
            _companySearch.value = CompanySearchState(query = q)
            return
        }
        _companySearch.value = CompanySearchState(query = q, loading = true)
        viewModelScope.launch {
            val hits = runCatching {
                withContext(Dispatchers.IO) { repo.searchCompanies(q) }
            }.getOrDefault(emptyList())
            _companySearch.value =
                if (hits.isEmpty()) {
                    CompanySearchState(query = q, loading = false, error = "没有找到相关会社，试试更短的名字")
                } else {
                    CompanySearchState(query = q, loading = false, hits = hits)
                }
        }
    }

    /** 点会社 → 作品页直接按这家会社过滤。 */
    fun openCompany(companyId: String, companyName: String) {
        _works.update {
            it.copy(query = "", filter = it.filter.copy(companyId = companyId, companyName = companyName))
        }
        reloadWorks()
    }

    fun clearCompanyFilter() {
        _works.update { it.copy(filter = it.filter.copy(companyId = null, companyName = null)) }
        reloadWorks()
    }

    /** 角色表情包：列表来自鲲 Galgame 表情包站（经 NextMoe /v2/sticker 面）。 */
    fun loadStickers(characterId: String, onDone: (List<top.youzix.gal.data.NextMoeClient.Sticker>) -> Unit) {
        viewModelScope.launch {
            val stickers = runCatching {
                withContext(Dispatchers.IO) { repo.characterStickers(characterId) }
            }.getOrDefault(emptyList())
            onDone(stickers)
        }
    }

    /** 画廊：拉首页截图（Getchu 优先、VNDB 其次，已由数据层排序）。 */
    fun loadScreenshots(
        workId: String,
        nsfw: Boolean,
        onDone: (List<top.youzix.gal.data.NextMoeClient.WorkScreenshot>, String?, String?) -> Unit,
    ) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { repo.screenshots(workId, nsfw, null) }
            }
            result.fold(
                onSuccess = { page ->
                    onDone(page.items.filter { it.sexual <= 0 || nsfw }, page.nextCursor, null)
                },
                onFailure = { e -> onDone(emptyList(), null, e.message ?: e.javaClass.simpleName) },
            )
        }
    }

    /** 画廊：用游标拉下一页并追加。 */
    fun loadMoreScreenshots(
        workId: String,
        nsfw: Boolean,
        cursor: String,
        onDone: (List<top.youzix.gal.data.NextMoeClient.WorkScreenshot>, String?, String?) -> Unit,
    ) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { repo.screenshots(workId, nsfw, cursor) }
            }
            result.fold(
                onSuccess = { page ->
                    onDone(page.items.filter { it.sexual <= 0 || nsfw }, page.nextCursor, null)
                },
                onFailure = { e -> onDone(emptyList(), cursor, e.message ?: e.javaClass.simpleName) },
            )
        }
    }

    fun loadMoreWorks() {
        val s = _works.value
        val cursor = s.cursor ?: return
        if (s.loadingMore || s.loading) return
        _works.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val f = s.filter
                    if (s.sort == "all" && s.query.isBlank() && f.tagId == null && f.companyId == null &&
                        f.olang == null && f.contentRating == null && f.platform == null &&
                        f.year == null && f.minScore == null
                    ) {
                        val (all, next, vp) = repo.worksAll(cursor, s.vndbPage)
                        return@withContext Triple(all, next, vp)
                    }
                    val (pageItems, pageCursor) = repo.search(
                        query = s.query.ifBlank { null },
                        sort = s.sort,
                        cursor = cursor,
                        tagId = f.tagId,
                        companyId = f.companyId,
                        olang = f.olang,
                        contentRating = f.contentRating,
                        platform = f.platform,
                        year = f.year,
                        minScore = f.minScore,
                    )
                    Triple(pageItems, pageCursor, s.vndbPage)
                }
            }.onSuccess { (items, next, vp) ->
                _works.update {
                    it.copy(
                        loadingMore = false,
                        items = (it.items + items).distinctBy { w -> w.id },
                        cursor = next,
                        vndbPage = vp,
                    )
                }
            }.onFailure { t -> _works.update { it.copy(loadingMore = false, error = AppError.from(t)) } }
        }
    }

    fun loadFilterVocabulary() {
        if (_works.value.tags.isNotEmpty()) return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { repo.tags() to repo.companies() }
            }.onSuccess { (tags, companies) ->
                _works.update { it.copy(tags = tags, companies = companies) }
            }
        }
    }

    // ---------------- detail ----------------

    /** 作品页首次进入时确保真的发一次请求；已初始化过就什么都不做（保留已加载的完整列表）。 */
    fun ensureWorksLoaded() {
        if (!_works.value.initialized) reloadWorks()
    }

    fun acceptDisclaimer() {
        settings.disclaimerAccepted = true
        _settings.update { it.copy(disclaimerAccepted = true) }
    }

    fun openDetail(workId: String) {
        // 整段取数（缓存详情、记录、本机应用匹配、评论、线路）都放到 IO，
        // 主线程只负责赋值——从「我的-已玩」进详情时不会再卡住。
        _detail.value = DetailState(loading = true)
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val d = repo.detail(workId)
                    val matched = runCatching {
                        installedApps.bestMatch(d.summary.titleZh ?: d.summary.title)
                    }.getOrNull()
                    val ask = matched != null &&
                        installedApps.confirmedTitle(matched.packageName) == null &&
                        !installedApps.dismissed(matched.packageName)
                    val cachedSpeed = repo.speed(workId)
                    DetailState(
                        loading = false,
                        supplementLoading = true,
                        detail = d,
                        record = repo.record(workId),
                        reviews = repo.reviews(workId),
                        speedResults = cachedSpeed?.second ?: emptyList(),
                        speedAt = cachedSpeed?.first ?: 0L,
                        installedGame = matched,
                        installedPrompt = ask,
                        resources = localCache.resources(workId),
                    )
                }
            }
            loaded
                .onSuccess { state ->
                    _detail.value = state
                    val title = state.detail?.summary?.titleZh ?: state.detail?.summary?.title ?: return@onSuccess
                    loadSupplements(workId, title, state.detail?.summary?.title ?: title)
                    // 后台预热：用户点「下载」之前就把资源站查好，避免首点撞上公共实例冷启动。
                    prefetchResources(workId, title)
                    // 详情命中缓存时角色经常是空的（旧版本没存这张表），补拉一次。
                    if (state.detail?.characters.isNullOrEmpty()) ensureCharacters(workId)
                    // vc117：Bangumi 互补（角色简介/立绘+中文标签）后台回填，不拖首屏。
                    enrichBangumiAfter(workId, state.detail!!)
                    loadWalkthroughs(workId)
                }
                .onFailure { t -> _detail.update { it.copy(loading = false, error = AppError.from(t)) } }
        }
    }

    /** vc117：Bangumi 互补回填，只作用于当前打开的那部作品。 */
    private fun enrichBangumiAfter(workId: String, d: top.youzix.gal.core.WorkDetail) {
        if (d.characters.isEmpty()) return
        viewModelScope.launch {
            val en = withContext(Dispatchers.IO) {
                runCatching { repo.enrichBangumi(d, SupabaseAuth.cloudBase()) }.getOrNull()
            } ?: return@launch
            if (en === d) return@launch
            _detail.update { current ->
                val cur = current.detail ?: return@update current
                if (cur.summary.id != workId) current else current.copy(detail = en)
            }
        }
    }

    /** 补拉角色：只回填发起请求的那部作品。 */
    private fun ensureCharacters(workId: String) {
        viewModelScope.launch {
            val list = runCatching { withContext(Dispatchers.IO) { repo.characters(workId) } }.getOrDefault(emptyList())
            if (list.isEmpty()) return@launch
            _detail.update { current ->
                val detail = current.detail
                if (detail == null || detail.summary.id != workId) {
                    current
                } else {
                    current.copy(detail = detail.copy(characters = list))
                }
            }
        }
    }

    fun loadWalkthroughs(workId: String) {
        _detail.update { it.copy(walkthroughLoading = true, walkthroughError = null) }
        viewModelScope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { repo.walkthroughs(workId) } }
            val fallback = repo.walkthroughNsFwFallback
            result.onSuccess { list ->
                _detail.update {
                    it.copy(
                        walkthroughs = list,
                        walkthroughLoading = false,
                        walkthroughR18Only = list.isNotEmpty() && fallback,
                    )
                }
            }.onFailure { t ->
                _detail.update {
                    it.copy(
                        walkthroughLoading = false,
                        walkthroughError = t.message ?: t.javaClass.simpleName,
                    )
                }
            }
        }
    }

    /** 下载弹窗：对每条链接（NextMoe 直链 + SearchGal 免登录直链）真实计时，自动选最快的一条。 */
    fun speedTestDownloads() {
        if (_detail.value.speedTesting) return
        val links = downloadCandidates(_detail.value)
        if (links.isEmpty()) {
            ensureResources()
            return
        }
        _detail.update { it.copy(speedTesting = true, speedResults = emptyList()) }
        viewModelScope.launch {
            val results = withContext(Dispatchers.IO) {
                val attempts = if (settings.downloadRetry) settings.downloadRetryCount.coerceIn(1, 5) + 1 else 1
                links.map { (label, url) ->
                    var ms = -1L
                    var tried = 0
                    while (tried < attempts && ms < 0) {
                        val start = System.currentTimeMillis()
                        ms = runCatching {
                            Http.get(url, timeoutMs = 12_000)
                            System.currentTimeMillis() - start
                        }.getOrDefault(-1L)
                        tried++
                    }
                    "$label|$url" to ms
                }
            }
            repo.saveSpeed(_detail.value.detail?.summary?.id ?: return@launch, results)
            _detail.update { it.copy(speedTesting = false, speedResults = results, speedAt = System.currentTimeMillis()) }
        }
    }

    /** 候选下载链接：NextMoe 直链在前，SearchGal 免登录直链在后，按 URL 去重并限量。 */
    private fun downloadCandidates(state: DetailState): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        // 开了「仅加载 SearchGal」就只走聚合源，NextMoe 自带链接不再混进来。
        if (!settings.onlySearchGal) state.downloads.forEach { (label, url) -> list += label to url }
        state.resources.forEach { src ->
            src.items.forEach { item -> list += "${src.platform} · ${item.name}" to item.url }
        }
        return list.distinctBy { it.second }.take(24)
    }

    /** SearchGal 首次查询要十几秒，只在打开下载弹窗时拉，别拖慢详情首屏。 */
    fun ensureResources() {
        val state = _detail.value
        // 只用 resourcesLoading 判断：详情页的 supplementLoading 在首屏就在跑，拿它当闸门会让第一次点击被吞掉。
        if (state.resourcesLoading || state.resources.isNotEmpty()) return
        val workId = state.detail?.summary?.id.orEmpty()
        val title = state.detail?.summary?.titleZh ?: state.detail?.summary?.title
        if (title.isNullOrBlank() || workId.isBlank()) {
            // 详情还没回来（用户点得快）就先挂起，等标题到位再自动补查，不用他再点一次。
            _detail.update { it.copy(resourcesLoading = true) }
            viewModelScope.launch {
                repeat(24) {
                    kotlinx.coroutines.delay(500)
                    val d = _detail.value.detail
                    val ready = d?.summary?.titleZh ?: d?.summary?.title
                    if (!ready.isNullOrBlank() && _detail.value.detail?.summary?.id.orEmpty().isNotBlank()) {
                        _detail.update { it.copy(resourcesLoading = false) }
                        ensureResources()
                        return@launch
                    }
                }
                _detail.update { it.copy(resourcesLoading = false) }
            }
            return
        }
        // 换作品先清空上一部的资源站结果，避免弹窗里还是上一部的链接。
        _detail.update { it.copy(resourcesLoading = true, resources = localCache.resources(workId)) }
        viewModelScope.launch {
            // 预热还在跑就等它出结果，多半一次就命中，不用再发一轮请求。
            prefetchJob?.join()
            if (_detail.value.resources.isNotEmpty()) {
                _detail.update { it.copy(resourcesLoading = false) }
                return@launch
            }
            var res = withContext(Dispatchers.IO) {
                runCatching {
                    // 流式渐进（vc117）：每查到一个站就先回填弹窗，站点陆续出现。
                    repo.resources(title) { partial ->
                        _detail.update { current ->
                            if (current.detail?.summary?.id.orEmpty() != workId) current
                            else current.copy(resources = partial)
                        }
                    }
                }.getOrDefault(emptyList())
            }
            // 公共实例第一次查询经常是冷的（返回空或超时），这里退避重试：2s、4s 各一次，
            // 期间弹窗一直显示「正在查询」，不会先闪一下「没有找到」。
            val backoff = longArrayOf(2_000L, 4_000L)
            var attempt = 0
            while (res.isEmpty() && attempt < backoff.size) {
                kotlinx.coroutines.delay(backoff[attempt])
                res = withContext(Dispatchers.IO) { runCatching { repo.resources(title) }.getOrDefault(emptyList()) }
                attempt++
            }
            if (res.isNotEmpty()) localCache.saveResources(workId, res)
            // 结果只回填到发起请求的那部作品：期间切到别的作品（A 点下载但 B 在打开）时直接丢弃。
            _detail.update { current ->
                if (current.detail?.summary?.id.orEmpty() != workId) {
                    current.copy(resourcesLoading = false)
                } else {
                    current.copy(resourcesLoading = false, resources = res)
                }
            }
        }
    }

    /** 下载弹窗的「重试」：无视缓存与已有结果，重新查询一遍资源站。 */
    fun retryResources() {
        val state = _detail.value
        if (state.resourcesLoading) return
        val workId = state.detail?.summary?.id.orEmpty()
        val title = state.detail?.summary?.titleZh ?: state.detail?.summary?.title
        if (title.isNullOrBlank() || workId.isBlank()) return
        _detail.update { it.copy(resourcesLoading = true, resources = emptyList()) }
        viewModelScope.launch {
            prefetchJob?.join()
            var res = withContext(Dispatchers.IO) {
                runCatching {
                    repo.resources(title) { partial ->
                        _detail.update { current ->
                            if (current.detail?.summary?.id.orEmpty() != workId) current
                            else current.copy(resources = partial)
                        }
                    }
                }.getOrDefault(emptyList())
            }
            val backoff = longArrayOf(2_000L, 4_000L)
            var attempt = 0
            while (res.isEmpty() && attempt < backoff.size) {
                kotlinx.coroutines.delay(backoff[attempt])
                res = withContext(Dispatchers.IO) { runCatching { repo.resources(title) }.getOrDefault(emptyList()) }
                attempt++
            }
            if (res.isNotEmpty()) localCache.saveResources(workId, res)
            _detail.update { current ->
                if (current.detail?.summary?.id.orEmpty() != workId) {
                    current.copy(resourcesLoading = false)
                } else {
                    current.copy(resourcesLoading = false, resources = res)
                }
            }
        }
    }

    /**
     * 后台预热资源站：详情页一打开就开始查（不占加载态、不影响首屏），
     * 结果写进本地缓存；用户点「下载」时直接命中，首点即有。
     */
    private fun prefetchResources(workId: String, title: String) {
        if (workId.isBlank() || title.isBlank()) return
        if (localCache.resources(workId).isNotEmpty()) return
        prefetchJob = viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { repo.resources(title) }.getOrDefault(emptyList())
            }
            if (res.isEmpty()) return@launch
            localCache.saveResources(workId, res)
            // 预热结果只回填到同一部作品，且不覆盖正在进行的显式查询。
            _detail.update { current ->
                if (current.detail?.summary?.id.orEmpty() != workId || current.resourcesLoading) {
                    current
                } else {
                    current.copy(resources = current.resources.ifEmpty { res })
                }
            }
        }
    }

    private fun loadSupplements(workId: String, titleZh: String, titleJa: String) {
        viewModelScope.launch {
            // 月幕 / CnGal / NextMoe 直链三路并行：三家接口各自可能要一两秒，
            // 串行排队时补充信息经常要五六秒才齐，并行后约等于最慢一家。
            kotlinx.coroutines.coroutineScope {
                val ym = async(Dispatchers.IO) { repo.ymgalSupplement(titleZh) ?: repo.ymgalSupplement(titleJa) }
                val cg = async(Dispatchers.IO) { repo.cngalSupplement(titleZh) ?: repo.cngalSupplement(titleJa) }
                val dl = async(Dispatchers.IO) { runCatching { repo.links(workId) }.getOrDefault(emptyList()) }
                val y = ym.await(); val c = cg.await(); val d = dl.await()
                _detail.update {
                    it.copy(supplementLoading = false, ymgal = y, cngal = c, downloads = d)
                }
            }
        }
    }

    fun toggleFavorite(workId: String) {
        val record = repo.toggleFavorite(workId)
        _detail.update { it.copy(record = record) }
        refreshProfile()
    }

    fun setState(workId: String, state: PlayState) {
        val record = repo.setState(workId, state)
        _detail.update { it.copy(record = record) }
        refreshProfile()
    }

    fun setScore(workId: String, score: Double?) {
        val record = repo.setScore(workId, score)
        _detail.update { it.copy(record = record) }
    }

    fun addReview(workId: String, score: Double?, content: String, spoiler: Boolean) {
        if (content.isBlank()) return
        viewModelScope.launch {
            val reviews = withContext(Dispatchers.IO) { repo.addReview(workId, score, content.trim(), spoiler) }
            _detail.update { it.copy(reviews = reviews) }
            refreshProfile()
        }
    }

    fun deleteReview(workId: String, id: Long) {
        viewModelScope.launch {
            val reviews = withContext(Dispatchers.IO) { repo.deleteReview(id, workId) }
            _detail.update { it.copy(reviews = reviews) }
            refreshProfile()
        }
    }

    // ---------------- routes ----------------

    fun openRoutes(workId: String) {
        _routes.value = RoutesState(workId = workId, loading = true)
        viewModelScope.launch {
            // 整段都必须离开主线程：walkthrough / routes / detail 都是网络 + 数据库调用，
            // 之前在 withContext 外面调，Android 会直接抛 NetworkOnMainThreadException。
            runCatching {
                withContext(Dispatchers.IO) {
                    val sources = repo.routeSources()
                    val detail = repo.cachedDetailOrNull(workId) ?: repo.detail(workId)
                    val routes = repo.routes(workId)
                    var walkthroughs = emptyList<WalkthroughSummary>()
                    var walkthroughError: String? = null
                    var r18Only = false
                    runCatching { repo.walkthroughs(workId) }
                        .onSuccess { walkthroughs = it }
                        .onFailure { walkthroughError = it.message ?: it.javaClass.simpleName }
                    // 空的两种情况要分开：被 R18 过滤掉（再取一次能看到），还是真的没有。
                    if (walkthroughs.isEmpty() && !repo.nsfw) {
                        val retry = runCatching { repo.walkthroughsIncludingR18(workId) }.getOrNull()
                        if (!retry.isNullOrEmpty()) {
                            walkthroughs = retry
                            r18Only = true
                        }
                    }
                    RoutesState(
                        workId = workId,
                        workTitle = detail.summary.titleZh ?: detail.summary.title,
                        characters = detail.characters,
                        routes = routes,
                        selectedRoute = routes.firstOrNull(),
                        nodes = routes.firstOrNull()?.let { repo.nodes(it.id) } ?: emptyList(),
                        walkthroughs = walkthroughs,
                        walkthroughError = walkthroughError,
                        walkthroughR18Only = r18Only,
                        sources = sources,
                        loading = false,
                    )
                }
            }.onSuccess { _routes.value = it }
                .onFailure { t -> _routes.update { it.copy(loading = false, error = AppError.from(t)) } }
        }
    }

    /** 导入一份 NextMoe 攻略：章节→路线，选项段→节点，结局→结局节点。 */
    /** 详情页「攻略」tab 的导入：workId 由页面传入，不依赖路线页是否打开过。 */
    fun importWalkthrough(workId: String, walkthrough: WalkthroughSummary) {
        if (_detail.value.routeImporting) return
        _detail.update { it.copy(routeImporting = true, routeImportMessage = null) }
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val chart = repo.walkthroughChart(walkthrough.id)
                    val routes = repo.importWalkthrough(workId, chart)
                    val selected = routes.firstOrNull()
                    Triple(routes, selected, selected?.let { repo.nodes(it.id) } ?: emptyList())
                }
            }
            result.onSuccess { (routes, selected, nodes) ->
                _detail.update {
                    it.copy(
                        routeImporting = false,
                        routeImportMessage = "已导入 ${routes.size} 条路线，可在「我的 → 攻略」查看",
                    )
                }
                // 路线页之前打开过这部作品的话，直接同步过去，不用退出重进。
                if (_routes.value.workId == workId) {
                    _routes.update {
                        it.copy(routes = routes, selectedRoute = selected, nodes = nodes, importing = false)
                    }
                }
            }.onFailure { t ->
                _detail.update {
                    it.copy(
                        routeImporting = false,
                        routeImportMessage = "导入失败：${t.message ?: t.javaClass.simpleName}",
                    )
                }
            }
        }
    }

    /** 「我的 → 攻略」：列出所有已导入路线（带作品名）。 */
    fun loadAllRoutes() {
        viewModelScope.launch {
            val list = runCatching {
                withContext(Dispatchers.IO) {
                    val titles = repo.workTitles()
                    repo.allRoutes().map { it to (titles[it.workId] ?: it.workId) }
                }
            }.getOrDefault(emptyList())
            _routes.update { it.copy(allRoutes = list) }
        }
    }

    fun importWalkthrough(walkthrough: WalkthroughSummary) {
        val workId = _routes.value.workId ?: return
        _routes.update { it.copy(importing = true) }
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val chart = repo.walkthroughChart(walkthrough.id)
                    repo.importWalkthrough(workId, chart)
                }
            }.onSuccess { routes ->
                val selected = routes.firstOrNull()
                _routes.update {
                    it.copy(
                        importing = false,
                        routes = routes,
                        selectedRoute = selected,
                        nodes = selected?.let { r -> repo.nodes(r.id) } ?: emptyList(),
                    )
                }
            }.onFailure { t ->
                _routes.update { it.copy(importing = false, error = AppError.from(t)) }
            }
        }
    }

    /** 按当前解析规则把这条攻略重新导入一版（旧数据直接替换）。 */
    fun reimportRoute(route: Route) {
        val walkthroughId = route.walkthroughId ?: return
        _routes.update { it.copy(importing = true) }
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val chart = repo.walkthroughChart(walkthroughId)
                    val routes = repo.importWalkthrough(route.workId, chart)
                    routes to routes.firstOrNull { it.id == route.id }
                }
            }.onSuccess { (routes, selected) ->
                _routes.update {
                    it.copy(
                        importing = false,
                        routes = routes,
                        selectedRoute = selected,
                        nodes = selected?.let { r -> repo.nodes(r.id) } ?: emptyList(),
                    )
                }
            }.onFailure { t ->
                _routes.update { it.copy(importing = false, error = AppError.from(t)) }
            }
        }
    }

    fun selectRoute(route: Route) {
        _routes.update { it.copy(selectedRoute = route, nodes = repo.nodes(route.id)) }
    }

    fun createRoute(character: Character) {
        val workId = _routes.value.workId ?: return
        viewModelScope.launch {
            val routes = withContext(Dispatchers.IO) { repo.createRouteFromCharacter(workId, character) }
            val selected = routes.firstOrNull()
            _routes.update {
                it.copy(routes = routes, selectedRoute = selected, nodes = selected?.let { r -> repo.nodes(r.id) } ?: emptyList())
            }
        }
    }

    fun setRouteStatus(route: Route, state: PlayState) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.saveRoute(route.copy(status = state)) }
            _routes.update { it.copy(routes = repo.routes(route.workId), selectedRoute = route.copy(status = state)) }
        }
    }

    fun addNode(label: String, kind: String, condition: String, notes: String) {
        val route = _routes.value.selectedRoute ?: return
        if (label.isBlank()) return
        viewModelScope.launch {
            val nodes = withContext(Dispatchers.IO) {
                repo.addNode(
                    RouteNode(
                        routeId = route.id,
                        label = label.trim(),
                        kind = kind,
                        condition = condition.trim(),
                        orderIndex = repo.nodes(route.id).size,
                        notes = notes.trim(),
                    ),
                )
            }
            _routes.update { it.copy(nodes = nodes) }
        }
    }

    fun deleteRoute(route: Route) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.deleteRoute(route.id) }
            _routes.value = _routes.value.copy(
                routes = _routes.value.routes.filterNot { it.id == route.id },
                selectedRoute = _routes.value.selectedRoute?.takeIf { it.id != route.id },
                nodes = if (_routes.value.selectedRoute?.id == route.id) emptyList() else _routes.value.nodes,
            )
            loadAllRoutes()
        }
    }

    fun deleteNode(node: RouteNode) {
        viewModelScope.launch {
            val nodes = withContext(Dispatchers.IO) { repo.deleteNode(node.id, node.routeId) }
            _routes.update { it.copy(nodes = nodes) }
        }
    }

    // ---------------- profile / settings ----------------

    fun refreshProfile(scanInstalled: Boolean = false) {
        // scanInstalled=true 表示用户进了「我的」页：这时才做已装应用扫描（启动最重的一步）；
        // 之后有结果就不再重复全盘扫。
        if (scanInstalled && _profile.value.installed.isEmpty() && !_profile.value.scanning) refreshInstalled()
        viewModelScope.launch {
            val (fav, played, reviews) = withContext(Dispatchers.IO) { repo.stats() }
            val tab = _profile.value.tab
            val entries = withContext(Dispatchers.IO) { repo.collection(tab) }
            _profile.update {
                it.copy(
                    favorites = fav, played = played, reviews = reviews,
                    entries = entries,
                    dynamicColor = settings.dynamicColor,
                    darkMode = settings.darkMode,
                    apiBaseUrl = settings.apiBaseUrl,
                    nsfw = settings.nsfw,
                    userName = settings.userName,
                    cloudName = if (top.youzix.gal.data.SupabaseAuth.isSignedIn()) top.youzix.gal.data.SupabaseAuth.displayName() else null,
                    cloudAvatarUrl = if (top.youzix.gal.data.SupabaseAuth.isSignedIn()) top.youzix.gal.data.SupabaseAuth.avatarUrl() else null,
                )
            }
        }
    }

    fun selectProfileTab(state: PlayState) {
        _profile.update { it.copy(tab = state) }
        viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) { repo.collection(state) }
            _profile.update { it.copy(entries = entries) }
        }
    }

    fun setLastMode(mode: String) {
        settings.lastMode = mode
    }

    fun setPredictiveBack(enabled: Boolean) {
        settings.predictiveBack = enabled
        _settings.update { it.copy(predictiveBack = enabled) }
    }

    fun setPalette(index: Int) {
        settings.paletteIndex = index
        _settings.update { it.copy(paletteIndex = index) }
    }

    fun setDynamicColor(enabled: Boolean) {
        settings.dynamicColor = enabled
        _settings.update { it.copy(dynamicColor = enabled) }
        _profile.update { it.copy(dynamicColor = enabled) }
    }

    /** 改显示名：空名字回落到「本地用户」，不做远程同步。 */
    fun setUserName(name: String) {
        val cleaned = name.trim().ifBlank { "本地用户" }
        settings.userName = cleaned
        _profile.update { it.copy(userName = cleaned) }
        _settings.update { it.copy(userName = cleaned) }
        // 登录状态：名字以云端为准，同步昵称到 user_metadata；本地值继续保留，退出登录后仍能显示。
        if (top.youzix.gal.data.SupabaseAuth.isSignedIn()) {
            _profile.update { it.copy(cloudName = cleaned) }
            viewModelScope.launch {
                try {
                    top.youzix.gal.data.SupabaseAuth.updateNickname(name.trim())
                    _profile.update { it.copy(cloudName = top.youzix.gal.data.SupabaseAuth.displayName()) }
                    android.widget.Toast.makeText(
                        top.youzix.gal.data.SupabaseAuth.appContext(), "名字已同步到云端",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                } catch (e: Throwable) {
                    _profile.update { it.copy(cloudName = null) }
                    android.widget.Toast.makeText(
                        top.youzix.gal.data.SupabaseAuth.appContext(),
                        "云端同步失败：${e.message}",
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    fun setDarkMode(mode: String) {
        settings.darkMode = mode
        _settings.update { it.copy(darkMode = mode) }
    }

    /** 只在弹窗确认后调用（R18 开启需要先读完 3 秒提醒）。 */
    // ---------------- 下载管理 ----------------

    fun refreshDownloads() {
        viewModelScope.launch {
            val tasks = withContext(Dispatchers.IO) {
                runCatching { downloadCenter.tasks() }.getOrDefault(emptyList())
            }
            // 下载引擎自己按秒采样速度，这里只负责把快照搬给界面。
            val speeds = withContext(Dispatchers.IO) {
                runCatching { downloadCenter.speeds() }.getOrDefault(emptyMap())
            }
            _downloads.value = tasks
            _downloadSpeeds.value = speeds
        }
    }

    fun pauseDownload(id: Long) {
        downloadCenter.pause(id)
        refreshDownloads()
    }

    fun resumeDownload(id: Long) {
        downloadCenter.resume(id)
        refreshDownloads()
    }

    fun setLocalColumns(count: Int) {
        settings.localColumns = count
        _settings.update { it.copy(localColumns = count) }
    }

    fun setOnlySearchGal(on: Boolean) {
        settings.onlySearchGal = on
        _settings.update { it.copy(onlySearchGal = on) }
    }

    fun setLoadPriority(value: String) {
        val normalized = when (value) {
            "nextmoe", "vndb" -> value
            else -> "mix"
        }
        settings.loadPriority = normalized
        repo.loadPriority = normalized
        _settings.update { it.copy(loadPriority = normalized) }
        reloadWorks()
    }

    fun setOpenInApp(on: Boolean) {
        settings.openInApp = on
        _settings.update { it.copy(openInApp = on) }
    }

    fun setAutoCheckUpdate(on: Boolean) {
        settings.autoCheckUpdate = on
        _settings.update { it.copy(autoCheckUpdate = on) }
    }

    fun setPanParse(on: Boolean) {
        settings.panParse = on
        _settings.update { it.copy(panParse = on) }
    }

    fun setMultiThreadDownload(on: Boolean) {
        settings.multiThreadDownload = on
        _settings.update { it.copy(multiThreadDownload = on) }
    }

    /** 分片并发数：2–16，默认 8。 */
    fun setDownloadSegments(count: Int) {
        val v = count.coerceIn(2, 16)
        settings.downloadSegments = v
        _settings.update { it.copy(downloadSegments = v) }
    }

    /** 大文件仅 Wi-Fi 提示开关。 */
    fun setWifiGuard(on: Boolean) {
        settings.wifiGuard = on
        _settings.update { it.copy(wifiGuard = on) }
    }

    fun setPanApiBase(value: String) {
        settings.panApiBase = value
        _settings.update { it.copy(panApiBase = value) }
    }

    fun setPanApiKey(value: String) {
        settings.panApiKey = value
        _settings.update { it.copy(panApiKey = value) }
    }

    /** 网盘解析：在 IO 线程跑，返回直链列表或失败原因。 */
    suspend fun resolvePan(url: String): top.youzix.gal.data.PanResult = withContext(Dispatchers.IO) {
        top.youzix.gal.data.PanResolver.resolve(url)
    }

    fun setDownloadRetry(enabled: Boolean) {
        settings.downloadRetry = enabled
        _settings.update { it.copy(downloadRetry = enabled) }
    }

    fun setDownloadRetryCount(count: Int) {
        settings.downloadRetryCount = count
        _settings.update { it.copy(downloadRetryCount = count.coerceIn(1, 5)) }
    }

    fun enqueueDownload(title: String, url: String, referer: String = "", cookie: String = ""): Boolean {
        val ok = downloadCenter.enqueue(title, url, referer, settings.multiThreadDownload, settings.downloadSegments, cookie).isSuccess
        refreshDownloads()
        return ok
    }

    /** 局域网推送：把当前详情的作品和资源线路推给 PushServer，等线路查齐（最多 15 秒）再推。 */
    private suspend fun pushInternal(): Boolean {
        val cur0 = _detail.value
        if (cur0.resources.isEmpty() && !cur0.resourcesLoading && cur0.detail != null) ensureResources()
        for (i in 0 until 30) {
            if (_detail.value.resources.isNotEmpty()) break
            kotlinx.coroutines.delay(500)
        }
        val cur = _detail.value
        val summary = cur.detail?.summary ?: return false
        val resources = cur.resources.flatMap { src ->
            src.items.map { item ->
                top.youzix.gal.data.PushServer.PushedResource(src.platform, item.name, item.url)
            }
        }
        val rating = summary.bestRating?.let { "%.1f/10".format(it.normalized10) }
        top.youzix.gal.data.PushServer.push(
            top.youzix.gal.data.PushServer.PushedWork(
                id = summary.id,
                title = summary.titleZh ?: summary.title,
                company = summary.company,
                releaseDate = summary.releaseDate,
                cover = summary.coverUrl,
                rating = rating,
                resources = resources,
                pushedAt = System.currentTimeMillis(),
            ),
        )
        return true
    }

    fun pushCurrentDetail(onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(pushInternal()) }
    }

    /** 把当前作品推给指定设备：它的浏览器下一次轮询会自动跳到这部作品。 */
    fun pushToDevice(did: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = pushInternal()
            if (ok) {
                val summary = _detail.value.detail?.summary
                if (summary != null) top.youzix.gal.data.PushServer.pushTo(did, summary.id)
            }
            onDone(ok)
        }
    }

    /** 当前下载保存目录（可自定义；不可写时 DownloadCenter 会自动回退应用私有目录）。 */
    fun downloadDirPath(): String {
        val custom = settingsState.value.downloadDir
        return if (custom.isBlank()) top.youzix.gal.data.DownloadCenter.DEFAULT_DIR else custom
    }

    fun setDownloadDir(path: String) {
        val trimmed = path.trim().ifBlank { top.youzix.gal.data.DownloadCenter.DEFAULT_DIR }
        settings.downloadDir = trimmed
        _settings.update { it.copy(downloadDir = trimmed) }
        // 已下载的文件路径存在任务记录里，不受影响；新任务立刻用新目录。
        downloadCenter.resetDir()
    }

    /** 打开推送弹窗时把局域网服务拉起来：现在推送只在点设备时发生，不能再依赖 push() 里顺带启动。 */
    fun pushEnsureStarted() {
        runCatching { top.youzix.gal.data.PushServer.ensureStarted() }
    }

    fun pushCount(): Int = top.youzix.gal.data.PushServer.count()

    fun pushAddresses(): List<String> = top.youzix.gal.data.PushServer.addresses()

    fun pushDevices(): List<top.youzix.gal.data.PushServer.DeviceInfo> = top.youzix.gal.data.PushServer.devices()

    fun pushStop() = top.youzix.gal.data.PushServer.stop()

    /** 打开已下载文件；返回错误文案，成功返回 null。 */
    fun openDownloaded(context: android.content.Context, id: Long): String? {
        val intent = downloadCenter.openIntent(id) ?: return "找不到已下载的文件，可能已被移动或删除"
        return runCatching { context.startActivity(intent) }.exceptionOrNull()?.let {
            "没有能打开这个文件的应用（${it.javaClass.simpleName}），可以先装一个文件管理器或对应格式的阅读器"
        }
    }

    fun removeDownload(id: Long) {
        downloadCenter.remove(id)
        refreshDownloads()
    }

    fun clearFinishedDownloads() {
        downloadCenter.clearFinished()
        refreshDownloads()
    }

    // ---------------- 本机应用检测 ----------------

    fun refreshInstalled(force: Boolean = true) {
        viewModelScope.launch {
            _profile.update { it.copy(scanning = true) }
            val (apps, works, granted) = withContext(Dispatchers.IO) {
                val list = runCatching { installedApps.installed(force) }.getOrDefault(emptyList())
                val titles = runCatching { repo.workTitles() }.getOrDefault(emptyMap())
                val matches = titles.mapNotNull { (id, title) ->
                    val app = list
                        .map { candidate ->
                            candidate.copy(
                                score = top.youzix.gal.data.InstalledApps.similarity(
                                    top.youzix.gal.data.InstalledApps.normalize(title),
                                    top.youzix.gal.data.InstalledApps.normalize(candidate.label),
                                ),
                            )
                        }
                        .filter { it.score >= 0.6 }
                        .maxByOrNull { it.score }
                    app?.let { InstalledWork(id, title, it) }
                }
                Triple(list, matches, runCatching { installedApps.hasFullList() }.getOrDefault(false))
            }
            _home.update { it.copy(installed = apps, installedWorks = works) }
            _profile.update { it.copy(installed = apps, scanning = false, appListGranted = granted) }
        }
    }

    /** 已匹配到的作品标题，权限页用来确认检测是否生效。 */
    fun installedWorkTitles(): String = _home.value.installedWorks.joinToString("、") { it.title }

    /** 检查 GitHub Release 最新版本；silent 用于启动时自动检查（没更新就不弹）。 */
    fun checkUpdate(silent: Boolean = false) {
        if (_update.value.checking) return
        _update.value = UpdateState(checking = true, show = !silent)
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { updateChecker.latest() } }
                .onSuccess { info ->
                    // 只有远端版本号严格大于本地才提示更新（1.1.10 不该盖过 1.1.12）。
                    val newer = info.version.isNotBlank() &&
                        top.youzix.gal.data.UpdateChecker.isNewer(info.version, currentVersion())
                    val skipped = info.tag.isNotBlank() && info.tag == settings.skippedUpdateVersion
                    _update.value = UpdateState(
                        info = info,
                        // 手动检查无论如何都要给反馈；自动检查只在新版本、且没被跳过时弹。
                        show = if (silent) newer && !skipped else true,
                        hasUpdate = newer,
                        skipped = skipped,
                    )
                }
                .onFailure { t ->
                    _update.value = UpdateState(
                        error = t.message ?: t.javaClass.simpleName,
                        show = !silent,
                    )
                }
        }
    }

    fun dismissUpdate() {
        _update.value = UpdateState()
    }

    /** 跳过当前这个版本：记下 tag，之后的自动检查不再为它弹窗，手动检查仍可看到。 */
    fun skipUpdateVersion() {
        val tag = _update.value.info?.tag.orEmpty()
        if (tag.isNotBlank()) settings.skippedUpdateVersion = tag
        _update.value = UpdateState()
    }

    /**
     * 应用内流式下载安装包：带进度，下完自动拉起系统安装器。
     * 下载到应用自己的外部目录（filesDir/update），不需要存储权限，卸载时一起清掉。
     */
    fun downloadUpdate(context: android.content.Context) {
        val info = _update.value.info ?: return
        if (_update.value.downloading) return
        val url = info.apkUrl ?: info.pageUrl
        _update.update {
            it.copy(downloading = true, progress = 0, downloadedBytes = 0L, totalBytes = 0L, error = null, installing = false)
        }
        viewModelScope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { streamDownload(context, url, info.version) } }
            result.onSuccess { path ->
                _update.update { it.copy(downloading = false, downloaded = true, progress = 100, savedPath = path) }
                runCatching { installApk(context, path) }
                    .onSuccess { _update.update { it.copy(installing = true) } }
                    .onFailure { t ->
                        _update.update {
                            it.copy(error = "已下载到 " + path + "，但没有权限拉起安装器：" + (t.message ?: "未知错误"))
                        }
                    }
            }.onFailure { t ->
                _update.update {
                    it.copy(downloading = false, progress = -1, error = t.message ?: t.javaClass.simpleName)
                }
            }
        }
    }

    /** 流式下载并回传进度，返回本地安装包路径。 */
    private fun streamDownload(context: android.content.Context, url: String, version: String): String {
        val dir = java.io.File(context.getExternalFilesDir(null) ?: context.filesDir, "update").apply { mkdirs() }
        val target = java.io.File(dir, "GalNook-" + version.ifBlank { "latest" } + ".apk")
        var current = url
        var redirects = 0
        while (true) {
            val conn = (java.net.URL(current).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", top.youzix.gal.core.Http.UA)
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank() || redirects++ > 5) error("下载跳转异常（HTTP $code）")
                current = if (location.startsWith("http")) location else java.net.URL(java.net.URL(current), location).toString()
                continue
            }
            if (code !in 200..299) {
                conn.disconnect()
                error("下载失败（HTTP $code）")
            }
            val total = conn.contentLengthLong.coerceAtLeast(0L)
            _update.update { it.copy(totalBytes = total) }
            var read = 0L
            conn.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count <= 0) break
                        output.write(buffer, 0, count)
                        read += count
                        val percent = if (total > 0) ((read * 100) / total).toInt() else -1
                        _update.update { it.copy(downloadedBytes = read, progress = percent) }
                    }
                }
            }
            conn.disconnect()
            if (target.length() < 1024) error("安装包下载不完整")
            return target.absolutePath
        }
    }

    /** 用 FileProvider 把下载好的安装包交给系统安装器。 */
    fun installApk(context: android.content.Context, path: String) {
        val file = java.io.File(path)
        val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
    }

    fun loadTagWorks(tagId: String, tagName: String) {
        if (_tagWorks.value.tagId == tagId && _tagWorks.value.works.isNotEmpty()) return
        _tagWorks.value = TagWorksState(tagId = tagId, tagName = tagName, loading = true)
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { repo.worksByTag(tagId) } }
                .onSuccess { list -> _tagWorks.value = TagWorksState(tagId, tagName, works = list) }
                .onFailure { t ->
                    _tagWorks.value = TagWorksState(
                        tagId = tagId,
                        tagName = tagName,
                        error = t.message ?: t.javaClass.simpleName,
                    )
                }
        }
    }

    fun clearImportMessage() {
        _detail.update { it.copy(routeImportMessage = null) }
    }

    fun confirmInstalled(packageName: String, workTitle: String) {
        installedApps.confirm(packageName, workTitle)
        _detail.update { it.copy(installedPrompt = false) }
    }

    fun dismissInstalled(packageName: String) {
        installedApps.dismiss(packageName)
        // 选「不是」之后立刻重算，本机已安装列表里不再出现这个作品。
        refreshInstalled(force = true)
        _detail.update { it.copy(installedPrompt = false) }
    }

    fun openInstalled(packageName: String): Boolean = installedApps.launch(packageName)

    /** 与作品名相似度 >= 0.6 的本机应用。 */
    fun matchInstalled(title: String): top.youzix.gal.data.InstalledGame? =
        _home.value.installed
            .map { app ->
                app.copy(
                    score = top.youzix.gal.data.InstalledApps.similarity(
                        top.youzix.gal.data.InstalledApps.normalize(title),
                        top.youzix.gal.data.InstalledApps.normalize(app.label),
                    ),
                )
            }
            .filter { it.score >= 0.6 }
            .maxByOrNull { it.score }

    // ---------------- 攻略预览 / 按角色导入 ----------------

    fun previewWalkthrough(wt: top.youzix.gal.core.WalkthroughSummary, characterKey: String? = null) {
        if (_detail.value.previewLoading) return
        _detail.update { it.copy(previewLoading = true, previewWalkthrough = wt, previewCharacter = characterKey) }
        viewModelScope.launch {
            val chart = withContext(Dispatchers.IO) {
                runCatching { repo.walkthroughChart(wt.id) }.getOrNull()
            }
            _detail.update { it.copy(previewLoading = false, preview = chart) }
        }
    }

    fun closePreview() {
        _detail.update { it.copy(preview = null, previewWalkthrough = null, previewCharacter = null) }
    }

    /** 只导入选中的角色线路；keys 为空表示全部导入。 */
    fun importSelected(workId: String, wt: top.youzix.gal.core.WalkthroughSummary, keys: Set<String>) {
        if (_detail.value.routeImporting) return
        _detail.update { it.copy(routeImporting = true, routeImportMessage = null) }
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val chart = repo.walkthroughChart(wt.id)
                    repo.importWalkthrough(workId, chart, keys)
                }
            }.onSuccess { routes ->
                _detail.update {
                    it.copy(
                        routeImporting = false,
                        preview = null,
                        previewWalkthrough = null,
                        routeImportMessage = "已导入 ${routes.size} 条路线，可在「攻略」里查看",
                    )
                }
                if (_routes.value.workId == workId) {
                    _routes.update { it.copy(routes = repo.routes(workId), importing = false) }
                }
            }.onFailure { t ->
                _detail.update { it.copy(routeImporting = false, error = AppError.from(t)) }
            }
        }
    }

    fun setHideStatusBar(enabled: Boolean) {
        settings.hideStatusBar = enabled
        _settings.update { it.copy(hideStatusBar = enabled) }
    }

    fun setNsfw(enabled: Boolean) {
        settings.nsfw = enabled
        repo.nsfw = enabled
        _settings.update { it.copy(nsfw = enabled) }
        _profile.update { it.copy(nsfw = enabled) }
        // 开关 R18 后列表口径变了，必须重新拉一次，否则用户看到的还是旧过滤结果。
        _works.update { it.copy(initialized = false) }
        reloadWorks()
        repo.clearListCache()
        refreshHome()
        // 即关即开：详情缓存里存的是旧口径（含/不含 R18），清掉并重拉当前详情，
        // 否则要杀掉应用重进才会变。
        val currentId = _detail.value.detail?.summary?.id
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { repo.clearDetailCache() } }
            if (currentId != null) openDetail(currentId)
        }
    }

    /** 保存 Supabase 连接设置并立即重建客户端（旧登录态加密保存不受影响）。 */
    fun updateSupabaseConnection(endpoint: String, proxyHost: String, proxyPort: Int) {
        settings.supabaseEndpoint = endpoint
        settings.supabaseProxyHost = proxyHost
        settings.supabaseProxyPort = proxyPort
        _settings.update {
            it.copy(
                supabaseEndpoint = settings.supabaseEndpoint,
                supabaseProxyHost = settings.supabaseProxyHost,
                supabaseProxyPort = settings.supabaseProxyPort,
            )
        }
        top.youzix.gal.data.SupabaseAuth.resetLine()
        top.youzix.gal.data.SupabaseAuth.rebuild()
    }

    fun setApiBaseUrl(url: String) {
        settings.apiBaseUrl = url
        _settings.update { it.copy(apiBaseUrl = url) }
    }

    /** 保存头像路径（相册选完已经复制到 filesDir）。 */
    fun setAvatar(path: String?) {
        settings.avatarPath = path
        _settings.update { it.copy(avatarPath = path) }
        _profile.update { it.copy(avatarPath = path) }
        // 登录状态：头像文件上传 Supabase Storage，公开地址写进 user_metadata.avatar_url。
        val f = path?.let { java.io.File(it) }
        if (top.youzix.gal.data.SupabaseAuth.isSignedIn() && f != null && f.exists()) {
            viewModelScope.launch {
                try {
                    val url = top.youzix.gal.data.SupabaseAuth.uploadAvatar(f)
                    top.youzix.gal.data.SupabaseAuth.setCloudAvatarUrl(url)
                    _profile.update { it.copy(cloudAvatarUrl = url) }
                    android.widget.Toast.makeText(
                        top.youzix.gal.data.SupabaseAuth.appContext(), "头像已同步到云端",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                } catch (e: Throwable) {
                    android.widget.Toast.makeText(
                        top.youzix.gal.data.SupabaseAuth.appContext(),
                        "头像云同步失败：${e.message}",
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    fun setApiBase(url: String) {
        settings.apiBase = url
        repo.setApiBase(url)
        _settings.update { it.copy(apiBase = url.trim()) }
        refreshHome()
    }

    fun addApiCandidate(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.isBlank() || !clean.startsWith("http")) return
        val next = (_settings.value.apiCandidates + clean).distinct()
        _settings.update { it.copy(apiCandidates = next) }
    }

    fun removeApiCandidate(url: String) {
        _settings.update {
            it.copy(
                apiCandidates = it.apiCandidates.filterNot { c -> c == url },
                speedResults = it.speedResults - url,
            )
        }
    }

    /** 逐条测速：请求 works?limit=1，记录耗时（毫秒），失败的记 -1。 */
    fun testApiCandidates() {
        val candidates = _settings.value.apiCandidates
        if (candidates.isEmpty()) return
        _settings.update { it.copy(speedTesting = true, speedResults = emptyMap()) }
        viewModelScope.launch {
            val results = mutableMapOf<String, Long>()
            withContext(Dispatchers.IO) {
                candidates.forEach { base ->
                    val start = System.currentTimeMillis()
                    results[base] = runCatching {
                        Http.get("$base/v2/catalog/works?limit=1", timeoutMs = 12_000)
                        System.currentTimeMillis() - start
                    }.getOrDefault(-1L)
                }
            }
            _settings.update { it.copy(speedTesting = false, speedResults = results) }
        }
    }

    fun setSearchGalBaseUrl(url: String) {
        settings.searchGalBaseUrl = url
        repo.searchGalBaseUrl = url.trim().ifBlank { top.youzix.gal.data.SearchGalClient.DEFAULT_BASE }
        _settings.update { it.copy(searchGalBaseUrl = settings.searchGalBaseUrl) }
    }

    fun setYmgalCredentials(id: String, secret: String) {
        settings.ymgalClientId = id
        settings.ymgalClientSecret = secret
        _settings.update { it.copy(ymgalClientId = id, ymgalClientSecret = secret) }
    }

    /**
     * 解析本地库导入文件（JSON 数组，字段兼容 PotatoVN 导出）并写入。
     * 只接受能确定 id 与标题的行，其余跳过，避免造出半条脏数据。
     */
    fun importJson(text: String): Int {
        val parsed = runCatching {
            val arr = org.json.JSONArray(text)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id").ifBlank { o.optString("workId") }
                if (id.isBlank()) return@mapNotNull null
                val title = o.optString("title").ifBlank { o.optString("name") }
                WorkSummary(
                    id = id,
                    title = title.ifBlank { id },
                    titleZh = o.optString("titleZh").ifBlank { null },
                    company = o.optString("company").ifBlank { null },
                    releaseDate = o.optString("releaseDate").ifBlank { null },
                    coverUrl = o.optString("coverUrl").ifBlank { null },
                    ratings = emptyList(),
                    source = Source.LOCAL,
                )
            }
        }.getOrElse { emptyList() }
        return if (parsed.isEmpty()) 0 else repo.importWorks(parsed)
    }

    class Factory(
        private val repo: GalRepository,
        private val settings: SettingsStore,
        private val installedApps: top.youzix.gal.data.InstalledApps,
        private val downloadCenter: top.youzix.gal.data.DownloadCenter,
        private val localCache: top.youzix.gal.data.LocalCache,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            GalViewModel(repo, settings, installedApps, downloadCenter, localCache) as T
    }
}
