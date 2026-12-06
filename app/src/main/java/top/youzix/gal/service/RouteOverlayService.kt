package top.youzix.gal.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import top.youzix.gal.MainActivity
import top.youzix.gal.ui.icons.GalIcons
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/**
 * Real system overlay for walkthroughs (TYPE_APPLICATION_OVERLAY).
 *
 * The window content is a Miuix/Compose tree so the floating guide matches the rest of the
 * OS4 UI: drag to move, long-press then drag to resize, tap the close button to stop.
 */
class RouteOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var root: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var titleState = mutableStateOf("攻略")
    private var bodyState = mutableStateOf("")
    private var owners: OverlayOwners? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, buildNotification())
        val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "攻略" }
        val body = intent?.getStringExtra(EXTRA_BODY).orEmpty()
        if (root == null) {
            titleState.value = title
            bodyState.value = body
            show()
        } else {
            titleState.value = title
            bodyState.value = body
        }
        return START_STICKY
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun show() {
        val owner = OverlayOwners().apply { onCreate() }
        owners = owner
        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                MiuixTheme(colors = lightColorScheme()) {
                    OverlayCard(
                        title = titleState.value,
                        body = bodyState.value,
                        onClose = { stopSelf() },
                        onMove = { delta -> moveBy(delta) },
                        onResize = { delta -> resizeBy(delta) },
                    )
                }
            }
        }
        val layoutParams = WindowManager.LayoutParams(
            dp(280),
            dp(360),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(24)
            y = dp(240)
        }
        params = layoutParams
        root = composeView
        runCatching { windowManager.addView(composeView, layoutParams) }
            .onFailure { stopSelf() }
        owner.onStart()
        owner.onResume()
    }

    private fun moveBy(delta: Offset) {
        val p = params ?: return
        val view = root ?: return
        p.x += delta.x.toInt()
        p.y += delta.y.toInt()
        runCatching { windowManager.updateViewLayout(view, p) }
    }

    private fun resizeBy(delta: Offset) {
        val p = params ?: return
        val view = root ?: return
        p.width = (p.width + delta.x.toInt()).coerceIn(dp(180), dp(480))
        p.height = (p.height + delta.y.toInt()).coerceIn(dp(140), dp(720))
        runCatching { windowManager.updateViewLayout(view, p) }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        owners?.onDestroy()
        owners = null
        root?.let { view -> runCatching { windowManager.removeView(view) } }
        root = null
        params = null
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "悬浮攻略", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, RouteOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("悬浮攻略已开启")
            .setContentText("长按悬浮窗任意一角可缩放，拖动可移动")
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "关闭悬浮窗", stop).build())
            .setOngoing(true)
            .build()
    }

    companion object {
        const val ACTION_STOP = "top.youzix.gal.overlay.STOP"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
        private const val CHANNEL_ID = "galnook.overlay"
        private const val NOTIFICATION_ID = 4311
    }
}

/** Minimal lifecycle/saved-state owners for hosting Compose inside a Service window. */
private class OverlayOwners : LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    fun onCreate() {
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    fun onStart() {
        lifecycleRegistry.currentState = Lifecycle.State.STARTED
    }

    fun onResume() {
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    fun onDestroy() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
    }
}

@Composable
private fun OverlayCard(
    title: String,
    body: String,
    onClose: () -> Unit,
    onMove: (Offset) -> Unit,
    onResize: (Offset) -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.94f))
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onMove(dragAmount)
                }
            }
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress { change, dragAmount ->
                    change.consume()
                    onResize(dragAmount)
                }
            },
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Row {
                Text(
                    text = title,
                    style = MiuixTheme.textStyles.title4,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onClose) {
                    top.yukonga.miuix.kmp.symbol.Symbol(
                        symbol = GalIcons.close,
                        contentDescription = "关闭悬浮窗",
                        modifier = Modifier.width(20.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            val scroll = rememberScrollState()
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                Text(
                    text = body,
                    style = MiuixTheme.textStyles.body2,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }
        }
    }
}
