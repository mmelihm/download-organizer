package com.canopy.organizer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val store = ConfigStore(context)
        if (store.watcherEnabled) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, DownloadWatcherService::class.java)
            )
        }
    }
}
