package com.peng.powerbubble

import android.accessibilityservice.AccessibilityService
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.util.Log

/**
 * 所有"电源动作"的唯一入口。
 * 降级顺序：设备所有者 / root / 无障碍 / 提示用户。
 */
object PowerController {

    private const val TAG = "PowerController"

    const val OK = 0
    const val FAIL = 1

    fun accessibility(): PowerAccessibilityService? = PowerAccessibilityService.instance

    fun adminComponent(ctx: Context): ComponentName =
        ComponentName(ctx, PowerAdminReceiver::class.java)

    fun isDeviceOwner(ctx: Context): Boolean =
        ctx.getSystemService(DevicePolicyManager::class.java).isDeviceOwnerApp(ctx.packageName)

    // ---------------- 锁屏 ----------------

    /** 锁屏。优先无障碍（无需 root、无授权弹窗），其次设备管理员。 */
    fun lockScreen(ctx: Context): String {
        val svc = accessibility()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && svc != null) {
            if (svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)) {
                return "已锁屏"
            }
        }
        val dpm = ctx.getSystemService(DevicePolicyManager::class.java)
        if (runCatching { dpm.isAdminActive(adminComponent(ctx)) }.getOrDefault(false)) {
            return try {
                dpm.lockNow()
                "已锁屏（设备管理员）"
            } catch (e: Exception) {
                "锁屏失败：${e.message}"
            }
        }
        return "锁屏失败：请先开启无障碍服务（或激活设备管理员）"
    }

    // ---------------- 电源菜单 ----------------

    /** 弹出系统电源菜单（长按电源键的等效替代），用户再点"重启/关机"。 */
    fun powerMenu(): Boolean =
        accessibility()?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG) == true

    // ---------------- 重启 ----------------
    // 注意：本 App 故意不提供"关机"。电源键损坏时一旦关机就无法再开机，
    // 所以这里只保留重启（重启后设备会自动开机）。

    /** 一键重启：设备所有者 -> root -> 弹出电源菜单。返回给用户看的一句话。 */
    fun reboot(ctx: Context): String {
        if (isDeviceOwner(ctx)) {
            if (dpmReboot(ctx)) return "正在重启…"
        }
        val r = RootShell.run("reboot")
        if (r.ok) return "正在重启…"
        return if (powerMenu()) {
            "已弹出系统电源菜单，请点「重启」"
        } else {
            "重启失败：需要设备所有者或 root 权限，详见 README"
        }
    }

    /**
     * 反射调用 DevicePolicyManager.reboot()。
     * 不同 SDK 里签名不一致（reboot(String reason) / reboot(ComponentName admin)），
     * 直接写死会在某些 compileSdk 上编译失败，所以两种都试一遍。
     */
    private fun dpmReboot(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val dpm = ctx.getSystemService(DevicePolicyManager::class.java)
        val attempts: List<Pair<Class<*>, Any?>> = listOf(
            String::class.java to null,
            ComponentName::class.java to adminComponent(ctx)
        )
        for ((type, arg) in attempts) {
            try {
                dpm.javaClass.getMethod("reboot", type).invoke(dpm, arg)
                return true
            } catch (e: Throwable) {
                Log.w(TAG, "reboot(${type.simpleName}) 不可用: ${e.message}")
            }
        }
        return false
    }

    // ---------------- 唤醒屏幕 ----------------

    /**
     * 点亮屏幕。普通 App 只要声明 WAKE_LOCK 权限即可用 WakeLock 唤醒，不需要 root。
     * 失败时再尝试 root 的 keyevent，最后给出兜底建议。
     */
    fun wakeScreen(ctx: Context): String {
        try {
            val pm = ctx.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            val wakeLock = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "PowerBubble:wake"
            )
            wakeLock.setReferenceCounted(false)
            wakeLock.acquire(3_000)
            return "已唤醒屏幕"
        } catch (e: Exception) {
            Log.w(TAG, "wakelock failed", e)
        }
        val r = RootShell.run("input keyevent KEYCODE_WAKEUP")
        if (r.ok) return "已发送唤醒（root）"
        return "唤醒失败；可试 adb shell am broadcast -a com.peng.powerbubble.WAKE"
    }

    // ---------------- 状态 ----------------

    fun describe(ctx: Context): String = buildString {
        append("唤醒屏幕：无需 root（悬浮球或 adb shell am broadcast -a com.peng.powerbubble.WAKE -n com.peng.powerbubble/.WakeReceiver）\n")
        if (isDeviceOwner(ctx)) {
            append("重启方式：设备所有者（真正的一键重启）")
        } else if (RootShell.cachedHasRoot) {
            append("重启方式：root（真正的一键重启）")
        } else if (PowerAccessibilityService.connected) {
            append("重启方式：电源菜单（点两下）")
        } else {
            append("重启方式：暂不可用，请开无障碍")
        }
    }

    fun rootLabel(): String = if (RootShell.cachedHasRoot) "有 root" else "无 root"

    fun deviceOwnerHint(): String = "adb shell dpm set-device-owner com.peng.powerbubble/.PowerAdminReceiver"
}
