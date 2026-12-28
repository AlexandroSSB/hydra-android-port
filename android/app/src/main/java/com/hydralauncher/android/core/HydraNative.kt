package com.hydralauncher.android.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object HydraNative {
    init {
        System.loadLibrary("hydra_android")
    }

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @JvmStatic
    external fun nativeInit(
        context: Context,
        filesDir: String,
        cacheDir: String,
        defaultDownloadDir: String,
    ): String

    @JvmStatic
    external fun nativeCall(method: String, paramsJson: String): String

    @JvmStatic
    external fun nativePollEvents(): String

    @JvmStatic
    external fun nativeShutdown()

    suspend fun call(method: String, params: JsonElement = JsonObject(emptyMap())): Result<JsonElement> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = nativeCall(method, params.toString())
                val root = json.parseToJsonElement(raw).jsonObject
                val ok = root["ok"]?.jsonPrimitive?.booleanOrNull == true
                if (!ok) {
                    val err = root["error"]?.jsonPrimitive?.content ?: "Unknown native error"
                    throw IllegalStateException(err)
                }
                root["data"] ?: JsonNull
            }
        }
}
