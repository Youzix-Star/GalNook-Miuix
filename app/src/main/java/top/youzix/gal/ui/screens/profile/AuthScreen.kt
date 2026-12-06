package top.youzix.gal.ui.screens.profile

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.launch
import top.youzix.gal.data.SupabaseAuth
import top.youzix.gal.ui.components.GalPageScaffold
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Button

/**
 * Login / registration against Supabase. Behaviour matches the original screen: only two
 * client-side validations (email contains "@", password >= 6) and a friendly-error map.
 */
@Composable
fun AuthScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isLogin by rememberSaveable { mutableStateOf(true) }
    var email by remember { mutableStateOf(TextFieldValue()) }
    var password by remember { mutableStateOf(TextFieldValue()) }
    var nickname by remember { mutableStateOf(TextFieldValue()) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var pendingEmail by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(SupabaseAuth.revision) {
        SupabaseAuth.statusFlow?.collect { status ->
            if (status is SessionStatus.Authenticated) {
                Toast.makeText(context, "登录成功", Toast.LENGTH_SHORT).show()
                onBack()
            }
        }
    }

    fun submit() {
        if (busy) return
        busy = true
        errorText = null
        notice = null
        scope.launch {
            if (isLogin) {
                runCatching { SupabaseAuth.signIn(email.text.trim(), password.text) }
                    .onFailure { errorText = friendlyError(it) }
            } else {
                runCatching { SupabaseAuth.signUp(email.text.trim(), password.text, nickname.text.trim()) }
                    .onSuccess { returned ->
                        if (returned == null) {
                            // Confirm-email disabled: the session flow will navigate back.
                        } else {
                            pendingEmail = email.text.trim()
                            notice = "注册成功！请去邮箱点 Supabase 发来的验证链接（注意垃圾箱），验证后回来点「登录」。"
                            isLogin = true
                        }
                    }
                    .onFailure { errorText = friendlyError(it) }
            }
            busy = false
        }
    }

    GalPageScaffold(title = if (isLogin) "登录" else "注册", onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TabRow(
                tabs = listOf("登录", "注册"),
                selectedTabIndex = if (isLogin) 0 else 1,
                onTabSelected = {
                    val login = it == 0
                    if (login != isLogin) {
                        isLogin = login
                        notice = null
                        errorText = null
                    }
                },
            )

            if (!SupabaseAuth.configured) {
                Surface(
                    color = MiuixTheme.colorScheme.errorContainer,
                    contentColor = MiuixTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            text = "未配置云服务：当前构建没有注入 Supabase 端点，登录/注册不可用。",
                            style = MiuixTheme.textStyles.footnote1,
                        )
                        Text(
                            text = "构建时通过 GALNOOK_SUPABASE_URL / GALNOOK_SUPABASE_KEY 注入即可启用。",
                            style = MiuixTheme.textStyles.footnote2,
                        )
                    }
                }
            }

            TextField(
                value = email,
                onValueChange = { email = it },
                label = "邮箱",
                useLabelAsPlaceholder = true,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            )
            TextField(
                value = password,
                onValueChange = { password = it },
                label = "密码",
                useLabelAsPlaceholder = true,
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            Text(
                text = if (isLogin) "登录已有账号" else "至少 6 位，建议字母数字混合",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            if (!isLogin) {
                TextField(
                    value = nickname,
                    onValueChange = { nickname = TextFieldValue(it.text.take(24)) },
                    label = "昵称（可选）",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                )
                Text(
                    text = "最多 24 个字，留空则展示邮箱",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }

            errorText?.let { text ->
                Surface(
                    color = MiuixTheme.colorScheme.errorContainer,
                    contentColor = MiuixTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = text,
                        style = MiuixTheme.textStyles.body2,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
            notice?.let { text ->
                Surface(
                    color = MiuixTheme.colorScheme.secondaryContainer,
                    contentColor = MiuixTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = text,
                        style = MiuixTheme.textStyles.body2,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy && email.text.contains("@") && password.text.length >= 6 && SupabaseAuth.configured,
                onClick = { submit() },
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), size = 18.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (isLogin) "登录" else "创建账号")
            }

            if (pendingEmail != null) {
                TextButton(
                    modifier = Modifier.fillMaxWidth(),
                    text = "没收到？重发验证邮件",
                    onClick = {
                        val target = pendingEmail ?: return@TextButton
                        scope.launch {
                            runCatching { SupabaseAuth.resendConfirmation(target) }
                                .onSuccess { notice = "验证邮件已重发，注意垃圾箱。" }
                                .onFailure { errorText = friendlyError(it) }
                        }
                    },
                )
            }

            Text(
                text = "账号数据保存在 Supabase（新加坡节点）；登录状态加密存在本机，卸载应用后需要重新登录。",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun friendlyError(t: Throwable): String {
    val raw = t.message ?: t::class.java.simpleName
    return when {
        raw.contains("Invalid login credentials") -> "邮箱或密码不正确，再试一次"
        raw.contains("User already registered") -> "这个邮箱已经注册过，切回「登录」直接登录"
        raw.contains("Email not confirmed") -> "邮箱还没验证：去收件箱点 Supabase 发来的验证链接，再回来登录"
        raw.contains("Password should be at least") -> "密码太短了，至少 6 位"
        raw.contains("email_address_invalid") || raw.contains("invalid+email") -> "邮箱格式不被接受，换个常用邮箱"
        raw.contains("Connection reset") || raw.contains("SSL handshake") ->
            "连接被重置：当前网络访问不了 Supabase（国内直连常被墙）。开 VPN 后重试；GalNook 会自动在线路间切换重试"
        raw.contains("Unable to resolve") || raw.contains("imeout") ->
            "连不上 Supabase：DNS 解析失败或超时。检查网络后重试，必要时开 VPN；GalNook 会自动在线路间切换重试"
        raw.contains("every 60 seconds") || raw.contains("Too many") -> "操作太频繁，等一分钟再试"
        else -> raw
    }
}
