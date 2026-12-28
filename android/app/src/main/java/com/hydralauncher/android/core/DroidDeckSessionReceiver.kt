package com.hydralauncher.android.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class DroidDeckSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SESSION_ENDED) return
        val shop = intent.getStringExtra("shop")
        val objectId = intent.getStringExtra("objectId")
        val kind = intent.getStringExtra("kind") ?: "game"
        val exitCode = intent.getIntExtra("exitCode", -1)
        val elapsedMs = intent.getLongExtra("elapsedMs", 0L)
        val programPath = intent.getStringExtra("programPath")
        val logPath = intent.getStringExtra("logPath")
        HydraRepository.instance.onDroidDeckSessionEnded(
            shop = shop,
            objectId = objectId,
            kind = kind,
            exitCode = exitCode,
            elapsedMs = elapsedMs,
            programPath = programPath,
            logPath = logPath,
        )
    }

    companion object {
        const val ACTION_SESSION_ENDED = "com.hydralauncher.android.ACTION_DROIDDECK_SESSION_ENDED"
    }
}
