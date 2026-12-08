package com.looper.music

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.looper.music.playback.LooperPlaybackService

class LooperTaskService : Service() {
    companion object {
        @Volatile
        var stopOnTaskRemoved: Boolean = true
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (stopOnTaskRemoved) {
            stopService(Intent(this, LooperPlaybackService::class.java))
            stopSelf()
            android.os.Process.killProcess(android.os.Process.myPid())
        }
        super.onTaskRemoved(rootIntent)
    }
}
