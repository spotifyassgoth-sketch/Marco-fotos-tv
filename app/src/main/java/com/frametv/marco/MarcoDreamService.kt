package com.frametv.marco

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.service.dreams.DreamService
import android.view.WindowManager

class MarcoDreamService : DreamService() {

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = true
        isFullscreen = true
        isScreenBright = true
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    @Suppress("DEPRECATION")
    override fun onDreamingStarted() {
        super.onDreamingStarted()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "MarcoTV:WakeUp"
        )
        wakeLock.acquire(10000L) // Mantiene despierto 10 seg mientras abre MainActivity

        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("MODO_PROTECTOR", true)
        }
        startActivity(intent)
        finish()
    }
}
