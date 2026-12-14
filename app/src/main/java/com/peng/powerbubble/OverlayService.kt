package com.peng.powerbubble

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Point
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.peng.powerbubble.ui.OverlayAction
import com.peng.powerbubble.ui.OverlayPanel
import com.peng.powerbubble.ui.theme.PowerBubbleTheme

/**
 * 悬浮球：前台服务 + TYPE_APPLICATION_OVERLAY 窗口，UI 由 Jetpack Compose 绘制。
 * ComposeView 挂在 Service 里没有现成的 LifecycleOwner，需要自己造一个（见 OverlayOwner）。
 */
class OverlayService : Service() {

    companion object {
        const val PREFS = "power_bubble"
        const val KEY_ENABLED = "enabled"
        const val KEY_X = "x"
        const val KEY_Y = "y"

        const val ACTION_START = "com.peng.powerbubble.action.START"
        const val ACTION_LOCK = "com.peng.powerbubble.action.LOCK"

        private const val NOTIF_ID = 0x1010
        private const val CHANNEL_ID = "power_bubble_overlay"

        @Volatile
        var running: Boolean = false
    }

    private lateinit var wm: WindowManager
    private lateinit var params: WindowManager.LayoutParams
    private var rootView: View? = null
    private var overlayOwner: OverlayOwner? = null

    /** Compose 的展开状态；Service 改它即可触发重组。 */
    private val expanded = mutableStateOf(false)

    private val main = Handler(Looper.getMainLooper())

    // 拖动状态：Compose 只负责把手势换算成增量，窗口位置的更新在这里做
    private var dragStartX = 0
    private var dragStartY = 0
    private var totalDragX = 0f
    private var totalDragY = 0f

    /** ComposeView 必需的宿主：同时提供 Lifecycle 和 SavedStateRegistry。 */
    private class OverlayOwner : SavedStateRegistryOwner {
        val registry = LifecycleRegistry(this)
        private val controller = SavedStateRegistryController.create(this)

        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry get() = controller.savedStateRegistry

        init {
            controller.performAttach()
            controller.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }
    }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createChannel()
        ensureForeground()
        addOverlay()
        prefs().edit().putBoolean(KEY_ENABLED, true).apply()
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForeground()
        if (rootView == null && Settings.canDrawOverlays(this)) addOverlay()

        when (intent?.action) {
            ACTION_LOCK -> doAsync { PowerController.lockScreen(this@OverlayService) }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        removeOverlay()
        running = false
        prefs().edit().putBoolean(KEY_ENABLED, false).apply()
        super.onDestroy()
    }

    // ---------------- Compose 悬浮窗 ----------------

    private fun createOverlayView(): ComposeView {
        val owner = OverlayOwner().also { overlayOwner = it }
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
        }

        view.setContent {
            PowerBubbleTheme {
                OverlayPanel(
                    expanded = expanded.value,
                    onToggle = ::togglePanel,
                    onAction = ::onOverlayAction,
                    onDragStart = {
                        dragStartX = params.x
                        dragStartY = params.y
                        totalDragX = 0f
                        totalDragY = 0f
                    },
                    onDrag = { dx, dy ->
                        totalDragX += dx
                        totalDragY += dy
                        params.x = dragStartX + totalDragX.toInt()
                        params.y = dragStartY + totalDragY.toInt()
                        runCatching { wm.updateViewLayout(view, params) }
                    },
                    onDragEnd = { keepInsideScreen() }
                )
            }
        }
        return view
    }

    private fun addOverlay() {
        if (rootView != null || !Settings.canDrawOverlays(this)) return

        val view = createOverlayView()
        rootView = view

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        val screen = screenSize()
        val sx = prefs().getInt(KEY_X, -1)
        val sy = prefs().getInt(KEY_Y, -1)
        params.x = if (sx >= 0) sx else screen.x - dp(84)
        params.y = if (sy >= 0) sy else (screen.y * 0.55f).toInt()

        runCatching { wm.addView(view, params) }
        view.post { keepInsideScreen() }
    }

    private fun removeOverlay() {
        val root = rootView ?: return
        runCatching { wm.removeView(root) }
        rootView = null
        overlayOwner = null
    }

    // ---------------- 面板动作 ----------------

    private fun togglePanel() {
        expanded.value = !expanded.value
        // 等 Compose 完成一次布局，再把窗口拉回屏幕内
        if (expanded.value) main.postDelayed({ keepInsideScreen() }, 80)
    }

    private fun hidePanel() {
        expanded.value = false
    }

    private fun onOverlayAction(action: OverlayAction) {
        when (action) {
            OverlayAction.LOCK -> doAsync { PowerController.lockScreen(this) }
            OverlayAction.POWER_MENU -> {
                val ok = PowerController.powerMenu()
                toast(if (ok) "已弹出系统电源菜单" else "请先开启无障碍服务")
                hidePanel()
            }
            OverlayAction.REBOOT -> doAsync { PowerController.reboot(this) }
            OverlayAction.WAKE -> doAsync { PowerController.wakeScreen(this) }
            OverlayAction.SETTINGS -> {
                hidePanel()
                val i = Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                startActivity(i)
            }
            OverlayAction.EXIT -> stopSelf()
        }
    }

    private fun keepInsideScreen() {
        val root = rootView ?: return
        val screen = screenSize()
        val w = root.width
        val h = root.height
        if (w <= 0 || h <= 0) return

        var changed = false
        if (params.x + w > screen.x) {
            params.x = (screen.x - w).coerceAtLeast(0); changed = true
        }
        if (params.y + h > screen.y) {
            params.y = (screen.y - h).coerceAtLeast(0); changed = true
        }
        if (params.x < 0) { params.x = 0; changed = true }
        if (params.y < 0) { params.y = 0; changed = true }

        if (changed) runCatching { wm.updateViewLayout(root, params) }
        savePosition()
    }

    private fun savePosition() {
        prefs().edit().putInt(KEY_X, params.x).putInt(KEY_Y, params.y).apply()
    }

    private fun screenSize(): Point {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            Point(b.width(), b.height())
        } else {
            @Suppress("DEPRECATION")
            val d = resources.displayMetrics
            Point(d.widthPixels, d.heightPixels)
        }
    }

    // ---------------- 前台通知 ----------------

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            ch.setShowBadge(false)
            nm.createNotificationChannel(ch)
        }
    }

    private fun ensureForeground() {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val lock = PendingIntent.getService(
            this, 1,
            Intent(this, OverlayService::class.java).setAction(ACTION_LOCK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_power)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setContentIntent(open)
            .addAction(0, getString(R.string.action_lock), lock)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    // ---------------- 工具 ----------------

    private fun prefs() = getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun doAsync(block: () -> String) {
        hidePanel()
        Thread {
            val msg = runCatching { block() }.getOrElse { it.message ?: "操作失败" }
            main.post { toast(msg) }
        }.start()
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
