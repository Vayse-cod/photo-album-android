package com.evil.photoalbum.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Environment
import com.evil.photoalbum.PhotoAlbumApp

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val settings = (context.applicationContext as PhotoAlbumApp).container.settings
        if (settings.onboardingDone && settings.backgroundWatchEnabled && Environment.isExternalStorageManager()) {
            MediaWatchService.start(context)
        }
    }
}
