package com.example.data.local

import android.content.Context
import android.util.Log
import com.example.data.model.DEFAULT_ABSENCE_DISCLAIMER
import com.example.data.model.EvidenceLabel
import com.example.data.model.InvestigationModule
import com.example.data.model.InvestigationResult
import com.example.data.model.KeyFact
import com.example.data.model.KeyFactCategory
import com.example.data.model.ProviderHealth
import com.example.data.model.ProviderStatus
import com.example.data.model.RemediationStep
import com.example.data.model.ResearchModelTier
import com.example.data.model.SourcePlatform
import com.example.data.model.WebSource
import com.example.security.KeystoreCryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val TAG = "LocalSearchesStore"

class LocalSearchesStore(context: Context) {

    private val file = File(context.applicationContext.filesDir, "holmes_searches.json")

    suspend fun load(): List<InvestigationResult> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyList()
        try {
            val raw = file.readText(Charsets.UTF_8).trim()
            if (raw.isBlank()) return@withContext emptyList()

            val plainJson = if (KeystoreCryptoManager.isEncryptedPayload(raw)) {
                KeystoreCryptoManager.decrypt(raw).orEmpty()
            } else {
                // Transparently upgrade legacy unencrypted JSON on read
                raw.also { legacy ->
                    runCatching { file.writeText(KeystoreCryptoManager.encrypt(legacy), Charsets.UTF_8) }
                }
            }
            if (plainJson.isBlank()) return@withContext emptyList()

            val arr = JSONArray(plainJson)
            (0 until arr.length()).mapNotNull { idx ->
                arr.optJSONObject(idx)?.let(::fromJson)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read local searches: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    suspend fun save(items: List<InvestigationResult>) = withContext(Dispatchers.IO) {
        try {
            val arr = JSONArray()
            items.take(60).forEach { arr.put(toJson(it)) }
            val encrypted = KeystoreCryptoManager.encrypt(arr.toString())
            file.writeText(encrypted, Charsets.UTF_8)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to save local searches: ${e.javaClass.simpleName}")
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        runCatching {
            if (file.exists()) file.delete()
        }
    }

    private fun toJson(item: InvestigationResult): JSONObject = JSONObject().apply {
        put("savedId", item.savedId ?: "")
        put("query", item.query)
        put("module", item.module.name)
        put("modelTier", item.modelTier.name)
        put("photoVisualSummary", item.photoVisualSummary ?: "")
        put("verdict", item.verdict)
        put("executiveSummary", item.executiveSummary)
        put("absenceDisclaimer", item.absenceDisclaimer)
        put("checkedAtMillis", item.checkedAtMillis)
        put("pinned", item.pinned)
        put(
            "keyFacts",
            JSONArray().apply {
                item.keyFacts.forEach { fact ->
                    put(
                        JSONObject().apply {
                            put("category", fact.category.name)
                            put("fact", fact.fact)
                            put("sourceRef", fact.sourceRef)
                            put("evidenceLabel", fact.evidenceLabel.name)
                        },
                    )
                }
            },
        )
        put("pros", JSONArray(item.pros))
        put("cons", JSONArray(item.cons))
        put("followUpQueries", JSONArray(item.followUpQueries))
        put(
            "sources",
            JSONArray().apply {
                item.sources.forEach { src ->
                    put(
                        JSONObject().apply {
                            put("refId", src.refId)
                            put("title", src.title)
                            put("url", src.url)
                            put("platform", src.platform.name)
                            put("snippet", src.snippet)
                            put("meta", src.meta)
                            put("score", src.score)
                            put("commentsCount", src.commentsCount)
                            put("evidenceLabel", src.evidenceLabel.name)
                            put("checkedAtMillis", src.checkedAtMillis)
                        },
                    )
                }
            },
        )
        put(
            "providerHealth",
            JSONArray().apply {
                item.providerHealth.forEach { ph ->
                    put(
                        JSONObject().apply {
                            put("providerName", ph.providerName)
                            put("status", ph.status.name)
                            put("detail", ph.detail)
                            put("itemCount", ph.itemCount)
                            put("checkedAtMillis", ph.checkedAtMillis)
                        },
                    )
                }
            },
        )
        put(
            "remediationSteps",
            JSONArray().apply {
                item.remediationSteps.forEach { step ->
                    put(
                        JSONObject().apply {
                            put("title", step.title)
                            put("detail", step.detail)
                            put("priority", step.priority)
                            put("actionUrl", step.actionUrl)
                        },
                    )
                }
            },
        )
    }

    private fun fromJson(obj: JSONObject): InvestigationResult {
        val tier = ResearchModelTier.entries.firstOrNull {
            it.name == obj.optString("modelTier")
        } ?: ResearchModelTier.PRO

        val factsArr = obj.optJSONArray("keyFacts")
        val facts = buildList {
            if (factsArr != null) {
                for (i in 0 until factsArr.length()) {
                    val f = factsArr.optJSONObject(i) ?: continue
                    add(
                        KeyFact(
                            category = KeyFactCategory.fromName(f.optString("category")),
                            fact = f.optString("fact"),
                            sourceRef = f.optString("sourceRef"),
                            evidenceLabel = EvidenceLabel.fromName(f.optString("evidenceLabel")),
                        ),
                    )
                }
            }
        }

        val sourcesArr = obj.optJSONArray("sources")
        val sources = buildList {
            if (sourcesArr != null) {
                for (i in 0 until sourcesArr.length()) {
                    val s = sourcesArr.optJSONObject(i) ?: continue
                    add(
                        WebSource(
                            refId = s.optString("refId"),
                            title = s.optString("title"),
                            url = s.optString("url"),
                            platform = SourcePlatform.fromName(s.optString("platform")),
                            snippet = s.optString("snippet"),
                            meta = s.optString("meta"),
                            score = s.optInt("score", 0),
                            commentsCount = s.optInt("commentsCount", 0),
                            evidenceLabel = EvidenceLabel.fromName(s.optString("evidenceLabel")),
                            checkedAtMillis = s.optLong("checkedAtMillis", System.currentTimeMillis()),
                        ),
                    )
                }
            }
        }

        val healthArr = obj.optJSONArray("providerHealth")
        val health = buildList {
            if (healthArr != null) {
                for (i in 0 until healthArr.length()) {
                    val h = healthArr.optJSONObject(i) ?: continue
                    add(
                        ProviderHealth(
                            providerName = h.optString("providerName"),
                            status = ProviderStatus.fromName(h.optString("status")),
                            detail = h.optString("detail"),
                            itemCount = h.optInt("itemCount", 0),
                            checkedAtMillis = h.optLong("checkedAtMillis", System.currentTimeMillis()),
                        ),
                    )
                }
            }
        }

        val remArr = obj.optJSONArray("remediationSteps")
        val remediations = buildList {
            if (remArr != null) {
                for (i in 0 until remArr.length()) {
                    val r = remArr.optJSONObject(i) ?: continue
                    add(
                        RemediationStep(
                            title = r.optString("title"),
                            detail = r.optString("detail"),
                            priority = r.optString("priority", "Recommended"),
                            actionUrl = r.optString("actionUrl"),
                        ),
                    )
                }
            }
        }

        return InvestigationResult(
            savedId = obj.optString("savedId").takeIf { it.isNotBlank() },
            query = obj.optString("query"),
            module = InvestigationModule.fromName(obj.optString("module")),
            modelTier = tier,
            photoVisualSummary = obj.optString("photoVisualSummary").takeIf { it.isNotBlank() },
            verdict = obj.optString("verdict"),
            executiveSummary = obj.optString("executiveSummary"),
            keyFacts = facts,
            pros = obj.optJSONArray("pros").toStrings(),
            cons = obj.optJSONArray("cons").toStrings(),
            followUpQueries = obj.optJSONArray("followUpQueries").toStrings(),
            sources = sources,
            providerHealth = health,
            remediationSteps = remediations,
            absenceDisclaimer = obj.optString("absenceDisclaimer").ifBlank { DEFAULT_ABSENCE_DISCLAIMER },
            checkedAtMillis = obj.optLong("checkedAtMillis", System.currentTimeMillis()),
            pinned = obj.optBoolean("pinned", false),
        )
    }

    private fun JSONArray?.toStrings(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }
    }
}
