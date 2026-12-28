package com.hydralauncher.android.core

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.hydralauncher.android.MainActivity
import com.hydralauncher.android.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

object ShortcutHelper {
    suspend fun pinGameShortcut(
        context: Context,
        shop: String,
        objectId: String,
        title: String,
        imageUrl: String? = null,
    ): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val bitmap = withContext(Dispatchers.IO) {
            fetchSquareBitmap(imageUrl ?: steamHeaderFallback(shop, objectId))
        }
        val icon = if (bitmap != null) {
            IconCompat.createWithBitmap(bitmap)
        } else {
            IconCompat.createWithResource(context, R.drawable.ic_hydra_logo)
        }
        val launchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("hydra://run/$shop/$objectId")).apply {
            setClass(context, MainActivity::class.java)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val shortcut = ShortcutInfoCompat.Builder(context, "hydra_game_${shop}_$objectId")
            .setShortLabel(title.take(24).ifBlank { "Game" })
            .setLongLabel(title.take(60).ifBlank { "Game" })
            .setIcon(icon)
            .setIntent(launchIntent)
            .build()
        return runCatching {
            ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
        }.getOrDefault(false)
    }

    private fun fetchSquareBitmap(urlStr: String?): Bitmap? {
        if (urlStr.isNullOrBlank() || !urlStr.startsWith("http")) return null
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 8_000
                instanceFollowRedirects = true
            }
            try {
                if (conn.responseCode !in 200..299) return null
                val raw = conn.inputStream.use { BitmapFactory.decodeStream(it) } ?: return null
                val size = minOf(raw.width, raw.height)
                if (size <= 0) return null
                val x = (raw.width - size) / 2
                val y = (raw.height - size) / 2
                val square = Bitmap.createBitmap(raw, x, y, size, size)
                Bitmap.createScaledBitmap(square, 192, 192, true)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}
