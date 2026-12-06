package top.youzix.gal.ui.screens.routes

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import top.youzix.gal.core.Route
import top.youzix.gal.core.RouteNode
import top.youzix.gal.service.RouteOverlayService
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalChip
import top.youzix.gal.ui.components.GalEmptyState
import top.youzix.gal.ui.components.GalErrorDialog
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.components.GalLoadingBox
import top.youzix.gal.ui.components.GalPageScaffold
import top.youzix.gal.ui.icons.GalIcons
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val NodeKinds = listOf(
    "ending" to "结局",
    "choice" to "选项",
    "note" to "注意",
)

private fun nodeKindLabel(kind: String): String = when (kind) {
    "ending" -> "结局"
    "choice" -> "选项"
    else -> "注意"
}

/**
 * Walkthrough page: imported routes for one work (when [workId] != null) or every imported route.
 * Long-press a route chip/card to delete it; the floating overlay is started from the top bar.
 */
@Composable
fun RoutesScreen(
    vm: GalViewModel,
    workId: String?,
    onBack: (() -> Unit)?,
    onOpenWork: (String) -> Unit,
) {
    val state by vm.routes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var localWork by remember { mutableStateOf(workId) }
    var showAdd by remember { mutableStateOf(false) }
    var showOverlayTip by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Route?>(null) }
    var selectedRoute by remember { mutableStateOf<Route?>(null) }

    LaunchedEffect(workId) {
        localWork = workId
        if (workId != null) {
            if (state.workId != workId) vm.openRoutes(workId)
        } else {
            vm.loadAllRoutes()
        }
    }
    LaunchedEffect(state.selectedRoute) { selectedRoute = state.selectedRoute }

    val workTitle = state.workTitle
    val visibleNodes = state.nodes
        .filter { it.label.isNotBlank() && it.label != "null" }
        .sortedBy { it.orderIndex }

    GalPageScaffold(
        title = "攻略",
        subtitle = if (localWork != null && workTitle.isNotBlank()) workTitle else "",
        onBack = onBack,
        actions = {
            if (localWork != null && selectedRoute != null) {
                IconButton(
                    onClick = {
                        val route = selectedRoute ?: return@IconButton
                        if (Settings.canDrawOverlays(context)) {
                            val body = buildString {
                                appendLine(route.title)
                                appendLine()
                                visibleNodes.forEachIndexed { index, node ->
                                    appendLine("#${index + 1} ${node.label}")
                                    if (node.condition.isNotBlank() && node.condition != "null") {
                                        appendLine("   条件：${node.condition}")
                                    }
                                }
                            }
                            runCatching {
                                context.startForegroundService(
                                    Intent(context, RouteOverlayService::class.java)
                                        .putExtra(RouteOverlayService.EXTRA_TITLE, workTitle.ifBlank { "攻略" })
                                        .putExtra(RouteOverlayService.EXTRA_BODY, body),
                                )
                            }
                        } else {
                            showOverlayTip = true
                        }
                    },
                ) {
                    GalIcon(GalIcons.layers, contentDescription = "悬浮查看")
                }
            }
            IconButton(
                enabled = selectedRoute?.walkthroughId != null && !state.importing,
                onClick = { selectedRoute?.let { vm.reimportRoute(it) } },
            ) {
                GalIcon(GalIcons.refresh, contentDescription = "重新导入这条攻略")
            }
            IconButton(
                enabled = localWork != null && selectedRoute != null,
                onClick = { showAdd = true },
            ) {
                GalIcon(GalIcons.add, contentDescription = "新增节点")
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> GalLoadingBox(Modifier.fillMaxSize())
                localWork == null -> AllRoutesList(
                    vm = vm,
                    routes = state.allRoutes,
                    onOpen = { work ->
                        localWork = work
                        vm.openRoutes(work)
                    },
                    onLongPress = { pendingDelete = it },
                )
                state.routes.isEmpty() -> EmptyRouteState(
                    vm = vm,
                    localWork = localWork!!,
                    r18Only = state.walkthroughR18Only,
                    walkthroughError = state.walkthroughError,
                )
                else -> Column(Modifier.fillMaxSize()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(state.routes, key = { it.id }) { route ->
                            RouteChip(
                                route = route,
                                selected = selectedRoute?.id == route.id,
                                onClick = {
                                    vm.selectRoute(route)
                                    selectedRoute = route
                                },
                                onLongClick = { pendingDelete = route },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(visibleNodes, key = { it.id }) { node ->
                            NodeCard(node = node, onDelete = { vm.deleteNode(node) })
                        }
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(onClick = { showAdd = true }, onLongClick = {}),
                                cornerRadius = 16.dp,
                                colors = CardDefaults.defaultColors(
                                    color = MiuixTheme.colorScheme.surfaceContainer,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    GalIcon(GalIcons.add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "添加结局 / 选项 / 注意事项",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ---- Dialogs -------------------------------------------------------
    state.error?.let { error ->
        GalErrorDialog(
            error = error,
            onDismiss = { localWork?.let(vm::openRoutes) },
        )
    }
    if (showOverlayTip) {
        OverlayDialog(
            show = true,
            title = "需要悬浮窗权限",
            summary = "开启后，攻略会以系统悬浮窗显示：退到桌面、切进游戏之后仍然存在，拖动移动、长按任意一角缩放。\n在系统设置里找到「显示在其他应用上层」，允许 GalNook 即可。",
            onDismissRequest = { showOverlayTip = false },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(text = "取消", onClick = { showOverlayTip = false })
                Button(onClick = {
                    showOverlayTip = false
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                                .setData(android.net.Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }) { Text("去授权") }
            }
        }
    }
    pendingDelete?.let { route ->
        OverlayDialog(
            show = true,
            title = "删除这条攻略？",
            summary = "「${route.title}」以及它的全部节点会被一起删除，无法恢复。",
            onDismissRequest = { pendingDelete = null },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(text = "取消", onClick = { pendingDelete = null })
                Button(onClick = {
                    if (localWork == null) {
                        vm.deleteRoute(route)
                        vm.loadAllRoutes()
                    } else {
                        vm.deleteRoute(route)
                    }
                    pendingDelete = null
                }) { Text("删除") }
            }
        }
    }
    if (showAdd) {
        AddNodeDialog(
            onDismiss = { showAdd = false },
            onSave = { label, kind, condition, notes ->
                vm.addNode(label, kind, condition, notes)
                showAdd = false
            },
        )
    }
}

@Composable
private fun AllRoutesList(
    vm: GalViewModel,
    routes: List<Pair<Route, String>>,
    onOpen: (String) -> Unit,
    onLongPress: (Route) -> Unit,
) {
    if (routes.isEmpty()) {
        GalEmptyState(
            modifier = Modifier.fillMaxSize(),
            title = "还没有攻略",
            description = "在作品详情页的「攻略」里导入一份 walkthrough，导入成功后就会出现在这里。",
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(routes, key = { it.first.id }) { (route, workTitle) ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { onOpen(route.workId) },
                        onLongClick = { onLongPress(route) },
                    ),
                cornerRadius = 16.dp,
                colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
            ) {
                Text(
                    text = workTitle,
                    style = MiuixTheme.textStyles.title4,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(text = route.title, style = MiuixTheme.textStyles.footnote1)
                Text(
                    text = "来源 ${route.source} · ${route.characterName.ifBlank { "未标注角色" }}",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun EmptyRouteState(
    vm: GalViewModel,
    localWork: String,
    r18Only: Boolean,
    walkthroughError: String?,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        GalIcon(
            GalIcons.routes,
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(12.dp))
        Text("这部作品还没有路线", style = MiuixTheme.textStyles.title4)
        Spacer(Modifier.height(6.dp))
        val description = when {
            r18Only -> "NextMoe 有这部作品的攻略，但它属于 R18 内容，已按当前设置过滤。需要的话去「内容」设置里打开 R18 显示后再进来。"
            walkthroughError != null -> "请求 NextMoe 攻略接口失败：$walkthroughError。这不是「没有攻略」，是没取到，可以重试。"
            else -> "NextMoe 接口正常返回，但这部作品确实没有收录 walkthrough。可以自己建一条空路线，再往里加结局与条件。"
        }
        Text(
            text = description,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        if (walkthroughError != null) {
            Spacer(Modifier.height(12.dp))
            Button(onClick = { vm.openRoutes(localWork) }) { Text("重试") }
        }
    }
}

@Composable
private fun RouteChip(
    route: Route,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val label = route.title + if (route.source == "nextmoe") " · NM" else ""
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) MiuixTheme.colorScheme.secondaryContainer
                else MiuixTheme.colorScheme.surfaceContainerHigh,
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            maxLines = 1,
            color = if (selected) MiuixTheme.colorScheme.onSecondaryContainer
            else MiuixTheme.colorScheme.onSurfaceContainerHigh,
        )
    }
}

@Composable
private fun NodeCard(node: RouteNode, onDelete: () -> Unit) {
    if (node.kind == "segment") {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .width(3.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MiuixTheme.colorScheme.primary),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = node.label,
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDelete) {
                    GalIcon(GalIcons.delete, contentDescription = "删除", modifier = Modifier.size(16.dp))
                }
            }
            if (node.condition.isNotBlank() && node.condition != "null") {
                Text(
                    text = "条件：${node.condition}",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(start = 11.dp, top = 2.dp),
                )
            }
        }
        return
    }
    val color = when (node.kind) {
        "ending" -> MiuixTheme.colorScheme.primaryContainer
        "choice" -> MiuixTheme.colorScheme.secondaryContainer
        else -> MiuixTheme.colorScheme.surfaceContainerHigh
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        colors = CardDefaults.defaultColors(color = color),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (node.kind == "ending") "END" else "#${node.orderIndex + 1}",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = node.label,
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = nodeKindLabel(node.kind),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            IconButton(onClick = onDelete) {
                GalIcon(GalIcons.delete, contentDescription = "删除", modifier = Modifier.size(18.dp))
            }
        }
        if (node.condition.isNotBlank() && node.condition != "null") {
            Text(text = "条件：${node.condition}", style = MiuixTheme.textStyles.footnote2)
        }
        if (node.alternatives.isNotEmpty()) {
            Text(
                text = "其它选项：" + node.alternatives.joinToString(" / "),
                style = MiuixTheme.textStyles.footnote2,
            )
        }
        if (node.notes.isNotBlank() && node.notes != "null") {
            Text(text = "备注：${node.notes}", style = MiuixTheme.textStyles.footnote2)
        }
    }
}

@Composable
private fun AddNodeDialog(
    onDismiss: () -> Unit,
    onSave: (label: String, kind: String, condition: String, notes: String) -> Unit,
) {
    val labelState = rememberTextFieldState()
    val conditionState = rememberTextFieldState()
    val notesState = rememberTextFieldState()
    var kind by remember { mutableStateOf("ending") }
    OverlayDialog(
        show = true,
        title = "新增路线节点",
        onDismissRequest = onDismiss,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            TextField(
                state = labelState,
                label = "节点名称（如 结局 A）",
                useLabelAsPlaceholder = true,
                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NodeKinds.forEach { (value, text) ->
                    GalChip(text = text, selected = kind == value, onClick = { kind = value })
                }
            }
            Spacer(Modifier.height(8.dp))
            TextField(
                state = conditionState,
                label = "达成条件",
                useLabelAsPlaceholder = true,
                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
            )
            Spacer(Modifier.height(8.dp))
            TextField(
                state = notesState,
                label = "注意事项 / 推荐顺序",
                useLabelAsPlaceholder = true,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(text = "取消", onClick = onDismiss)
            Button(
                enabled = labelState.text.isNotBlank(),
                onClick = {
                    onSave(
                        labelState.text.toString(),
                        kind,
                        conditionState.text.toString(),
                        notesState.text.toString(),
                    )
                },
            ) { Text("保存") }
        }
    }
}
