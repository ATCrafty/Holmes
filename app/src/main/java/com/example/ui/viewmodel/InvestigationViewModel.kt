package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.SherlockAiEngine
import com.example.data.local.LocalSearchesStore
import com.example.data.model.InvestigationResult
import com.example.data.model.ResearchModelTier
import com.example.data.model.ResearchProgress
import com.example.data.model.SearchScope
import com.example.data.model.WebSource
import com.example.data.remote.WebInvestigationService
import com.example.notifications.ResearchNotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val TAG = "HolmesVM"
private const val MAX_TIER_BUDGET_MS = 600_000L // 10-minute deep research budget

sealed interface InvestigationUiState {
    data object Idle : InvestigationUiState

    data class Researching(
        val query: String,
        val tier: ResearchModelTier,
        val progress: ResearchProgress,
    ) : InvestigationUiState

    data class Success(val result: InvestigationResult) : InvestigationUiState
    data class Error(val query: String, val message: String) : InvestigationUiState
}

data class CrossExamineState(
    val question: String = "",
    val answer: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
)

class InvestigationViewModel(
    private val webService: WebInvestigationService = WebInvestigationService(),
    private val aiEngine: SherlockAiEngine = SherlockAiEngine(),
    private val localSearchesStore: LocalSearchesStore? = null,
    private val hasExternalConsentProvider: () -> Boolean = { true },
    private val hasAiConsentProvider: () -> Boolean = { true },
) : ViewModel() {

    private val _queryText = MutableStateFlow("")
    val queryText: StateFlow<String> = _queryText.asStateFlow()

    private val _selectedScope = MutableStateFlow(SearchScope.ALL)
    val selectedScope: StateFlow<SearchScope> = _selectedScope.asStateFlow()

    private val _selectedTier = MutableStateFlow(ResearchModelTier.PRO)
    val selectedTier: StateFlow<ResearchModelTier> = _selectedTier.asStateFlow()

    private val _selectedPhotoUri = MutableStateFlow<Uri?>(null)
    val selectedPhotoUri: StateFlow<Uri?> = _selectedPhotoUri.asStateFlow()

    private val _isTemporarySearch = MutableStateFlow(false)
    val isTemporarySearch: StateFlow<Boolean> = _isTemporarySearch.asStateFlow()

    private val _notificationsEnabled = MutableStateFlow(true)
    val notificationsEnabled: StateFlow<Boolean> = _notificationsEnabled.asStateFlow()

    private val _investigationState = MutableStateFlow<InvestigationUiState>(InvestigationUiState.Idle)
    val investigationState: StateFlow<InvestigationUiState> = _investigationState.asStateFlow()

    private val _crossExamineState = MutableStateFlow(CrossExamineState())
    val crossExamineState: StateFlow<CrossExamineState> = _crossExamineState.asStateFlow()

    private val _sessionHistory = MutableStateFlow<List<InvestigationResult>>(emptyList())
    val sessionHistory: StateFlow<List<InvestigationResult>> = _sessionHistory.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private var activeSearchJob: Job? = null
    private var activeFollowUpJob: Job? = null

    init {
        if (localSearchesStore != null) {
            viewModelScope.launch {
                val saved = localSearchesStore.load()
                if (saved.isNotEmpty() && _sessionHistory.value.isEmpty()) {
                    _sessionHistory.value = saved
                }
            }
        }
    }

    private fun persistLocalHistory() {
        val store = localSearchesStore ?: return
        val snapshot = _sessionHistory.value
        viewModelScope.launch { store.save(snapshot) }
    }

    fun updateQuery(newText: String) {
        _queryText.value = newText
    }

    fun selectScope(scope: SearchScope) {
        _selectedScope.value = scope
    }

    fun selectTier(tier: ResearchModelTier) {
        _selectedTier.value = tier
    }

    fun selectPhoto(uri: Uri?) {
        _selectedPhotoUri.value = uri
    }

    fun toggleTemporarySearch() {
        _isTemporarySearch.value = !_isTemporarySearch.value
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        _notificationsEnabled.value = enabled
    }

    fun showMessage(message: String) {
        _actionMessage.value = message
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun clearAllLocalHistory() {
        _sessionHistory.value = emptyList()
        _investigationState.value = InvestigationUiState.Idle
        viewModelScope.launch { localSearchesStore?.clearAll() }
    }

    fun renameSessionSearch(target: InvestigationResult, newTitle: String) {
        val clean = newTitle.trim().take(240)
        if (clean.isBlank()) return
        _sessionHistory.value = _sessionHistory.value.map { item ->
            if (item === target || item.query == target.query) item.copy(query = clean) else item
        }
        persistLocalHistory()
        val active = (_investigationState.value as? InvestigationUiState.Success)?.result
        if (active != null && active.query == target.query) {
            _investigationState.value = InvestigationUiState.Success(active.copy(query = clean))
            _queryText.value = clean
        }
    }

    fun deleteSessionSearch(target: InvestigationResult) {
        _sessionHistory.value = _sessionHistory.value.filterNot {
            it === target || it.query == target.query
        }
        persistLocalHistory()
    }

    fun investigate(
        context: Context,
        explicitQuery: String? = null,
        onAutoSave: (InvestigationResult) -> Unit = {},
    ) {
        if (!hasExternalConsentProvider()) {
            _actionMessage.value = "Enable External Provider Lookups in Setup or Sources before querying."
            return
        }

        val rawText = (explicitQuery ?: _queryText.value).trim()
        val photoUri = if (explicitQuery == null) _selectedPhotoUri.value else null

        if (rawText.isBlank() && photoUri == null) {
            _actionMessage.value = "Enter a query or capture/pick a photo to search."
            return
        }

        val scope = _selectedScope.value
        val tier = _selectedTier.value
        val temporarySnapshot = _isTemporarySearch.value
        val aiAllowed = hasAiConsentProvider()
        val totalWaves = when (tier) {
            ResearchModelTier.ALPHA -> 2
            ResearchModelTier.PRO -> 2
            ResearchModelTier.ULTRA -> 3
            ResearchModelTier.MAX -> 4
        }

        activeSearchJob?.cancel()
        activeFollowUpJob?.cancel()
        _crossExamineState.value = CrossExamineState()

        val initialLabel = rawText.ifBlank { "Photo Visual Search" }
        val progressMutex = Mutex()
        val accumulatedSources = mutableListOf<WebSource>()
        val logs = mutableListOf<String>()
        var activeQuery = initialLabel

        suspend fun pushProgress(
            fraction: Float,
            stageLabel: String,
            detail: String,
            wave: Int,
            logLine: String? = null,
        ) {
            progressMutex.withLock {
                if (!logLine.isNullOrBlank()) {
                    logs.add(logLine)
                    if (logs.size > 12) logs.removeAt(0)
                }
                val unique = accumulatedSources.distinctBy { it.url.lowercase().trimEnd('/') }
                val counts = unique.groupingBy { it.platform }.eachCount()
                _investigationState.value = InvestigationUiState.Researching(
                    query = activeQuery,
                    tier = tier,
                    progress = ResearchProgress(
                        fraction = fraction.coerceIn(0f, 1f),
                        stageLabel = stageLabel,
                        detail = detail,
                        currentWave = wave,
                        totalWaves = totalWaves,
                        sourcesFound = unique.size,
                        platformCounts = counts,
                        logEntries = logs.toList(),
                    ),
                )
            }
        }

        activeSearchJob = viewModelScope.launch {
            try {
                val runBlock: suspend () -> Unit = {
                    var photoSummary: String? = null
                    var alternateQueries = emptyList<String>()

                    if (photoUri != null) {
                        if (!aiAllowed) {
                            throw IllegalStateException("Photo analysis requires Gemini AI consent in Setup or Sources.")
                        }
                        pushProgress(
                            fraction = 0.06f,
                            stageLabel = "Analyzing Photo",
                            detail = "Extracting visual subjects, text, and entities…",
                            wave = 1,
                            logLine = "Inspecting photo via Gemini Vision",
                        )
                        val bitmap = decodeSampledBitmap(context, photoUri)
                            ?: throw IllegalStateException("Could not read selected image.")
                        val extraction = aiEngine.analyzePhotoForSearch(bitmap, rawText)
                        photoSummary = buildString {
                            append(extraction.visualSummary)
                            if (extraction.detectedTextOrHandles.isNotBlank()) {
                                append(" Detected text/handles: ${extraction.detectedTextOrHandles}")
                            }
                        }
                        activeQuery = rawText.ifBlank { extraction.primaryQuery }
                        _queryText.value = activeQuery
                        alternateQueries = extraction.alternateQueries
                        pushProgress(
                            fraction = 0.14f,
                            stageLabel = "Photo Indexed",
                            detail = "Mapped visual query: \"$activeQuery\"",
                            wave = 1,
                            logLine = "Visual target -> \"$activeQuery\"",
                        )
                    } else {
                        activeQuery = rawText
                        _queryText.value = activeQuery
                    }

                    val smartQueries = if (photoUri == null && aiAllowed) {
                        aiEngine.planSmartSearchQueries(activeQuery)
                    } else {
                        listOf(activeQuery)
                    }
                    val primaryCrawlQuery = smartQueries.firstOrNull() ?: activeQuery
                    val secondaryCrawlQueries = smartQueries.drop(1) + alternateQueries

                    if (primaryCrawlQuery != activeQuery) {
                        pushProgress(
                            fraction = 0.16f,
                            stageLabel = "Smart Query Planning",
                            detail = "Mapped search vectors: $primaryCrawlQuery",
                            wave = 1,
                            logLine = "Planned smart query -> \"$primaryCrawlQuery\"",
                        )
                    }

                    pushProgress(
                        fraction = 0.18f,
                        stageLabel = "Wave 1/$totalWaves • Clearnet Sweep",
                        detail = "Querying Wikipedia, Reddit, GitHub, forums & archives…",
                        wave = 1,
                        logLine = "Wave 1 started for \"$primaryCrawlQuery\"",
                    )

                    var wave1NodesDone = 0
                    val wave1Results = webService.searchWaveOne(
                        query = primaryCrawlQuery,
                        alternateQueries = secondaryCrawlQueries,
                        scope = scope,
                        tier = tier,
                        onNodeComplete = { nodeName, found ->
                            progressMutex.withLock {
                                accumulatedSources.addAll(found)
                                wave1NodesDone++
                            }
                            val frac = (0.20f + (wave1NodesDone * 0.025f)).coerceAtMost(0.46f)
                            pushProgress(
                                fraction = frac,
                                stageLabel = "Wave 1/$totalWaves • Crawling Sources",
                                detail = "Scanned $nodeName (${found.size} hits)",
                                wave = 1,
                                logLine = if (found.isNotEmpty()) {
                                    "✓ $nodeName: ${found.size} results"
                                } else {
                                    "• $nodeName: 0 matches"
                                },
                            )
                        },
                    )

                    if (secondaryCrawlQueries.isNotEmpty()) {
                        secondaryCrawlQueries.take(2).forEach { alt ->
                            val altResults = webService.searchDeepeningWave(
                                subQuery = alt,
                                scope = scope,
                                includeExtraArchives = tier.depthLevel >= 3,
                            )
                            progressMutex.withLock { accumulatedSources.addAll(altResults) }
                            pushProgress(
                                fraction = 0.50f,
                                stageLabel = "Cross-Search Pass",
                                detail = "Checked \"$alt\" (+${altResults.size} nodes)",
                                wave = 1,
                                logLine = "✓ \"$alt\": ${altResults.size} results",
                            )
                        }
                    }

                    if ((tier == ResearchModelTier.ULTRA || tier == ResearchModelTier.MAX) && aiAllowed) {
                        val subQueryCount = if (tier == ResearchModelTier.MAX) 4 else 2
                        pushProgress(
                            fraction = 0.54f,
                            stageLabel = "Wave 2/$totalWaves • Deep Vectors",
                            detail = "Generating $subQueryCount deep-dive research vectors…",
                            wave = 2,
                            logLine = "Deriving $subQueryCount deep-dive queries",
                        )
                        val subQueries = aiEngine.generateDeepWaveSubQueries(
                            query = activeQuery,
                            waveOneSources = wave1Results,
                            maxSubQueries = subQueryCount,
                        )
                        subQueries.forEachIndexed { idx, subQ ->
                            val wave2Results = webService.searchDeepeningWave(
                                subQuery = subQ,
                                scope = scope,
                                includeExtraArchives = true,
                                onNodeComplete = { nodeName, found ->
                                    if (found.isNotEmpty()) {
                                        progressMutex.withLock { accumulatedSources.addAll(found) }
                                    }
                                    val base = 0.56f + (idx * 0.05f)
                                    pushProgress(
                                        fraction = base.coerceAtMost(0.76f),
                                        stageLabel = "Wave 2/$totalWaves • Deep Crawl",
                                        detail = "Vector ${idx + 1}/${subQueries.size}: $nodeName",
                                        wave = 2,
                                        logLine = if (found.isNotEmpty()) {
                                            "✓ $nodeName: ${found.size} results"
                                        } else null,
                                    )
                                },
                            )
                            progressMutex.withLock { accumulatedSources.addAll(wave2Results) }
                        }
                    }

                    if (tier == ResearchModelTier.MAX && aiAllowed) {
                        pushProgress(
                            fraction = 0.78f,
                            stageLabel = "Wave 3/$totalWaves • Cross-Verification",
                            detail = "Verifying extracted entities, domains & archive leads…",
                            wave = 3,
                            logLine = "Wave 3 verification started",
                        )
                        val wave3Queries = aiEngine.generateDeepWaveSubQueries(
                            query = "$activeQuery verification criticism archive",
                            waveOneSources = accumulatedSources.take(16),
                            maxSubQueries = 2,
                        )
                        wave3Queries.forEachIndexed { idx, lead ->
                            val extra = webService.searchDeepeningWave(
                                subQuery = lead,
                                scope = scope,
                                includeExtraArchives = true,
                            )
                            progressMutex.withLock { accumulatedSources.addAll(extra) }
                            pushProgress(
                                fraction = 0.81f + (idx * 0.04f),
                                stageLabel = "Wave 3/$totalWaves • Deep Verification",
                                detail = "Verified \"$lead\" (+${extra.size} nodes)",
                                wave = 3,
                                logLine = "✓ Verification \"$lead\": ${extra.size} results",
                            )
                        }
                    }

                    val finalSources = webService.finalizeSources(accumulatedSources, tier)
                    val healthSnapshot = webService.snapshotProviderHealth()

                    pushProgress(
                        fraction = 0.90f,
                        stageLabel = "Wave $totalWaves/$totalWaves • Synthesis",
                        detail = "${tier.displayName} is preparing report from ${finalSources.size} sources…",
                        wave = totalWaves,
                        logLine = "Compiling ${finalSources.size} sources",
                    )

                    val synthesized = if (aiAllowed) {
                        runCatching {
                            aiEngine.synthesizeInvestigation(
                                query = activeQuery,
                                sources = finalSources,
                                tier = tier,
                                photoVisualSummary = photoSummary,
                            )
                        }.getOrElse { err ->
                            Log.w(TAG, "AI synthesis fallback activated: ${err.message}")
                            aiEngine.buildGroundedFallbackResult(
                                query = activeQuery,
                                sources = finalSources,
                                tier = tier,
                                photoVisualSummary = photoSummary,
                            )
                        }
                    } else {
                        aiEngine.buildGroundedFallbackResult(
                            query = activeQuery,
                            sources = finalSources,
                            tier = tier,
                            photoVisualSummary = photoSummary,
                        )
                    }

                    val result = synthesized.copy(providerHealth = healthSnapshot)
                    _investigationState.value = InvestigationUiState.Success(result)

                    if (!temporarySnapshot) {
                        _sessionHistory.value = listOf(result) +
                            _sessionHistory.value.filterNot { it.query.equals(result.query, ignoreCase = true) }.take(40)
                        persistLocalHistory()
                        onAutoSave(result)
                    }

                    if (_notificationsEnabled.value) {
                        ResearchNotificationHelper.notifyResearchComplete(
                            context = context.applicationContext,
                            query = result.query,
                            verdict = result.verdict,
                            tierName = tier.displayName,
                            sourceCount = result.sources.size,
                        )
                    }
                }

                if (tier == ResearchModelTier.MAX) {
                    withTimeout(MAX_TIER_BUDGET_MS) { runBlock() }
                } else {
                    runBlock()
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Research timed out", e)
                _investigationState.value = InvestigationUiState.Error(
                    query = activeQuery,
                    message = "${tier.displayName} reached its timeout limit. Try again or switch to Pro/Ultra.",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Research failed", e)
                _investigationState.value = InvestigationUiState.Error(
                    query = activeQuery,
                    message = e.localizedMessage ?: "Search failed. Check your connection and try again.",
                )
            }
        }
    }

    fun cancelResearch() {
        activeSearchJob?.cancel()
        _investigationState.value = InvestigationUiState.Idle
    }

    fun openResult(result: InvestigationResult) {
        activeSearchJob?.cancel()
        activeFollowUpJob?.cancel()
        _queryText.value = result.query
        _crossExamineState.value = CrossExamineState()
        _investigationState.value = InvestigationUiState.Success(result)
    }

    fun markCurrentAsSaved(savedId: String) {
        val current = (_investigationState.value as? InvestigationUiState.Success)?.result ?: return
        val updated = current.copy(savedId = savedId)
        _investigationState.value = InvestigationUiState.Success(updated)
        _sessionHistory.value = _sessionHistory.value.map {
            if (it.query == current.query) updated else it
        }
        persistLocalHistory()
    }

    fun clearSavedIdIfMatches(deletedId: String) {
        val current = (_investigationState.value as? InvestigationUiState.Success)?.result
        if (current?.savedId == deletedId) {
            _investigationState.value = InvestigationUiState.Success(current.copy(savedId = null))
        }
        _sessionHistory.value = _sessionHistory.value.map {
            if (it.savedId == deletedId) it.copy(savedId = null) else it
        }
        persistLocalHistory()
    }

    fun resetToHome() {
        activeSearchJob?.cancel()
        activeFollowUpJob?.cancel()
        _crossExamineState.value = CrossExamineState()
        _investigationState.value = InvestigationUiState.Idle
    }

    fun askFollowUp(question: String) {
        val current = (_investigationState.value as? InvestigationUiState.Success)?.result ?: return
        val trimmed = question.trim()
        if (trimmed.isBlank()) return

        activeFollowUpJob?.cancel()
        activeFollowUpJob = viewModelScope.launch {
            _crossExamineState.value = CrossExamineState(
                question = trimmed,
                answer = "",
                isLoading = true,
                error = null,
            )
            try {
                val finalAnswer = aiEngine.answerCrossExamination(
                    investigation = current,
                    followUpQuestion = trimmed,
                    onChunk = { partial ->
                        _crossExamineState.value = _crossExamineState.value.copy(
                            answer = partial,
                            isLoading = true,
                        )
                    },
                )
                if (finalAnswer.isBlank()) {
                    _crossExamineState.value = _crossExamineState.value.copy(
                        isLoading = false,
                        error = "Holmes AI returned an empty response.",
                    )
                } else {
                    _crossExamineState.value = _crossExamineState.value.copy(
                        answer = finalAnswer,
                        isLoading = false,
                        error = null,
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Follow-up timed out", e)
                _crossExamineState.value = _crossExamineState.value.copy(
                    isLoading = false,
                    error = "Follow-up timed out. Please try again.",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Follow-up failed", e)
                _crossExamineState.value = _crossExamineState.value.copy(
                    isLoading = false,
                    error = e.localizedMessage ?: "Could not answer follow-up.",
                )
            }
        }
    }

    private suspend fun decodeSampledBitmap(context: Context, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val maxDim = 1024
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }
}
