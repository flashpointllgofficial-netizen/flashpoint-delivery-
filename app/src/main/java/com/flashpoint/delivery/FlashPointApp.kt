package com.flashpoint.delivery

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.google.firebase.messaging.FirebaseMessaging

class FlashPointApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel("default", "FLASH POINT Delivery", NotificationManager.IMPORTANCE_DEFAULT))
        }
        // Console push campaigns target this topic.
        FirebaseMessaging.getInstance().subscribeToTopic("delivery")
    }
}
