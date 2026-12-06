package top.youzix.gal.ui.screens.profile

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.youzix.gal.core.PlayState
import top.youzix.gal.core.WorkSummary
import top.youzix.gal.core.primaryRating
import top.youzix.gal.data.SupabaseAuth
import top.youzix.gal.ui.GalViewModel
import top.youzix.gal.ui.components.GalCoverImage
import top.youzix.gal.ui.components.GalGlassTopAppBar
import top.youzix.gal.ui.components.GalIcon
import top.youzix.gal.ui.icons.GalIcons
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File

private val ProfileTabs = listOf(PlayState.PLAYED, PlayState.PLAYING, PlayState.DROPPED)

/**
 * Profile tab: account card, local/cloud identity and the play-state collection list.
 * Entry points to user center / auth / settings are callbacks owned by [top.youzix.gal.ui.GalApp].
 */
@Composable
fun ProfileScreen(
    vm: GalViewModel,
    onOpenWork: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAuth: () -> Unit,
    onOpenUserCenter: () -> Unit,
) {
    val state by vm.profile.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showUserList by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.refreshProfile(scanInstalled = true)
        // Keep the profile in sync when the Supabase session changes.
        SupabaseAuth.statusFlow?.collect { vm.refreshProfile() }
    }

    val signedIn = state.cloudName != null || SupabaseAuth.isSignedIn()
    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val path = withContext(Dispatchers.IO) { copyAvatarToFiles(context, uri) }
                if (path != null) {
                    vm.setAvatar(path)
                    Toast.makeText(context, "头像已更新", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "头像保存失败，换个图片再试", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Scaffold(
        topBar = {
            GalGlassTopAppBar(
                title = "我的",
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        GalIcon(GalIcons.settings, contentDescription = "设置")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ProfileHeader(
                state = state,
                signedIn = signedIn,
                onClick = {
                    if (signedIn) onOpenUserCenter() else showUserList = true
                },
                onAvatarClick = {
                    avatarPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                onRenameClick = { showRename = true },
            )
            Spacer(Modifier.height(12.dp))
            val selectedIndex = ProfileTabs.indexOf(state.tab).coerceAtLeast(0)
            TabRow(
                tabs = ProfileTabs.map { it.label },
                selectedTabIndex = selectedIndex,
                onTabSelected = { index ->
                    ProfileTabs.getOrNull(index)?.let(vm::selectProfileTab)
                },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(8.dp))
            if (state.entries.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    GalIcon(
                        GalIcons.favorites,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("这里还是空的", style = MiuixTheme.textStyles.title4)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "在作品详情页设置游玩状态，就会出现在这里。",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.entries, key = { it.first.id }) { (work, record) ->
                        CollectionRow(work = work, stateLabel = record.state.label, favorite = record.favorite, score = record.score) {
                            onOpenWork(work.id)
                        }
                    }
                }
            }
        }
    }

    if (showUserList) {
        UserListDialog(
            stateName = state.userName,
            signedIn = signedIn,
            email = SupabaseAuth.email() ?: "Supabase",
            cloudName = state.cloudName,
            onAddAccount = {
                showUserList = false
                onOpenAuth()
            },
            onSignOut = {
                scope.launch {
                    runCatching { SupabaseAuth.signOut() }
                    runCatching { SupabaseAuth.clearLocalSession() }
                    Toast.makeText(context, "已退出登录", Toast.LENGTH_SHORT).show()
                    vm.refreshProfile()
                    showUserList = false
                }
            },
            onDismiss = { showUserList = false },
        )
    }
    if (showRename) {
        RenameDialog(
            initial = state.cloudName ?: state.userName,
            signedIn = signedIn,
            onDismiss = { showRename = false },
            onSave = { name ->
                vm.setUserName(name)
                showRename = false
            },
        )
    }
}

@Composable
private fun ProfileHeader(
    state: top.youzix.gal.ui.ProfileState,
    signedIn: Boolean,
    onClick: () -> Unit,
    onAvatarClick: () -> Unit,
    onRenameClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable(onClick = onClick),
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(16.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.primaryContainer,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.primary)
                    .clickable(onClick = onAvatarClick),
                contentAlignment = Alignment.Center,
            ) {
                val cloudAvatar = state.cloudAvatarUrl
                val localAvatar = state.avatarPath
                val displayName = state.cloudName ?: state.userName
                when {
                    !cloudAvatar.isNullOrBlank() -> AsyncImage(
                        model = cloudAvatar,
                        contentDescription = "头像",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                    !localAvatar.isNullOrBlank() -> AsyncImage(
                        model = File(localAvatar),
                        contentDescription = "头像",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                    else -> Text(
                        text = displayName.take(1).ifBlank { "本" },
                        style = MiuixTheme.textStyles.title2,
                        color = MiuixTheme.colorScheme.onPrimary,
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.clickable(onClick = onRenameClick),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.cloudName ?: state.userName,
                        style = MiuixTheme.textStyles.title4,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "点击修改",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "收藏 ${state.favorites} · 已玩 ${state.played} · 评论 ${state.reviews}",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun CollectionRow(
    work: WorkSummary,
    stateLabel: String,
    favorite: Boolean,
    score: Double?,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(10.dp),
        colors = CardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
    ) {
        Row {
            GalCoverImage(
                url = work.coverUrl,
                modifier = Modifier
                    .width(56.dp)
                    .height(74.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = work.titleZh ?: work.title,
                    style = MiuixTheme.textStyles.footnote1,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stateLabel + if (favorite) " · 已收藏" else "",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                if (score != null) {
                    Text(
                        text = "我的评分 %.1f".format(score),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                Spacer(Modifier.height(4.dp))
                val rating = primaryRating(work.ratings)
                Text(
                    text = rating?.let { "${it.display}${it.scaleLabel} · ${it.sourceLabel}" } ?: "暂无评分",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun RenameDialog(
    initial: String,
    signedIn: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val field = rememberTextFieldState(initial)
    OverlayDialog(
        show = true,
        title = "修改显示名",
        onDismissRequest = onDismiss,
    ) {
        TextField(
            state = field,
            label = "显示名",
            useLabelAsPlaceholder = true,
            lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (signedIn) {
                "登录状态下会同步到云端；留空会恢复为「本地用户」。"
            } else {
                "只在本机显示，最多 24 个字；留空会恢复为「本地用户」。"
            },
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(text = "取消", onClick = onDismiss)
            top.yukonga.miuix.kmp.basic.Button(
                onClick = { onSave(field.text.take(24).toString()) },
            ) { Text("保存") }
        }
    }
}

@Composable
private fun UserListDialog(
    stateName: String,
    signedIn: Boolean,
    email: String,
    cloudName: String?,
    onAddAccount: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    OverlayDialog(
        show = true,
        title = "用户",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            UserRow(
                title = stateName,
                subtitle = "本机资料 · 头像和名字只存在这台手机上",
                onClick = onDismiss,
            )
            if (signedIn) {
                UserRow(
                    title = cloudName ?: "云账号",
                    subtitle = email,
                    onClick = {},
                    trailing = {
                        TextButton(text = "退出", onClick = onSignOut)
                    },
                )
            } else {
                Text(
                    text = "云账号未登录：点右上角 + 登录或注册",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconButton(onClick = onAddAccount) {
                GalIcon(GalIcons.add, contentDescription = "添加账号（登录 / 注册）")
            }
            top.yukonga.miuix.kmp.basic.Button(onClick = onDismiss) { Text("关闭") }
        }
    }
}

@Composable
private fun UserRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            GalIcon(GalIcons.profile, contentDescription = null, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MiuixTheme.textStyles.footnote1, maxLines = 1)
            Text(
                text = subtitle,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
            )
        }
        trailing()
    }
}

private fun copyAvatarToFiles(context: Context, uri: Uri): String? = runCatching {
    val dir = File(context.filesDir, "avatar").apply { mkdirs() }
    val target = File(dir, "avatar_${System.currentTimeMillis()}.jpg")
    context.contentResolver.openInputStream(uri)?.use { input ->
        target.outputStream().use { output -> input.copyTo(output) }
    } ?: return null
    target.absolutePath
}.getOrNull()
