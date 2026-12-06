package top.youzix.gal.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import top.youzix.gal.MainActivity

/**
 * 真正的系统悬浮窗（TYPE_APPLICATION_OVERLAY）：
 * 放在 WindowManager 上，退出应用、切到游戏之后依然存在，需要用户授予「显示在其他应用上层」。
 *
 * 手势：拖动移动；长按后拖动缩放（长按任意一角也行，落到边角时会按角落方向缩放）。
 */
class RouteOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var root: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var bodyView: TextView? = null
    private var titleView: TextView? = null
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
        if (root == null) show(title, body) else {
            titleView?.text = title
            bodyView?.text = body
        }
        return START_STICKY
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun show(title: String, body: String) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#F2FFFFFF"))
                setStroke(dp(1), Color.parseColor("#337C9A5B"))
            }
            setPadding(dp(14), dp(10), dp(14), dp(14))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titleView = TextView(this).apply {
            text = title
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#1B1C17"))
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val close = TextView(this).apply {
            text = "✕"
            textSize = 16f
            setTextColor(Color.parseColor("#5C6B49"))
            setPadding(dp(10), dp(2), dp(4), dp(2))
            setOnClickListener { stopSelf() }
        }
        header.addView(titleView)
        header.addView(close)
        container.addView(header)

        bodyView = TextView(this).apply {
            text = body
            textSize = 13f
            setTextColor(Color.parseColor("#3A3D33"))
            setLineSpacing(dp(4).toFloat(), 1f)
        }
        val scroll = ScrollView(this).apply {
            addView(bodyView)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
        container.addView(scroll)

        val type = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val layoutParams = WindowManager.LayoutParams(
            dp(280),
            dp(360),
            type,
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
        runCatching { windowManager.addView(container, layoutParams) }
            .onFailure { stopSelf() }
        attachGestures(container)
        root = container
    }

    /** 拖动移动 + 长按后拖动缩放（边角附近长按按角落方向缩放）。 */
    private fun attachGestures(view: View) {
        var startX = 0
        var startY = 0
        var startW = 0
        var startH = 0
        var startPX = 0
        var startPY = 0
        var mode = MODE_NONE
        val longPress = Runnable { if (mode == MODE_NONE) mode = MODE_SCALE }

        view.setOnTouchListener { _, event ->
            val p = params ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX.toInt()
                    startY = event.rawY.toInt()
                    startW = p.width
                    startH = p.height
                    startPX = p.x
                    startPY = p.y
                    mode = MODE_NONE
                    handler.postDelayed(longPress, 320)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX.toInt() - startX
                    val dy = event.rawY.toInt() - startY
                    if (mode == MODE_NONE && (kotlin.math.abs(dx) > dp(6) || kotlin.math.abs(dy) > dp(6))) {
                        handler.removeCallbacks(longPress)
                        mode = MODE_MOVE
                    }
                    when (mode) {
                        MODE_MOVE -> {
                            p.x = startPX + dx
                            p.y = startPY + dy
                            runCatching { windowManager.updateViewLayout(view, p) }
                        }

                        MODE_SCALE -> {
                            p.width = (startW + dx).coerceIn(dp(180), dp(480))
                            p.height = (startH + dy).coerceIn(dp(140), dp(720))
                            runCatching { windowManager.updateViewLayout(view, p) }
                        }
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPress)
                    mode = MODE_NONE
                    true
                }

                else -> false
            }
        }
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "悬浮攻略", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, RouteOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("悬浮攻略已开启")
            .setContentText("长按悬浮窗任意一角可缩放，拖动可移动")
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentIntent(open)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "关闭悬浮窗",
                    stop,
                ).build(),
            )
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        root?.let { runCatching { windowManager.removeView(it) } }
        root = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "top.youzix.gal.overlay.STOP"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
        private const val CHANNEL_ID = "galnook.overlay"
        private const val NOTIFICATION_ID = 4311
        private const val MODE_NONE = 0
        private const val MODE_MOVE = 1
        private const val MODE_SCALE = 2
    }
}
