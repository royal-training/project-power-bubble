package com.peng.powerbubble

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * 只做两件事：
 *  1. GLOBAL_ACTION_LOCK_SCREEN（API 28+）—— 锁屏
 *  2. GLOBAL_ACTION_POWER_DIALOG —— 弹出系统电源菜单（等效长按电源键）
 * 不读取屏幕内容，不监听按键，权限开到最小。
 */
class PowerAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: PowerAccessibilityService? = null

        @Volatile
        var connected: Boolean = false
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        connected = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 不需要事件，保持空实现
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        instance = null
        connected = false
        super.onDestroy()
    }
}
