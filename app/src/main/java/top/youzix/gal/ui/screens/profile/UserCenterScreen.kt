package top.youzix.gal.ui.screens.profile

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import top.youzix.gal.data.CloudFiles
import top.youzix.gal.data.SupabaseAuth
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalEmptyState
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.components.GalPageScaffold
import top.youzix.gal.ui.icons.GalIcons
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------------------
// User center
// ---------------------------------------------------------------------------

@Composable
fun UserCenterScreen(
    vm: GalViewModel,
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenUpload: () -> Unit,
    onOpenDownload: () -> Unit,
) {
    val profile by vm.profile.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var signingOut by remember { mutableStateOf(false) }
    val name = SupabaseAuth.displayName() ?: profile.userName
    val email = SupabaseAuth.email() ?: "云账号"
    val avatarUrl = SupabaseAuth.avatarUrl()

    GalPageScaffold(title = "用户中心", onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.primaryContainer),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = avatarUrl,
                                contentDescription = "头像",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        } else {
                            Text(
                                text = name.take(1).ifBlank { "本" },
                                style = MiuixTheme.textStyles.title2,
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = name,
                            style = MiuixTheme.textStyles.title4,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = email,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (signingOut) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), size = 18.dp)
                    } else {
                        IconButton(
                            onClick = {
                                signingOut = true
                                scope.launch {
                                    runCatching { SupabaseAuth.signOut() }
                                    runCatching { SupabaseAuth.clearLocalSession() }
                                    Toast.makeText(context, "已退出登录", Toast.LENGTH_SHORT).show()
                                    vm.refreshProfile()
                                    signingOut = false
                                    onSignedOut()
                                }
                            },
                        ) {
                            GalIcon(GalIcons.back, contentDescription = "退出登录")
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                insideMargin = PaddingValues(vertical = 4.dp),
                colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
            ) {
                HubEntry(icon = GalIcons.folder, title = "我的资源", subtitle = "查看、分享、下载与删除你上传的云端资源", onClick = onOpenFiles)
                HorizontalDivider()
                HubEntry(icon = GalIcons.upload, title = "上传资源", subtitle = "选一个文件传进你的云端空间", onClick = onOpenUpload)
                HorizontalDivider()
                HubEntry(icon = GalIcons.download, title = "资源下载", subtitle = "输入别人给的口令，直接兑换下载", onClick = onOpenDownload)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "资源不在任何公共界面出现，只通过口令（24 小时）或复制内容（7 天）分享给别人。",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun HubEntry(
    icon: top.yukonga.miuix.kmp.symbol.VariableSymbol,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GalIcon(icon, contentDescription = null, tint = MiuixTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MiuixTheme.textStyles.body2)
            Text(
                text = subtitle,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// My files
// ---------------------------------------------------------------------------

@Composable
fun MyFilesScreen(vm: GalViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var files by remember { mutableStateOf(emptyList<CloudFiles.CloudFile>()) }
    var loading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var menuFor by remember { mutableStateOf<CloudFiles.CloudFile?>(null) }
    var shareTarget by remember { mutableStateOf<CloudFiles.CloudFile?>(null) }
    var shareResult by remember { mutableStateOf<Pair<String, String>?>(null) }
    var shareKind by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<CloudFiles.CloudFile?>(null) }
    var renameTarget by remember { mutableStateOf<CloudFiles.CloudFile?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun refresh() {
        scope.launch {
            loading = true
            runCatching { CloudFiles.list() }
                .onSuccess { files = it; errorText = null }
                .onFailure { errorText = it.message ?: "云文件请求失败" }
            loading = false
        }
    }
    LaunchedEffect(Unit) { refresh() }

    GalPageScaffold(title = "我的资源", onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            when {
                loading -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                files.isEmpty() -> Text(
                    text = "还没有资源。去「上传资源」把文件传进你的云端空间。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
                else -> files.forEach { file ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { menuFor = file }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GalIcon(GalIcons.file, contentDescription = null, tint = MiuixTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = file.name,
                                style = MiuixTheme.textStyles.body2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${formatSize(file.size)} · ${formatDate(file.createdAt)}",
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        IconButton(onClick = { menuFor = file }) {
                            GalIcon(GalIcons.more, contentDescription = "更多操作")
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    menuFor?.let { file ->
        OverlayDialog(
            show = true,
            title = file.name,
            onDismissRequest = { menuFor = null },
        ) {
            Column {
                ActionRow("重命名") {
                    menuFor = null
                    renameTarget = file
                }
                ActionRow("分享") {
                    menuFor = null
                    shareTarget = file
                    shareResult = null
                    shareKind = ""
                }
                ActionRow("下载") {
                    menuFor = null
                    scope.launch {
                        runCatching { CloudFiles.ownerDownload(file.id) }
                            .onSuccess { (name, url) ->
                                val ok = vm.enqueueDownload(name, url)
                                Toast.makeText(
                                    context,
                                    if (ok) "已加入下载管理" else "加入下载管理失败，稍后再试",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                            .onFailure { errorText = it.message ?: "下载失败" }
                    }
                }
                ActionRow("删除") {
                    menuFor = null
                    deleteTarget = file
                }
            }
        }
    }

    shareTarget?.let { file ->
        OverlayDialog(
            show = true,
            title = "分享「${file.name}」",
            onDismissRequest = { shareTarget = null; shareResult = null },
        ) {
            Column {
                val result = shareResult
                if (result == null) {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                runCatching { CloudFiles.share(file.id, "code") }
                                    .onSuccess { info ->
                                        shareKind = "口令"
                                        shareResult = "口令（24 小时内有效）" to info.token
                                    }
                                    .onFailure { errorText = it.message ?: "分享失败" }
                            }
                        },
                    ) { Text("口令分享（24 小时有效）") }
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        modifier = Modifier.fillMaxWidth(),
                        text = "复制内容分享（7 天有效）",
                        onClick = {
                            scope.launch {
                                runCatching { CloudFiles.share(file.id, "link") }
                                    .onSuccess { info ->
                                        copyToClipboard(context, "GalNook 分享", CloudFiles.shareText(file.name, info.token))
                                        Toast.makeText(context, "分享内容已复制，发给朋友即可", Toast.LENGTH_SHORT).show()
                                        shareTarget = null
                                    }
                                    .onFailure { errorText = it.message ?: "分享失败" }
                            }
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "口令：对方登录后进用户中心输入口令即可下载。\n复制内容：对方复制后打开 GalNook 会弹窗询问是否下载，无需登录。",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                } else {
                    Text(text = result.first, style = MiuixTheme.textStyles.footnote1)
                    Text(
                        text = result.second,
                        style = MiuixTheme.textStyles.title4,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            copyToClipboard(context, "GalNook $shareKind", result.second)
                            Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
                        },
                    ) { Text("复制") }
                }
            }
        }
    }

    deleteTarget?.let { file ->
        OverlayDialog(
            show = true,
            title = "删除资源",
            summary = "确定从云端删除「${file.name}」吗？已发出的口令和分享内容也会一并失效。",
            onDismissRequest = { deleteTarget = null },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(text = "取消", onClick = { deleteTarget = null })
                Button(onClick = {
                    val target = file
                    deleteTarget = null
                    scope.launch {
                        runCatching { CloudFiles.delete(target.id) }
                            .onSuccess {
                                Toast.makeText(context, "已删除", Toast.LENGTH_SHORT).show()
                                refresh()
                            }
                            .onFailure { errorText = it.message }
                    }
                }) { Text("删除") }
            }
        }
    }

    renameTarget?.let { file ->
        val field = rememberTextFieldState(file.name)
        OverlayDialog(
            show = true,
            title = "重命名",
            onDismissRequest = { renameTarget = null },
        ) {
            TextField(
                state = field,
                label = "文件名",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(text = "取消", onClick = { renameTarget = null })
                Button(
                    enabled = !busy && field.text.isNotBlank() && field.text.toString() != file.name,
                    onClick = {
                        busy = true
                        scope.launch {
                            runCatching { CloudFiles.rename(file.id, field.text.toString()) }
                                .onSuccess {
                                    Toast.makeText(context, "已重命名", Toast.LENGTH_SHORT).show()
                                    renameTarget = null
                                    refresh()
                                }
                                .onFailure { errorText = it.message }
                            busy = false
                        }
                    },
                ) { Text(if (busy) "保存中…" else "保存") }
            }
        }
    }

    errorText?.let { text ->
        CloudErrorDialog(text = text, onDismiss = { errorText = null })
    }
}

@Composable
private fun ActionRow(text: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
    ) {
        Text(text = text, style = MiuixTheme.textStyles.body2)
    }
}

// ---------------------------------------------------------------------------
// Upload
// ---------------------------------------------------------------------------

@Composable
fun UploadScreen(vm: GalViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var uploading by remember { mutableStateOf(false) }
    var uploadName by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf(0f) }
    var recent by remember { mutableStateOf(emptyList<CloudFiles.CloudFile>()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        runCatching { CloudFiles.list() }.onSuccess { recent = it }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        uploading = true
        progress = 0f
        uploadName = queryDisplayName(context, uri)
        scope.launch {
            runCatching { CloudFiles.upload(context, uri) { p -> progress = p } }
                .onSuccess {
                    Toast.makeText(context, "已上传到云端空间", Toast.LENGTH_SHORT).show()
                    uploading = false
                    runCatching { CloudFiles.list() }.onSuccess { list -> recent = list }
                }
                .onFailure {
                    uploading = false
                    errorText = it.message ?: "上传失败"
                }
        }
    }

    GalPageScaffold(title = "上传资源", onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                cornerRadius = 20.dp,
                colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.primaryContainer),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        GalIcon(GalIcons.upload, contentDescription = null, tint = MiuixTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("上传到云端空间", style = MiuixTheme.textStyles.body2)
                        Text(
                            "分片直传，断点安全，只有你能管理",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Button(
                modifier = Modifier.fillMaxWidth().height(52.dp),
                enabled = !uploading,
                onClick = { picker.launch("*/*") },
            ) {
                GalIcon(GalIcons.upload, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (uploading) "上传中…" else "选择文件并上传")
            }
            if (uploading) {
                Spacer(Modifier.height(12.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 16.dp,
                    colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
                ) {
                    Text(
                        text = uploadName ?: "正在读取文件…",
                        style = MiuixTheme.textStyles.body2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            if (recent.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                Text("最近上传", style = MiuixTheme.textStyles.title4)
                recent.take(3).forEach { file ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GalIcon(GalIcons.file, contentDescription = null, tint = MiuixTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(file.name, style = MiuixTheme.textStyles.body2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${formatSize(file.size)} · ${formatDate(file.createdAt)}",
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    errorText?.let { CloudErrorDialog(text = it, onDismiss = { errorText = null }) }
}

// ---------------------------------------------------------------------------
// Redeem
// ---------------------------------------------------------------------------

@Composable
fun RedeemScreen(vm: GalViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val field = rememberTextFieldState()
    var redeeming by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    GalPageScaffold(title = "资源下载", onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                cornerRadius = 20.dp,
                colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.primaryContainer),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        GalIcon(GalIcons.download, contentDescription = null, tint = MiuixTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("口令兑换", style = MiuixTheme.textStyles.body2)
                        Text(
                            "对方在「我的资源」里生成的口令，24 小时内有效",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            TextField(
                state = field,
                label = "输入口令",
                useLabelAsPlaceholder = true,
                enabled = !redeeming,
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            Spacer(Modifier.height(12.dp))
            Button(
                modifier = Modifier.fillMaxWidth().height(52.dp),
                enabled = !redeeming && field.text.isNotBlank(),
                onClick = {
                    redeeming = true
                    scope.launch {
                        val code = field.text.toString().trim().uppercase()
                        runCatching { CloudFiles.redeem(code) }
                            .onSuccess { resolved ->
                                val ok = vm.enqueueDownload(resolved.name, resolved.url)
                                Toast.makeText(
                                    context,
                                    if (ok) "已加入下载管理" else "加入下载管理失败，稍后再试",
                                    Toast.LENGTH_SHORT,
                                ).show()
                                field.edit { replace(0, field.text.length, "") }
                            }
                            .onFailure { errorText = it.message ?: "兑换失败" }
                        redeeming = false
                    }
                },
            ) {
                if (redeeming) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), size = 18.dp)
                } else {
                    Text("兑换下载")
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "兑换成功后资源会出现在下载管理里，可暂停、继续与查看进度。",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
    errorText?.let { CloudErrorDialog(text = it, onDismiss = { errorText = null }) }
}

// ---------------------------------------------------------------------------
// Shared cloud helpers
// ---------------------------------------------------------------------------

@Composable
fun CloudErrorDialog(text: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    OverlayDialog(
        show = true,
        title = "出错了",
        summary = text,
        onDismissRequest = onDismiss,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(
                text = "复制",
                onClick = {
                    copyToClipboard(context, "GalNook 云文件错误", text)
                    Toast.makeText(context, "错误信息已复制", Toast.LENGTH_SHORT).show()
                },
            )
            Button(onClick = onDismiss) { Text("关闭") }
        }
    }
}

fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}

fun formatDate(timestamp: Long): String {
    if (timestamp <= 0) return ""
    return runCatching {
        SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(timestamp))
    }.getOrDefault("")
}

fun copyToClipboard(context: Context, label: String, text: String) {
    runCatching {
        context.getSystemService(android.content.ClipboardManager::class.java)
            ?.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    }
}.getOrNull()
