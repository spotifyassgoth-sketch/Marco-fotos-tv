package com.frametv.marco

import android.content.Intent
import android.service.dreams.DreamService

class MarcoDreamService : DreamService() {
    override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    isInteractive = true
    isFullscreen = true
    isScreenBright = true
    window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
}


    override fun onDreamingStarted() {
        super.onDreamingStarted()
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("MODO_PROTECTOR", true)
        }
        startActivity(intent)
        finish()
    }
}
