package com.peng.powerbubble

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * 供 ADB 调用的唤醒入口（不需要 root）：
 *   adb shell am broadcast -a com.peng.powerbubble.WAKE -n com.peng.powerbubble/.WakeReceiver
 */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val msg = PowerController.wakeScreen(context)
        runCatching { Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
    }
}
