package com.lab.clock.data

import android.content.Context
import android.content.Intent

object WidgetSync {
    fun requestUpdate(context: Context) {
        val intent = Intent(ClockRules.ACTION_REFRESH_WIDGET).apply {
            setPackage(context.packageName)
        }
        context.sendBroadcast(intent)
    }
}
