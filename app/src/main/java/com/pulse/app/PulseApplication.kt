package com.pulse.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder

class PulseApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components {
            add(VideoFrameDecoder.Factory())
        }
        .crossfade(true)
        .build()

    companion object {
        const val ACTIVITY_CHANNEL_ID = "pulse_activity"

        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                ACTIVITY_CHANNEL_ID,
                "Activity",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Likes, comments, follow requests, and new followers"
            }
            manager.createNotificationChannel(channel)
        }
    }
}
