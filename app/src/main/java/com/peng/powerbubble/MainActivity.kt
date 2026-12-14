package com.peng.powerbubble

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import com.peng.powerbubble.ui.MainAction
import com.peng.powerbubble.ui.MainScreen
import com.peng.powerbubble.ui.theme.PowerBubbleTheme

class MainActivity : ComponentActivity() {

    /** Compose 观察这个状态；权限状态和 root 检测完成后在 UI 线程更新。 */
    private val statusText = mutableStateOf("正在检测权限状态…")
    private val mainHandler = Handler(Looper.getMainLooper())
    private var rootChecked = false

    private val requestNotification = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        toast(if (granted) "通知权限已开启" else "未授予通知权限，悬浮球常驻可能受影响")
        updateStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            PowerBubbleTheme {
                MainScreen(statusText = statusText.value, onAction = ::handleAction)
            }
        }

        updateStatus()
        // 探测 root 会阻塞，放后台线程
        Thread {
            RootShell.probeRoot()
            rootChecked = true
            runOnUiThread { updateStatus() }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    // ---------------- 动作分发 ----------------

    private fun handleAction(action: MainAction) {
        when (action) {
            MainAction.OVERLAY -> openOverlaySettings()
            MainAction.ACCESSIBILITY -> runCatching {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }.onFailure { toast("请到系统设置中手动开启无障碍服务") }

            MainAction.ADMIN -> addAdmin()
            MainAction.BATTERY -> ignoreBattery()
            MainAction.NOTIFICATION -> askNotificationPermission()
            MainAction.START -> startOverlay()
            MainAction.STOP -> {
                stopService(Intent(this, OverlayService::class.java))
                mainHandler.postDelayed({ updateStatus() }, 300)
            }

            MainAction.LOCK_TEST -> toast(PowerController.lockScreen(this))
            MainAction.POWER_MENU_TEST -> toast(
                if (PowerController.powerMenu()) "已弹出系统电源菜单" else "请先开启无障碍服务"
            )
        }
    }

    private fun openOverlaySettings() {
        if (Settings.canDrawOverlays(this)) {
            toast("已拥有悬浮窗权限")
            return
        }
        runCatching {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }.onFailure { toast("请到系统设置里手动允许「显示在其他应用上层」") }
    }

    private fun addAdmin() {
        val dpm = getSystemService(DevicePolicyManager::class.java)
        if (runCatching { dpm.isAdminActive(PowerController.adminComponent(this)) }
                .getOrDefault(false)) {
            toast("设备管理员已激活")
            return
        }
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(
                DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                PowerController.adminComponent(this@MainActivity)
            )
            putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.admin_explain))
        }
        runCatching { startActivity(intent) }.onFailure { toast("设备不支持设备管理员") }
    }

    private fun ignoreBattery() {
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isIgnoringBatteryOptimizations(packageName)) {
            toast("已在电池优化白名单")
            return
        }
        runCatching {
            startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                )
            )
        }.onFailure {
            runCatching {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            toast("通知权限已开启")
        }
    }

    private fun startOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            toast("请先授予悬浮窗权限")
            openOverlaySettings()
            return
        }
        val i = Intent(this, OverlayService::class.java).setAction(OverlayService.ACTION_START)
        runCatching { ContextCompat.startForegroundService(this, i) }
            .onFailure { toast("启动失败：${it.message}") }
        mainHandler.postDelayed({ updateStatus() }, 500)
    }

    // ---------------- 状态 ----------------

    private fun updateStatus() {
        val sb = StringBuilder()
        sb.append(if (Settings.canDrawOverlays(this)) "✅ " else "❌ ").append("悬浮窗权限\n")
        sb.append(if (PowerAccessibilityService.connected) "✅ " else "❌ ")
            .append("无障碍服务（锁屏 / 电源菜单）\n")

        val dpm = getSystemService(DevicePolicyManager::class.java)
        sb.append(
            if (runCatching { dpm.isAdminActive(PowerController.adminComponent(this)) }
                    .getOrDefault(false)) "✅ " else "❌ "
        ).append("设备管理员（备用锁屏）\n")

        val owner = PowerController.isDeviceOwner(this)
        sb.append(if (owner) "✅ " else "❌ ").append("设备所有者（一键重启）\n")
        sb.append(if (OverlayService.running) "✅ " else "❌ ").append("悬浮球运行中\n")

        if (rootChecked) {
            sb.append(if (RootShell.cachedHasRoot) "✅ " else "❌ ")
                .append("root（一键重启）\n")
        } else {
            sb.append("… 正在检测 root\n")
        }

        sb.append('\n').append(PowerController.describe(this))
        statusText.value = sb.toString()
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
