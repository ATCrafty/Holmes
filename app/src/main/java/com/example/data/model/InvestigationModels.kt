package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp

const val DEFAULT_ABSENCE_DISCLAIMER =
    "Absence of a match in checked sources is not proof of safety: exposures may exist in unchecked, private, or unindexed sources."

enum class EvidenceLabel(val displayName: String, val shortCode: String) {
    CONFIRMED_BY_PROVIDER("Confirmed by provider", "CONFIRMED"),
    REPORTED_BY_EXTERNAL_SOURCE("Reported by an external source", "REPORTED"),
    UNVERIFIED_POSSIBLE_MATCH("Unverified / possible match", "POSSIBLE");

    companion object {
        fun fromName(raw: String?): EvidenceLabel =
            entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) ||
                    it.displayName.equals(raw, ignoreCase = true)
            } ?: REPORTED_BY_EXTERNAL_SOURCE
    }
}

enum class InvestigationModule(
    val title: String,
    val subtitle: String,
    val minimumInputHint: String,
) {
    BREACH_MONITOR(
        title = "Breach Monitor",
        subtitle = "Check email exposure via HIBP & verify password hashes safely via k-Anonymity",
        minimumInputHint = "Your email address or passphrase",
    ),
    DATA_BROKERS(
        title = "Data Brokers",
        subtitle = "Directory of credit bureaus, aggregators & people-search opt-out links",
        minimumInputHint = "Broker name, region, or data type",
    ),
    API_AUDIT(
        title = "API & Secret Audit",
        subtitle = "Audit authorized GitHub repos for exposed secret alerts & risky files",
        minimumInputHint = "Authorized repo (owner/repo)",
    ),
    DOMAIN_INTEL(
        title = "Domain Intel",
        subtitle = "Inspect DNS records, Certificate Transparency logs & public NVD CVEs",
        minimumInputHint = "Domain name (e.g., example.com)",
    ),
    FOOTPRINT_OSINT(
        title = "Footprint & Web OSINT",
        subtitle = "Cross-search public social networks, forums, archives & photo leads",
        minimumInputHint = "Name, handle, topic, or photo",
    ),
    SECURITY_FEED(
        title = "Security Feed",
        subtitle = "Search NIST NVD advisories, severity ratings & mitigation references",
        minimumInputHint = "Product, software, or CVE ID",
    );

    companion object {
        fun fromName(raw: String?): InvestigationModule =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FOOTPRINT_OSINT
    }
}

enum class ProviderStatus(val label: String) {
    OK("Healthy"),
    NO_MATCH("Checked • 0 matches"),
    KEY_REQUIRED("API key required"),
    RATE_LIMITED("Rate limited"),
    TIMEOUT("Timed out"),
    FAILED("Request failed"),
    SKIPPED("Not selected");

    companion object {
        fun fromName(raw: String?): ProviderStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OK
    }
}

data class ProviderHealth(
    val providerName: String,
    val status: ProviderStatus,
    val detail: String = "",
    val itemCount: Int = 0,
    val checkedAtMillis: Long = System.currentTimeMillis(),
)

enum class BrokerCategory(val displayName: String) {
    CREDIT_BUREAU("Credit Bureau"),
    ENTERPRISE_AGGREGATOR("Enterprise Data Broker"),
    PEOPLE_SEARCH_BROKER("Consumer People-Search Broker"),
}

data class DataBrokerEntry(
    val id: String,
    val name: String,
    val category: BrokerCategory,
    val description: String,
    val dataCategories: List<String>,
    val regions: String,
    val privacyPolicyUrl: String,
    val optOutUrl: String,
    val hasAutomatedIntegration: Boolean = false,
    val verificationNote: String = "Directory reference only — not automatically scanned.",
)

data class BreachFinding(
    val name: String,
    val title: String,
    val domain: String,
    val breachDate: String,
    val pwnCount: Long,
    val dataClasses: List<String>,
    val description: String,
    val isVerified: Boolean,
    val evidenceLabel: EvidenceLabel,
    val sourceUrl: String,
    val checkedAtMillis: Long = System.currentTimeMillis(),
)

data class PasswordExposureResult(
    val prefixHex: String,
    val isExposed: Boolean,
    val occurrenceCount: Long,
    val checkedAtMillis: Long = System.currentTimeMillis(),
    val statusMessage: String,
    val errorMessage: String? = null,
)

data class SecretAuditFinding(
    val repository: String,
    val filePath: String,
    val ruleName: String,
    val severity: String,
    val state: String,
    val guidance: String,
    val evidenceLabel: EvidenceLabel,
    val sourceUrl: String,
    val checkedAtMillis: Long = System.currentTimeMillis(),
)

data class DomainDnsRecord(
    val recordType: String,
    val value: String,
    val ttlSeconds: Int,
)

data class DomainIntelReport(
    val domain: String,
    val dnsRecords: List<DomainDnsRecord>,
    val ctSubdomains: List<String>,
    val relatedCves: List<WebSource>,
    val providerHealth: List<ProviderHealth>,
    val checkedAtMillis: Long = System.currentTimeMillis(),
)

data class RemediationStep(
    val title: String,
    val detail: String,
    val priority: String = "Recommended",
    val actionUrl: String = "",
)

data class AuditEvent(
    val id: String,
    val action: String,
    val provider: String,
    val outcome: String,
    val timestampMillis: Long = System.currentTimeMillis(),
)

enum class ResearchModelTier(
    val displayName: String,
    val shortName: String,
    val depthLabel: String,
    val description: String,
    val depthLevel: Int,
) {
    ALPHA(
        displayName = "Deep Search V1 Alpha",
        shortName = "Alpha",
        depthLabel = "FAST",
        description = "Fast clearnet sweep across core web and social indexes",
        depthLevel = 1,
    ),
    PRO(
        displayName = "Deep Search V1 Pro",
        shortName = "Pro",
        depthLabel = "MEDIUM",
        description = "Multi-platform scan with Reddit, Bluesky & forum threads",
        depthLevel = 2,
    ),
    ULTRA(
        displayName = "Deep Search V1 Ultra",
        shortName = "Ultra",
        depthLabel = "DEEP",
        description = "Broad clearnet, academic, code & public archive sweep",
        depthLevel = 3,
    ),
    MAX(
        displayName = "Deep Search V1 Max",
        shortName = "Max",
        depthLabel = "MAX DEPTH",
        description = "Multi-wave recursive crawl across deepest public indexes (up to 10 min budget)",
        depthLevel = 4,
    ),
}

enum class SourcePlatform(val displayName: String, val badgeCode: String) {
    REDDIT("Reddit", "R"),
    SOCIAL("Social", "S"),
    WIKIPEDIA("Wiki & Commons", "W"),
    FORUM("Forums", "F"),
    QA("Q&A", "Q"),
    GITHUB("GitHub", "G"),
    ARCHIVE("Deep Archive", "A"),
    SECURITY("OSINT & CVE", "O"),
    BREACH("Breach Intel", "B"),
    DNS("DNS & CT", "N"),
    WEB("Open Web", "D");

    companion object {
        fun fromName(raw: String?): SourcePlatform =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: WEB
    }
}

enum class SearchScope(val label: String) {
    ALL("All"),
    SOCIAL("Social & Reddit"),
    WIKIPEDIA("Wiki & Media"),
    FORUMS("Forums & Code"),
    DEEP_ARCHIVE("Deep Archives & OSINT"),
}

enum class KeyFactCategory(val label: String) {
    CORE_FACT("Core Fact"),
    CONSENSUS("Consensus"),
    CAVEAT("Caveat"),
    INSIGHT("Insight");

    companion object {
        fun fromName(raw: String?): KeyFactCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CORE_FACT
    }
}

data class ResearchProgress(
    val fraction: Float = 0f,
    val stageLabel: String = "",
    val detail: String = "",
    val currentWave: Int = 1,
    val totalWaves: Int = 1,
    val sourcesFound: Int = 0,
    val platformCounts: Map<SourcePlatform, Int> = emptyMap(),
    val logEntries: List<String> = emptyList(),
)

data class PhotoSearchExtraction(
    val visualSummary: String,
    val detectedTextOrHandles: String,
    val primaryQuery: String,
    val alternateQueries: List<String>,
)

@Keep
data class WebSource(
    val refId: String = "",
    val title: String = "",
    val url: String = "",
    val platform: SourcePlatform = SourcePlatform.WEB,
    val snippet: String = "",
    val meta: String = "",
    val score: Int = 0,
    val commentsCount: Int = 0,
    val topComments: List<String> = emptyList(),
    val evidenceLabel: EvidenceLabel = EvidenceLabel.REPORTED_BY_EXTERNAL_SOURCE,
    val checkedAtMillis: Long = System.currentTimeMillis(),
) {
    fun toMap(): Map<String, Any> = mapOf(
        "refId" to refId.take(16),
        "title" to title.take(240),
        "url" to url.take(500),
        "platform" to platform.name,
        "snippet" to snippet.take(500),
        "meta" to meta.take(120),
        "score" to score,
        "commentsCount" to commentsCount,
    )

    companion object {
        fun fromMap(map: Map<*, *>): WebSource = WebSource(
            refId = (map["refId"] as? String).orEmpty(),
            title = (map["title"] as? String).orEmpty(),
            url = (map["url"] as? String).orEmpty(),
            platform = SourcePlatform.fromName(map["platform"] as? String),
            snippet = (map["snippet"] as? String).orEmpty(),
            meta = (map["meta"] as? String).orEmpty(),
            score = (map["score"] as? Number)?.toInt() ?: 0,
            commentsCount = (map["commentsCount"] as? Number)?.toInt() ?: 0,
        )
    }
}

@Keep
data class KeyFact(
    val category: KeyFactCategory = KeyFactCategory.CORE_FACT,
    val fact: String = "",
    val sourceRef: String = "",
    val evidenceLabel: EvidenceLabel = EvidenceLabel.REPORTED_BY_EXTERNAL_SOURCE,
) {
    fun toMap(): Map<String, Any> = mapOf(
        "category" to category.name,
        "fact" to fact.take(450),
        "sourceRef" to sourceRef.take(80),
    )

    companion object {
        fun fromMap(map: Map<*, *>): KeyFact = KeyFact(
            category = KeyFactCategory.fromName(map["category"] as? String),
            fact = (map["fact"] as? String).orEmpty(),
            sourceRef = (map["sourceRef"] as? String).orEmpty(),
        )
    }
}

data class InvestigationResult(
    val savedId: String? = null,
    val query: String,
    val module: InvestigationModule = InvestigationModule.FOOTPRINT_OSINT,
    val modelTier: ResearchModelTier = ResearchModelTier.PRO,
    val photoVisualSummary: String? = null,
    val verdict: String,
    val executiveSummary: String,
    val keyFacts: List<KeyFact>,
    val pros: List<String>,
    val cons: List<String>,
    val followUpQueries: List<String>,
    val sources: List<WebSource>,
    val providerHealth: List<ProviderHealth> = emptyList(),
    val remediationSteps: List<RemediationStep> = emptyList(),
    val absenceDisclaimer: String = DEFAULT_ABSENCE_DISCLAIMER,
    val checkedAtMillis: Long = System.currentTimeMillis(),
    val pinned: Boolean = false,
    val createdAt: Timestamp? = null,
)

@Keep
data class SavedInvestigation(
    val id: String = "",
    val userId: String = "",
    val query: String = "",
    val verdict: String = "",
    val executiveSummary: String = "",
    val keyFacts: List<KeyFact> = emptyList(),
    val pros: List<String> = emptyList(),
    val cons: List<String> = emptyList(),
    val followUpQueries: List<String> = emptyList(),
    val sources: List<WebSource> = emptyList(),
    val sourceCount: Int = 0,
    val pinned: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
) {
    fun toInvestigationResult(): InvestigationResult = InvestigationResult(
        savedId = id,
        query = query,
        verdict = verdict,
        executiveSummary = executiveSummary,
        keyFacts = keyFacts,
        pros = pros,
        cons = cons,
        followUpQueries = followUpQueries,
        sources = sources,
        pinned = pinned,
        createdAt = createdAt ?: updatedAt,
    )
}
