package com.example.data.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.model.DEFAULT_ABSENCE_DISCLAIMER
import com.example.data.model.EvidenceLabel
import com.example.data.model.InvestigationModule
import com.example.data.model.InvestigationResult
import com.example.data.model.KeyFact
import com.example.data.model.KeyFactCategory
import com.example.data.model.PhotoSearchExtraction
import com.example.data.model.ResearchModelTier
import com.example.data.model.WebSource
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

private const val TAG = "HolmesAiEngine"
private const val FALLBACK_TIMEOUT_MS = 45_000L
private const val GEMINI_REST_BASE = "https://generativelanguage.googleapis.com/v1beta/models"

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private val SYSTEM_PROMPT_TEXT = """
    You are Holmes 2.0, a privacy-first digital footprint, breach intelligence, and OSINT research engine.
    You synthesize retrieved evidence strictly grounded in real tool outputs (Wikipedia, Wikimedia Commons, Reddit, Bluesky, Mastodon, Hacker News, StackOverflow, GitHub, arXiv, OpenAlex, Internet Archive, NIST NVD, crt.sh, HIBP, DNS, and DuckDuckGo).
    Always cite retrieved source tags accurately (e.g., [W1], [R1], [S1], [F1], [G1], [A1], [O1], [B1], [N1]) and assign an explicit evidenceLabel to every keyFact:
    - CONFIRMED_BY_PROVIDER (for authoritative provider records such as NVD, crt.sh, HIBP, GitHub, Wikipedia)
    - REPORTED_BY_EXTERNAL_SOURCE (for community threads, blogs, forums, social posts)
    - UNVERIFIED_POSSIBLE_MATCH (for ambiguous or uncorroborated leads)
    Never fabricate breaches, URLs, dates, passwords, session tokens, private personal profiles, or claim failed/skipped sources succeeded.
    Always respect the principle that absence of a match in checked sources is not proof of safety.
""".trimIndent()

class SherlockAiEngine(
    private val geminiApiKeyProvider: () -> String = { "" },
    private val hasAiConsentProvider: () -> Boolean = { true },
    private val isFirebaseAvailable: () -> Boolean = {
        runCatching { FirebaseApp.getApps(FirebaseApp.getInstance().applicationContext).isNotEmpty() }
            .getOrDefault(false)
    },
) {

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(100, TimeUnit.SECONDS)
        .build()

    // region Firebase AI Logic lazy models (used when user links their own google-services.json without entering a standalone key)

    private val investigationSchema = Schema.obj(
        properties = mapOf(
            "verdict" to Schema.string(description = "Crisp 1-2 sentence direct grounded answer."),
            "executiveSummary" to Schema.string(description = "Detailed multi-paragraph synthesis strictly grounded in retrieved sources with inline citations."),
            "keyFacts" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "category" to Schema.enumeration(values = listOf("CORE_FACT", "CONSENSUS", "CAVEAT", "INSIGHT")),
                        "fact" to Schema.string(),
                        "sourceRef" to Schema.string(),
                        "evidenceLabel" to Schema.enumeration(
                            values = listOf(
                                "CONFIRMED_BY_PROVIDER",
                                "REPORTED_BY_EXTERNAL_SOURCE",
                                "UNVERIFIED_POSSIBLE_MATCH",
                            ),
                        ),
                    ),
                ),
            ),
            "pros" to Schema.array(items = Schema.string()),
            "cons" to Schema.array(items = Schema.string()),
            "followUpQueries" to Schema.array(items = Schema.string()),
        ),
    )

    private val queryPlannerSchema = Schema.obj(
        properties = mapOf("searchQueries" to Schema.array(items = Schema.string())),
    )

    private val queryExpansionSchema = Schema.obj(
        properties = mapOf("subQueries" to Schema.array(items = Schema.string())),
    )

    private val photoAnalysisSchema = Schema.obj(
        properties = mapOf(
            "visualSummary" to Schema.string(),
            "detectedTextOrHandles" to Schema.string(),
            "primaryQuery" to Schema.string(),
            "alternateQueries" to Schema.array(items = Schema.string()),
        ),
    )

    private val firebaseSystemPrompt = content { text(SYSTEM_PROMPT_TEXT) }

    private fun structuredConfig(level: ThinkingLevel, maxTokens: Int) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = investigationSchema
        maxOutputTokens = maxTokens
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val plannerModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = queryPlannerSchema
                maxOutputTokens = 512
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
        )
    }

    private val alphaModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = structuredConfig(ThinkingLevel.MINIMAL, 4096),
            systemInstruction = firebaseSystemPrompt,
        )
    }

    private val proModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(ThinkingLevel.LOW, 6144),
            systemInstruction = firebaseSystemPrompt,
        )
    }

    private val ultraModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(ThinkingLevel.MEDIUM, 8192),
            systemInstruction = firebaseSystemPrompt,
        )
    }

    private val maxModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(ThinkingLevel.HIGH, 8192),
            systemInstruction = firebaseSystemPrompt,
        )
    }

    private val fallbackStructuredModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = structuredConfig(ThinkingLevel.MINIMAL, 8192),
            systemInstruction = firebaseSystemPrompt,
        )
    }

    private val expansionModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = queryExpansionSchema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
        )
    }

    private val fallbackExpansionModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = queryExpansionSchema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
        )
    }

    private val photoVisionPrimaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = photoAnalysisSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
        )
    }

    private val photoVisionFallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = photoAnalysisSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
        )
    }

    private val primaryFollowUpModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
            systemInstruction = firebaseSystemPrompt,
        )
    }

    private val fallbackFollowUpModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
            systemInstruction = firebaseSystemPrompt,
        )
    }

    // endregion

    private fun resolveActiveApiKey(): String = geminiApiKeyProvider().trim()

    private fun ensureAiConfigured() {
        if (!hasAiConsentProvider()) {
            throw IllegalStateException(
                "AI synthesis consent is disabled. Enable Gemini AI consent in Setup or Account Menu to run AI synthesis.",
            )
        }
        if (resolveActiveApiKey().isBlank() && !isFirebaseAvailable()) {
            throw IllegalStateException(
                "Gemini API Key is not configured. Open Setup & APIs from the top-right account menu to enter your key.",
            )
        }
    }

    suspend fun planSmartSearchQueries(rawQuery: String): List<String> {
        val trimmed = rawQuery.trim()
        val looksConversational = trimmed.contains("?") ||
            trimmed.lowercase().startsWith("tell me") ||
            trimmed.lowercase().startsWith("what ") ||
            trimmed.lowercase().startsWith("how ") ||
            trimmed.lowercase().startsWith("why ") ||
            trimmed.lowercase().startsWith("list ") ||
            trimmed.lowercase().contains(".onion") ||
            trimmed.split(Regex("\\s+")).size >= 5
        if (!looksConversational) return listOf(trimmed)

        return try {
            val prompt =
                "Convert this user research question into 2 short, clean keyword search queries for Wikipedia, Reddit, GitHub, and web search APIs. Question: \"$trimmed\""
            val apiKey = resolveActiveApiKey()
            val raw = if (apiKey.isNotBlank()) {
                callRestGemini(
                    apiKey = apiKey,
                    primaryModel = "gemini-2.5-flash-lite",
                    fallbackModel = "gemini-2.5-flash",
                    promptText = prompt,
                    responseJsonSchema = queryPlannerRestSchema(),
                    maxTokens = 512,
                )
            } else if (isFirebaseAvailable()) {
                withTimeout(8_000L) {
                    val buf = StringBuilder()
                    plannerModel.generateContentStream(prompt).collect { chunk ->
                        buf.append(chunk.text.orEmpty())
                    }
                    buf.toString()
                }
            } else {
                return listOf(trimmed)
            }

            val planned = if (raw.isNotBlank()) {
                JSONObject(cleanJsonResponse(raw)).optJSONArray("searchQueries").toStringList().take(3)
            } else emptyList()
            planned.ifEmpty { listOf(trimmed) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Smart query planning skipped: ${e.message}")
            listOf(trimmed)
        }
    }

    suspend fun analyzePhotoForSearch(
        bitmap: Bitmap,
        optionalHint: String?,
    ): PhotoSearchExtraction {
        ensureAiConfigured()
        val hintText = optionalHint?.trim().takeIf { !it.isNullOrBlank() }
        val textInstructions = buildString {
            appendLine("Inspect this photo carefully to prepare a public clearnet web & media search.")
            if (hintText != null) {
                appendLine("User context hint: \"$hintText\"")
            }
            appendLine("Describe visible subjects, landmarks, products, logos, artwork, or readable text/OCR.")
            appendLine("Do not guess or fabricate private individuals' identities or private social accounts.")
            appendLine("Produce primaryQuery and up to 3 alternateQueries optimized for searching Wikipedia, Wikimedia Commons, Reddit, Bluesky, Mastodon, GitHub, and public archives.")
        }

        val apiKey = resolveActiveApiKey()
        val rawJson = if (apiKey.isNotBlank()) {
            callRestGemini(
                apiKey = apiKey,
                primaryModel = "gemini-2.5-flash",
                fallbackModel = "gemini-2.5-flash-lite",
                promptText = textInstructions,
                bitmap = bitmap,
                responseJsonSchema = photoAnalysisRestSchema(),
                maxTokens = 2048,
            )
        } else {
            val promptContent = content {
                image(bitmap)
                text(textInstructions)
            }
            runWithFallback(
                primary = photoVisionPrimaryModel,
                fallback = photoVisionFallbackModel,
                primaryTimeoutMs = 25_000L,
            ) { model ->
                val buf = StringBuilder()
                model.generateContentStream(promptContent).collect { chunk ->
                    buf.append(chunk.text.orEmpty())
                }
                buf.toString()
            }
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Photo analysis returned an empty response.")
        }

        val json = JSONObject(cleanJsonResponse(rawJson))
        val visualSummary = json.optString("visualSummary").trim()
            .ifBlank { "Visual subject extracted from selected photo." }
        val detectedText = json.optString("detectedTextOrHandles").trim()
        val primary = json.optString("primaryQuery").trim()
            .ifBlank { hintText ?: visualSummary.take(80) }
        val alternates = json.optJSONArray("alternateQueries").toStringList().take(3)

        return PhotoSearchExtraction(
            visualSummary = visualSummary,
            detectedTextOrHandles = detectedText,
            primaryQuery = primary,
            alternateQueries = alternates,
        )
    }

    suspend fun generateDeepWaveSubQueries(
        query: String,
        waveOneSources: List<WebSource>,
        maxSubQueries: Int = 4,
    ): List<String> {
        return try {
            val sourcePreview = waveOneSources.take(12).joinToString("\n") {
                "- [${it.platform.displayName}] ${it.title}: ${it.snippet.take(120)}"
            }
            val prompt = buildString {
                appendLine("Primary query: \"$query\"")
                if (sourcePreview.isNotBlank()) {
                    appendLine("Wave 1 findings preview:")
                    appendLine(sourcePreview)
                }
                appendLine("Generate $maxSubQueries distinct, focused search queries to investigate deeper angles, technical evidence, controversies, security advisories, or related archives.")
            }

            val apiKey = resolveActiveApiKey()
            val raw = if (apiKey.isNotBlank()) {
                callRestGemini(
                    apiKey = apiKey,
                    primaryModel = "gemini-2.5-flash",
                    fallbackModel = "gemini-2.5-flash-lite",
                    promptText = prompt,
                    responseJsonSchema = queryExpansionRestSchema(),
                    maxTokens = 1024,
                )
            } else if (isFirebaseAvailable()) {
                runWithFallback(
                    primary = expansionModel,
                    fallback = fallbackExpansionModel,
                    primaryTimeoutMs = 20_000L,
                ) { model ->
                    val buf = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        buf.append(chunk.text.orEmpty())
                    }
                    buf.toString()
                }
            } else {
                return emptyList()
            }

            if (raw.isBlank()) return emptyList()
            JSONObject(cleanJsonResponse(raw)).optJSONArray("subQueries").toStringList().take(maxSubQueries)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Deep wave query expansion skipped: ${e.message}")
            emptyList()
        }
    }

    suspend fun synthesizeInvestigation(
        query: String,
        sources: List<WebSource>,
        tier: ResearchModelTier,
        photoVisualSummary: String? = null,
    ): InvestigationResult {
        ensureAiConfigured()
        val evidenceDossier = buildEvidencePrompt(query, sources, tier, photoVisualSummary)

        val apiKey = resolveActiveApiKey()
        val jsonString = if (apiKey.isNotBlank()) {
            val (primaryRest, fallbackRest, maxTokens) = when (tier) {
                ResearchModelTier.ALPHA -> Triple("gemini-2.5-flash-lite", "gemini-2.5-flash", 4096)
                ResearchModelTier.PRO -> Triple("gemini-2.5-flash", "gemini-2.5-flash-lite", 6144)
                ResearchModelTier.ULTRA -> Triple("gemini-2.5-flash", "gemini-2.5-flash-lite", 8192)
                ResearchModelTier.MAX -> Triple("gemini-2.5-pro", "gemini-2.5-flash", 8192)
            }
            callRestGemini(
                apiKey = apiKey,
                primaryModel = primaryRest,
                fallbackModel = fallbackRest,
                promptText = evidenceDossier,
                systemInstruction = SYSTEM_PROMPT_TEXT,
                responseJsonSchema = investigationRestSchema(),
                maxTokens = maxTokens,
            )
        } else {
            val (primary, primaryTimeoutMs) = when (tier) {
                ResearchModelTier.ALPHA -> alphaModel to 25_000L
                ResearchModelTier.PRO -> proModel to 35_000L
                ResearchModelTier.ULTRA -> ultraModel to 50_000L
                ResearchModelTier.MAX -> maxModel to 90_000L
            }
            runWithFallback(
                primary = primary,
                fallback = fallbackStructuredModel,
                primaryTimeoutMs = primaryTimeoutMs,
            ) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(evidenceDossier).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Holmes AI returned an empty response.")
        }

        val json = JSONObject(cleanJsonResponse(jsonString))
        val verdict = json.optString("verdict").trim()
            .ifBlank { "Research completed across ${sources.size} sources." }
        val executiveSummary = json.optString("executiveSummary").trim()
            .ifBlank { verdict }

        val factsArray = json.optJSONArray("keyFacts")
        val keyFacts = buildList {
            if (factsArray != null) {
                for (i in 0 until factsArray.length()) {
                    val obj = factsArray.optJSONObject(i) ?: continue
                    val factText = obj.optString("fact").trim()
                    if (factText.isNotBlank()) {
                        add(
                            KeyFact(
                                category = KeyFactCategory.fromName(obj.optString("category")),
                                fact = factText,
                                sourceRef = obj.optString("sourceRef").trim().ifBlank { "Retrieved Sources" },
                                evidenceLabel = EvidenceLabel.fromName(obj.optString("evidenceLabel")),
                            ),
                        )
                    }
                }
            }
        }

        return InvestigationResult(
            query = query,
            module = InvestigationModule.FOOTPRINT_OSINT,
            modelTier = tier,
            photoVisualSummary = photoVisualSummary,
            verdict = verdict,
            executiveSummary = executiveSummary,
            keyFacts = keyFacts,
            pros = json.optJSONArray("pros").toStringList(),
            cons = json.optJSONArray("cons").toStringList(),
            followUpQueries = json.optJSONArray("followUpQueries").toStringList(),
            sources = sources,
            absenceDisclaimer = DEFAULT_ABSENCE_DISCLAIMER,
            checkedAtMillis = System.currentTimeMillis(),
        )
    }

    fun buildGroundedFallbackResult(
        query: String,
        sources: List<WebSource>,
        tier: ResearchModelTier,
        module: InvestigationModule = InvestigationModule.FOOTPRINT_OSINT,
        photoVisualSummary: String? = null,
    ): InvestigationResult {
        val verdict = if (sources.isEmpty()) {
            "0 live matches returned from checked sources for \"$query\"."
        } else {
            "Collected ${sources.size} verifiable source record(s) across ${sources.map { it.platform.displayName }.distinct().size} platform(s) (AI synthesis bypassed)."
        }
        val facts = sources.take(8).map { src ->
            KeyFact(
                category = KeyFactCategory.CORE_FACT,
                fact = "${src.title}: ${src.snippet.take(180)}",
                sourceRef = "[${src.refId}] ${src.platform.displayName}",
                evidenceLabel = src.evidenceLabel,
            )
        }
        return InvestigationResult(
            query = query,
            module = module,
            modelTier = tier,
            photoVisualSummary = photoVisualSummary,
            verdict = verdict,
            executiveSummary = "Grounded evidence summary generated directly from retrieved sources without external AI synthesis.",
            keyFacts = facts,
            pros = emptyList(),
            cons = listOf(DEFAULT_ABSENCE_DISCLAIMER),
            followUpQueries = emptyList(),
            sources = sources,
            absenceDisclaimer = DEFAULT_ABSENCE_DISCLAIMER,
            checkedAtMillis = System.currentTimeMillis(),
        )
    }

    suspend fun answerCrossExamination(
        investigation: InvestigationResult,
        followUpQuestion: String,
        onChunk: (String) -> Unit,
    ): String {
        ensureAiConfigured()
        val prompt = buildString {
            appendLine("Investigation Query: ${investigation.query}")
            appendLine("Model Tier: ${investigation.modelTier.displayName}")
            if (!investigation.photoVisualSummary.isNullOrBlank()) {
                appendLine("Photo Context: ${investigation.photoVisualSummary}")
            }
            appendLine("Previous Summary: ${investigation.executiveSummary}")
            appendLine("Sources:")
            investigation.sources.take(20).forEach { src ->
                appendLine("[${src.refId}] (${src.platform.displayName}) ${src.title}: ${src.snippet}")
                if (src.topComments.isNotEmpty()) {
                    appendLine("  Top comments: ${src.topComments.joinToString(" | ")}")
                }
            }
            appendLine()
            appendLine("User follow-up question: $followUpQuestion")
            appendLine("Answer clearly in 1-2 short paragraphs, citing [R1]/[W1]/[S1]/[F1]/[A1]/[O1] tags where applicable.")
        }

        val apiKey = resolveActiveApiKey()
        if (apiKey.isNotBlank()) {
            val answer = callRestGemini(
                apiKey = apiKey,
                primaryModel = "gemini-2.5-flash",
                fallbackModel = "gemini-2.5-flash-lite",
                promptText = prompt,
                systemInstruction = SYSTEM_PROMPT_TEXT,
                maxTokens = 2048,
            )
            onChunk(answer)
            return answer
        }

        return runWithFallback(
            primary = primaryFollowUpModel,
            fallback = fallbackFollowUpModel,
            primaryTimeoutMs = 25_000L,
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    // region Gemini Developer REST API (uses user-supplied key from SetupScreen)

    private suspend fun callRestGemini(
        apiKey: String,
        primaryModel: String,
        fallbackModel: String,
        promptText: String,
        systemInstruction: String? = null,
        bitmap: Bitmap? = null,
        responseJsonSchema: JSONObject? = null,
        maxTokens: Int = 4096,
    ): String = withContext(Dispatchers.IO) {
        try {
            executeRestRequest(
                apiKey = apiKey,
                modelName = primaryModel,
                promptText = promptText,
                systemInstruction = systemInstruction,
                bitmap = bitmap,
                responseJsonSchema = responseJsonSchema,
                maxTokens = maxTokens,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: RestTransientException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary REST model $primaryModel transient issue (${e.message}); trying $fallbackModel")
            executeRestRequest(
                apiKey = apiKey,
                modelName = fallbackModel,
                promptText = promptText,
                systemInstruction = systemInstruction,
                bitmap = bitmap,
                responseJsonSchema = responseJsonSchema,
                maxTokens = maxTokens,
            )
        }
    }

    private fun executeRestRequest(
        apiKey: String,
        modelName: String,
        promptText: String,
        systemInstruction: String?,
        bitmap: Bitmap?,
        responseJsonSchema: JSONObject?,
        maxTokens: Int,
    ): String {
        val parts = JSONArray()
        if (bitmap != null) {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
            val b64 = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", b64),
                ),
            )
        }
        parts.put(JSONObject().put("text", promptText))

        val bodyJson = JSONObject().apply {
            if (!systemInstruction.isNullOrBlank()) {
                put(
                    "system_instruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction))),
                )
            }
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", parts),
                ),
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("maxOutputTokens", maxTokens)
                    if (responseJsonSchema != null) {
                        put("responseMimeType", "application/json")
                        put("responseSchema", responseJsonSchema)
                    }
                },
            )
        }

        val url = "$GEMINI_REST_BASE/$modelName:generateContent"
        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                val display = errMsg.ifBlank { "HTTP ${response.code}" }
                if (response.code == 429 || response.code == 503 || response.code == 504 || response.code == 408) {
                    throw RestTransientException(display)
                }
                if (response.code == 400 || response.code == 401 || response.code == 403) {
                    throw IllegalStateException("Gemini API key error (${response.code}): $display")
                }
                throw IllegalStateException("Gemini API error (${response.code}): $display")
            }

            val root = JSONObject(raw)
            val candidates = root.optJSONArray("candidates")
                ?: throw IllegalStateException("Gemini returned no candidates.")
            val first = candidates.optJSONObject(0)
                ?: throw IllegalStateException("Gemini returned empty candidate.")
            val resParts = first.optJSONObject("content")?.optJSONArray("parts")
            val text = buildString {
                if (resParts != null) {
                    for (i in 0 until resParts.length()) {
                        append(resParts.optJSONObject(i)?.optString("text").orEmpty())
                    }
                }
            }.trim()
            if (text.isBlank()) {
                throw IllegalStateException("Gemini returned blank text.")
            }
            return text
        }
    }

    private fun queryPlannerRestSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put(
            "properties",
            JSONObject().put(
                "searchQueries",
                JSONObject()
                    .put("type", "ARRAY")
                    .put("items", JSONObject().put("type", "STRING")),
            ),
        )
        put("required", JSONArray(listOf("searchQueries")))
    }

    private fun queryExpansionRestSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put(
            "properties",
            JSONObject().put(
                "subQueries",
                JSONObject()
                    .put("type", "ARRAY")
                    .put("items", JSONObject().put("type", "STRING")),
            ),
        )
        put("required", JSONArray(listOf("subQueries")))
    }

    private fun photoAnalysisRestSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put(
            "properties",
            JSONObject()
                .put("visualSummary", JSONObject().put("type", "STRING"))
                .put("detectedTextOrHandles", JSONObject().put("type", "STRING"))
                .put("primaryQuery", JSONObject().put("type", "STRING"))
                .put(
                    "alternateQueries",
                    JSONObject()
                        .put("type", "ARRAY")
                        .put("items", JSONObject().put("type", "STRING")),
                ),
        )
        put("required", JSONArray(listOf("visualSummary", "detectedTextOrHandles", "primaryQuery", "alternateQueries")))
    }

    private fun investigationRestSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        val factSchema = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put(
                        "category",
                        JSONObject()
                            .put("type", "STRING")
                            .put("enum", JSONArray(listOf("CORE_FACT", "CONSENSUS", "CAVEAT", "INSIGHT"))),
                    )
                    .put("fact", JSONObject().put("type", "STRING"))
                    .put("sourceRef", JSONObject().put("type", "STRING"))
                    .put(
                        "evidenceLabel",
                        JSONObject()
                            .put("type", "STRING")
                            .put(
                                "enum",
                                JSONArray(
                                    listOf(
                                        "CONFIRMED_BY_PROVIDER",
                                        "REPORTED_BY_EXTERNAL_SOURCE",
                                        "UNVERIFIED_POSSIBLE_MATCH",
                                    ),
                                ),
                            ),
                    ),
            )
            .put("required", JSONArray(listOf("category", "fact", "sourceRef", "evidenceLabel")))

        put(
            "properties",
            JSONObject()
                .put("verdict", JSONObject().put("type", "STRING"))
                .put("executiveSummary", JSONObject().put("type", "STRING"))
                .put("keyFacts", JSONObject().put("type", "ARRAY").put("items", factSchema))
                .put("pros", JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "STRING")))
                .put("cons", JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "STRING")))
                .put(
                    "followUpQueries",
                    JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "STRING")),
                ),
        )
        put(
            "required",
            JSONArray(listOf("verdict", "executiveSummary", "keyFacts", "pros", "cons", "followUpQueries")),
        )
    }

    private fun cleanJsonResponse(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("```")) {
            trimmed.removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
        } else {
            trimmed
        }
    }

    private class RestTransientException(message: String) : Exception(message)

    // endregion

    private fun buildEvidencePrompt(
        query: String,
        sources: List<WebSource>,
        tier: ResearchModelTier,
        photoVisualSummary: String?,
    ): String = buildString {
        appendLine("Research Mode: ${tier.displayName} (${tier.depthLabel})")
        appendLine("User Query: \"$query\"")
        if (!photoVisualSummary.isNullOrBlank()) {
            appendLine("Photo Visual Context: $photoVisualSummary")
        }
        val maxSourcesInPrompt = when (tier) {
            ResearchModelTier.ALPHA -> 12
            ResearchModelTier.PRO -> 20
            ResearchModelTier.ULTRA -> 30
            ResearchModelTier.MAX -> 48
        }
        if (sources.isEmpty()) {
            appendLine("Retrieved 0 live clearnet sources for the exact query string.")
            appendLine("Answer the user's question directly and thoughtfully using established factual public knowledge (e.g., if asked about well-known legitimate .onion websites or technical concepts, list verified documented examples with clear context), and clearly note that live clearnet indexes returned no direct matches.")
        } else {
            appendLine("Retrieved ${sources.size} live clearnet sources:")
            appendLine()
            sources.take(maxSourcesInPrompt).forEach { src ->
                appendLine("### [${src.refId}] ${src.platform.displayName} — ${src.title}")
                appendLine("Meta: ${src.meta} | Score: ${src.score} | Comments: ${src.commentsCount}")
                appendLine("URL: ${src.url}")
                appendLine("Excerpt: ${src.snippet}")
                if (src.topComments.isNotEmpty()) {
                    appendLine("Community comments:")
                    src.topComments.forEachIndexed { idx, comment ->
                        appendLine("  ${idx + 1}. $comment")
                    }
                }
                appendLine()
            }
            if (tier == ResearchModelTier.MAX || tier == ResearchModelTier.ULTRA) {
                appendLine("Provide thorough cross-source synthesis, answer every part of the user's request directly, highlight nuances/contradictions, and extract up to 10 high-signal keyFacts.")
            } else {
                appendLine("Answer the user's query directly and extract verdict, executiveSummary, 5-6 keyFacts, pros, cons, and 3 followUpQueries.")
            }
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${primaryTimeoutMs}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { i ->
            optString(i).trim().ifBlank { null }
        }
    }
}
