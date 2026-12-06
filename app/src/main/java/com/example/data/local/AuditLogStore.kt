package com.example.data.local

import android.content.Context
import android.util.Log
import com.example.data.model.AuditEvent
import com.example.security.KeystoreCryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

private const val TAG = "AuditLogStore"

class AuditLogStore(context: Context) {

    private val file = File(context.applicationContext.filesDir, "holmes_audit_events.json")

    suspend fun load(): List<AuditEvent> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyList()
        try {
            val raw = file.readText(Charsets.UTF_8).trim()
            if (raw.isBlank()) return@withContext emptyList()
            val plain = KeystoreCryptoManager.decrypt(raw) ?: return@withContext emptyList()
            val arr = JSONArray(plain)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                AuditEvent(
                    id = o.optString("id"),
                    action = o.optString("action"),
                    provider = o.optString("provider"),
                    outcome = o.optString("outcome"),
                    timestampMillis = o.optLong("timestampMillis", 0L),
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read audit events: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    suspend fun append(
        action: String,
        provider: String,
        outcome: String,
    ): List<AuditEvent> = withContext(Dispatchers.IO) {
        val current = load()
        val entry = AuditEvent(
            id = UUID.randomUUID().toString().take(8),
            action = action.take(100),
            provider = provider.take(60),
            outcome = outcome.take(160),
            timestampMillis = System.currentTimeMillis(),
        )
        val updated = (listOf(entry) + current).take(80)
        try {
            val arr = JSONArray().apply {
                updated.forEach { ev ->
                    put(
                        JSONObject().apply {
                            put("id", ev.id)
                            put("action", ev.action)
                            put("provider", ev.provider)
                            put("outcome", ev.outcome)
                            put("timestampMillis", ev.timestampMillis)
                        },
                    )
                }
            }
            file.writeText(KeystoreCryptoManager.encrypt(arr.toString()), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.w(TAG, "Failed writing audit event: ${e.javaClass.simpleName}")
        }
        updated
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        runCatching {
            if (file.exists()) file.delete()
        }
    }
}
