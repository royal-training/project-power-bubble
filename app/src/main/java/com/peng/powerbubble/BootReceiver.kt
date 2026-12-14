package com.peng.powerbubble

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.ContextCompat

/** 重启 / 更新后自动把悬浮球拉起来，避免"没有悬浮球又没电源键"的死局。 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences(OverlayService.PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(OverlayService.KEY_ENABLED, false)) return
        if (!Settings.canDrawOverlays(context)) return

        val i = Intent(context, OverlayService::class.java).setAction(OverlayService.ACTION_START)
        runCatching { ContextCompat.startForegroundService(context, i) }
    }
}
