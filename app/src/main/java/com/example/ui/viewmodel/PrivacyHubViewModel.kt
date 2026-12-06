package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AuditLogStore
import com.example.data.local.DataBrokerCatalog
import com.example.data.local.SetupPreferences
import com.example.data.model.AuditEvent
import com.example.data.model.BreachFinding
import com.example.data.model.BrokerCategory
import com.example.data.model.DEFAULT_ABSENCE_DISCLAIMER
import com.example.data.model.DataBrokerEntry
import com.example.data.model.DomainIntelReport
import com.example.data.model.EvidenceLabel
import com.example.data.model.InvestigationModule
import com.example.data.model.InvestigationResult
import com.example.data.model.KeyFact
import com.example.data.model.KeyFactCategory
import com.example.data.model.PasswordExposureResult
import com.example.data.model.ProviderHealth
import com.example.data.model.ProviderStatus
import com.example.data.model.RemediationStep
import com.example.data.model.ResearchModelTier
import com.example.data.model.SecretAuditFinding
import com.example.data.model.SourcePlatform
import com.example.data.model.WebSource
import com.example.data.remote.DomainIntelService
import com.example.data.remote.GitHubAuditService
import com.example.data.remote.HibpBreachService
import com.example.notifications.ResearchNotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PrivacyHubUiState(
    val selectedModule: InvestigationModule = InvestigationModule.BREACH_MONITOR,
    val isScanningBreach: Boolean = false,
    val emailFindings: List<BreachFinding> = emptyList(),
    val emailHealth: ProviderHealth? = null,
    val breachCatalogue: List<BreachFinding> = emptyList(),
    val catalogueHealth: ProviderHealth? = null,
    val isCheckingPassword: Boolean = false,
    val passwordResult: PasswordExposureResult? = null,
    val brokerCategory: BrokerCategory? = null,
    val brokerResults: List<DataBrokerEntry> = DataBrokerCatalog.entries,
    val isAuditingRepo: Boolean = false,
    val secretFindings: List<SecretAuditFinding> = emptyList(),
    val secretHealth: List<ProviderHealth> = emptyList(),
    val auditedRepoSlug: String = "",
    val isInspectingDomain: Boolean = false,
    val domainReport: DomainIntelReport? = null,
    val securityFeedCves: List<WebSource> = emptyList(),
    val securityFeedHealth: ProviderHealth? = null,
    val isLoadingFeed: Boolean = false,
    val auditEvents: List<AuditEvent> = emptyList(),
    val allProviderHealth: List<ProviderHealth> = emptyList(),
)

class PrivacyHubViewModel(
    private val setupPreferences: SetupPreferences,
    private val auditLogStore: AuditLogStore,
    private val hibpService: HibpBreachService = HibpBreachService(),
    private val gitHubAuditService: GitHubAuditService = GitHubAuditService(),
    private val domainIntelService: DomainIntelService = DomainIntelService(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(PrivacyHubUiState())
    val uiState: StateFlow<PrivacyHubUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val events = auditLogStore.load()
            _uiState.value = _uiState.value.copy(auditEvents = events)
        }
    }

    fun selectModule(module: InvestigationModule) {
        _uiState.value = _uiState.value.copy(selectedModule = module)
    }

    fun filterBrokers(query: String, category: BrokerCategory?) {
        _uiState.value = _uiState.value.copy(
            brokerCategory = category,
            brokerResults = DataBrokerCatalog.search(query, category),
        )
    }

    private fun recordHealthAndAudit(
        action: String,
        healthItems: List<ProviderHealth>,
    ) {
        val merged = (_uiState.value.allProviderHealth + healthItems)
            .associateBy { it.providerName }
            .values
            .sortedBy { it.providerName }
        _uiState.value = _uiState.value.copy(allProviderHealth = merged)

        viewModelScope.launch {
            val primary = healthItems.firstOrNull()
            val updatedEvents = auditLogStore.append(
                action = action,
                provider = primary?.providerName ?: "Holmes",
                outcome = primary?.let { "${it.status.label}: ${it.detail}" } ?: "Completed",
            )
            _uiState.value = _uiState.value.copy(auditEvents = updatedEvents)
        }
    }

    fun checkEmailBreaches(
        email: String,
        onError: (String) -> Unit = {},
    ) {
        val cfg = setupPreferences.config.value
        if (!cfg.externalSearchConsent) {
            onError("Enable External Lookup Consent in Setup or Sources before querying HIBP.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isScanningBreach = true)
            val resp = hibpService.checkEmailBreaches(email, cfg.hibpApiKey)
            _uiState.value = _uiState.value.copy(
                isScanningBreach = false,
                emailFindings = resp.findings,
                emailHealth = resp.health,
            )
            recordHealthAndAudit("Email Breach Lookup", listOf(resp.health))
        }
    }

    fun loadBreachCatalogue(
        filter: String,
        onError: (String) -> Unit = {},
    ) {
        if (!setupPreferences.config.value.externalSearchConsent) {
            onError("Enable External Lookup Consent in Setup or Sources first.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isScanningBreach = true)
            val resp = hibpService.fetchPublicBreachCatalogue(filter)
            _uiState.value = _uiState.value.copy(
                isScanningBreach = false,
                breachCatalogue = resp.breaches,
                catalogueHealth = resp.health,
            )
            recordHealthAndAudit("Public Breach Catalogue", listOf(resp.health))
        }
    }

    fun checkPasswordKAnonymity(
        passphrase: String,
        onError: (String) -> Unit = {},
    ) {
        if (!setupPreferences.config.value.externalSearchConsent) {
            onError("Enable External Lookup Consent in Setup or Sources first.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isCheckingPassword = true)
            val result = hibpService.checkPasswordKAnonymity(passphrase)
            _uiState.value = _uiState.value.copy(
                isCheckingPassword = false,
                passwordResult = result,
            )
            val health = ProviderHealth(
                providerName = "Pwned Passwords (k-Anonymity)",
                status = if (result.errorMessage != null) ProviderStatus.FAILED else ProviderStatus.OK,
                detail = result.statusMessage,
                itemCount = if (result.isExposed) 1 else 0,
            )
            recordHealthAndAudit("k-Anonymity Password Check", listOf(health))
        }
    }

    fun auditRepository(
        repoInput: String,
        onError: (String) -> Unit = {},
    ) {
        val cfg = setupPreferences.config.value
        if (!cfg.externalSearchConsent) {
            onError("Enable External Lookup Consent in Setup or Sources first.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isAuditingRepo = true)
            val resp = gitHubAuditService.auditAuthorizedRepository(repoInput, cfg.githubToken)
            _uiState.value = _uiState.value.copy(
                isAuditingRepo = false,
                auditedRepoSlug = resp.repoSlug,
                secretFindings = resp.findings,
                secretHealth = resp.health,
            )
            recordHealthAndAudit("Authorized Repo Audit", resp.health)
        }
    }

    fun inspectDomain(
        domainInput: String,
        onError: (String) -> Unit = {},
    ) {
        if (!setupPreferences.config.value.externalSearchConsent) {
            onError("Enable External Lookup Consent in Setup or Sources first.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isInspectingDomain = true)
            val report = domainIntelService.inspectDomain(domainInput)
            _uiState.value = _uiState.value.copy(
                isInspectingDomain = false,
                domainReport = report,
                securityFeedCves = report.relatedCves.ifEmpty { _uiState.value.securityFeedCves },
            )
            recordHealthAndAudit("Domain Intelligence", report.providerHealth)
        }
    }

    fun loadSecurityFeed(
        keyword: String,
        onError: (String) -> Unit = {},
    ) {
        if (!setupPreferences.config.value.externalSearchConsent) {
            onError("Enable External Lookup Consent in Setup or Sources first.")
            return
        }
        val clean = keyword.trim().ifBlank { "android" }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingFeed = true)
            val report = domainIntelService.inspectDomain("$clean.org")
            val cves = report.relatedCves
            val cveHealth = report.providerHealth.lastOrNull()
            _uiState.value = _uiState.value.copy(
                isLoadingFeed = false,
                securityFeedCves = cves,
                securityFeedHealth = cveHealth,
            )
            if (cveHealth != null) {
                recordHealthAndAudit("Security Advisory Feed", listOf(cveHealth))
            }
        }
    }

    fun runScheduledMonitorNow(
        context: Context,
        onCompleteMessage: (String) -> Unit,
    ) {
        val cfg = setupPreferences.config.value
        if (!cfg.externalSearchConsent) {
            onCompleteMessage("Enable External Lookup Consent before running monitor checks.")
            return
        }
        viewModelScope.launch {
            var totalAlerts = 0
            val healthList = mutableListOf<ProviderHealth>()

            if (cfg.monitoringEmail.contains("@") && cfg.hibpApiKey.isNotBlank()) {
                val emailResp = hibpService.checkEmailBreaches(cfg.monitoringEmail, cfg.hibpApiKey)
                totalAlerts += emailResp.findings.size
                healthList.add(emailResp.health)
                _uiState.value = _uiState.value.copy(
                    emailFindings = emailResp.findings,
                    emailHealth = emailResp.health,
                )
            }
            if (cfg.monitoringDomain.isNotBlank()) {
                val domReport = domainIntelService.inspectDomain(cfg.monitoringDomain)
                totalAlerts += domReport.relatedCves.size
                healthList.addAll(domReport.providerHealth)
                _uiState.value = _uiState.value.copy(domainReport = domReport)
            }
            if (cfg.monitoringRepo.contains("/")) {
                val ghResp = gitHubAuditService.auditAuthorizedRepository(cfg.monitoringRepo, cfg.githubToken)
                totalAlerts += ghResp.findings.size
                healthList.addAll(ghResp.health)
                _uiState.value = _uiState.value.copy(
                    auditedRepoSlug = ghResp.repoSlug,
                    secretFindings = ghResp.findings,
                    secretHealth = ghResp.health,
                )
            }

            setupPreferences.saveMonitoringConfig(
                enabled = cfg.monitoringEnabled,
                intervalDays = cfg.monitoringIntervalDays,
                email = cfg.monitoringEmail,
                domain = cfg.monitoringDomain,
                repo = cfg.monitoringRepo,
                lastRunMillis = System.currentTimeMillis(),
            )
            if (healthList.isNotEmpty()) {
                recordHealthAndAudit("Monitoring Check", healthList)
                ResearchNotificationHelper.notifyResearchComplete(
                    context = context.applicationContext,
                    query = "Holmes Monitoring Sweep",
                    verdict = "Checked ${healthList.size} provider(s) • $totalAlerts item(s) surfaced.",
                    tierName = "Monitor 2.0",
                    sourceCount = healthList.size,
                )
                onCompleteMessage("Monitor check finished across ${healthList.size} provider(s).")
            } else {
                onCompleteMessage("Configure an email (with HIBP key), domain, or repo in Monitoring Center first.")
            }
        }
    }

    fun clearLocalAuditLog() {
        viewModelScope.launch {
            auditLogStore.clearAll()
            _uiState.value = _uiState.value.copy(auditEvents = emptyList())
        }
    }

    fun buildBreachDossier(targetLabel: String): InvestigationResult? {
        val state = _uiState.value
        val activeBreaches = state.emailFindings.ifEmpty { state.breachCatalogue }
        val health = listOfNotNull(state.emailHealth, state.catalogueHealth)
        if (activeBreaches.isEmpty() && health.isEmpty()) return null

        val facts = activeBreaches.take(10).map { b ->
            KeyFact(
                category = KeyFactCategory.CORE_FACT,
                fact = "${b.title} (${b.breachDate}) — Exposed: ${b.dataClasses.joinToString(", ").ifBlank { "Unspecified classes" }}",
                sourceRef = "[B] HIBP",
                evidenceLabel = b.evidenceLabel,
            )
        }
        val sources = activeBreaches.take(15).mapIndexed { i, b ->
            WebSource(
                refId = "B${i + 1}",
                title = "${b.title} (${b.breachDate})",
                url = b.sourceUrl,
                platform = SourcePlatform.BREACH,
                snippet = b.description.ifBlank { b.dataClasses.joinToString(", ") },
                meta = "${b.pwnCount} affected accounts",
                evidenceLabel = b.evidenceLabel,
                checkedAtMillis = b.checkedAtMillis,
            )
        }
        val verdict = when {
            state.emailFindings.isNotEmpty() ->
                "${state.emailFindings.size} documented breach record(s) matched for checked identifier."
            state.emailHealth != null ->
                "${state.emailHealth.status.label}: ${state.emailHealth.detail}"
            else ->
                "Loaded ${state.breachCatalogue.size} documented public breach record(s)."
        }

        return InvestigationResult(
            query = targetLabel.ifBlank { "Breach Exposure Check" },
            module = InvestigationModule.BREACH_MONITOR,
            modelTier = ResearchModelTier.PRO,
            verdict = verdict,
            executiveSummary = verdict,
            keyFacts = facts,
            pros = emptyList(),
            cons = listOf(DEFAULT_ABSENCE_DISCLAIMER),
            followUpQueries = emptyList(),
            sources = sources,
            providerHealth = health,
            remediationSteps = listOf(
                RemediationStep(
                    title = "Enable Phishing-Resistant 2FA / Passkeys",
                    detail = "Enable FIDO2 security keys or authenticator apps on primary email and financial accounts.",
                    priority = "High",
                    actionUrl = HibpBreachService.GOOGLE_SECURITY_CHECKUP_URL,
                ),
                RemediationStep(
                    title = "Rotate Reused Passwords",
                    detail = "Replace any reused password with a unique 16+ character passphrase stored in a password manager.",
                    priority = "High",
                    actionUrl = HibpBreachService.MOZILLA_MONITOR_URL,
                ),
            ),
            absenceDisclaimer = DEFAULT_ABSENCE_DISCLAIMER,
            checkedAtMillis = System.currentTimeMillis(),
        )
    }

    fun buildSecretAuditDossier(): InvestigationResult? {
        val state = _uiState.value
        if (state.auditedRepoSlug.isBlank() && state.secretHealth.isEmpty()) return null

        val facts = state.secretFindings.take(10).mapIndexed { idx, f ->
            KeyFact(
                category = KeyFactCategory.CAVEAT,
                fact = "[${f.severity}] ${f.ruleName} in ${f.filePath} (${f.state})",
                sourceRef = "[G${idx + 1}] GitHub Audit",
                evidenceLabel = f.evidenceLabel,
            )
        }
        val sources = state.secretFindings.take(15).mapIndexed { idx, f ->
            WebSource(
                refId = "G${idx + 1}",
                title = "${f.ruleName}: ${f.filePath}",
                url = f.sourceUrl,
                platform = SourcePlatform.GITHUB,
                snippet = f.guidance,
                meta = "${f.severity} • ${f.state}",
                evidenceLabel = f.evidenceLabel,
                checkedAtMillis = f.checkedAtMillis,
            )
        }
        val verdict = if (state.secretFindings.isEmpty()) {
            "0 exposed secret alerts or risky tracked files flagged in ${state.auditedRepoSlug}."
        } else {
            "Flagged ${state.secretFindings.size} secret/hygiene finding(s) in ${state.auditedRepoSlug} (raw values redacted)."
        }

        return InvestigationResult(
            query = "Repo Audit: ${state.auditedRepoSlug}",
            module = InvestigationModule.API_AUDIT,
            modelTier = ResearchModelTier.PRO,
            verdict = verdict,
            executiveSummary = verdict,
            keyFacts = facts,
            pros = emptyList(),
            cons = listOf(DEFAULT_ABSENCE_DISCLAIMER),
            followUpQueries = emptyList(),
            sources = sources,
            providerHealth = state.secretHealth,
            remediationSteps = listOf(
                RemediationStep(
                    title = "Rotate Exposed Tokens Immediately",
                    detail = "Revoke affected keys/certificates first before removing files so leaked credentials stop working immediately.",
                    priority = "Critical",
                ),
                RemediationStep(
                    title = "Scrub Git Commit History",
                    detail = "Use git filter-repo or BFG Repo-Cleaner to purge accidentally committed secrets from prior commits.",
                    priority = "High",
                ),
            ),
            absenceDisclaimer = DEFAULT_ABSENCE_DISCLAIMER,
            checkedAtMillis = System.currentTimeMillis(),
        )
    }

    fun buildDomainDossier(): InvestigationResult? {
        val report = _uiState.value.domainReport ?: return null
        val facts = buildList {
            report.dnsRecords.take(6).forEach { rec ->
                add(
                    KeyFact(
                        category = KeyFactCategory.CORE_FACT,
                        fact = "DNS ${rec.recordType}: ${rec.value} (TTL ${rec.ttlSeconds}s)",
                        sourceRef = "[N] Google DoH",
                        evidenceLabel = EvidenceLabel.CONFIRMED_BY_PROVIDER,
                    ),
                )
            }
            if (report.ctSubdomains.isNotEmpty()) {
                add(
                    KeyFact(
                        category = KeyFactCategory.INSIGHT,
                        fact = "Observed ${report.ctSubdomains.size} public CT subdomain(s): ${report.ctSubdomains.take(6).joinToString(", ")}",
                        sourceRef = "[O] crt.sh",
                        evidenceLabel = EvidenceLabel.CONFIRMED_BY_PROVIDER,
                    ),
                )
            }
        }
        val sources = buildList {
            if (report.dnsRecords.isNotEmpty()) {
                add(
                    WebSource(
                        refId = "N1",
                        title = "DNS Records for ${report.domain}",
                        url = "https://dns.google/query?name=${report.domain}",
                        platform = SourcePlatform.DNS,
                        snippet = report.dnsRecords.take(5).joinToString(" | ") { "${it.recordType}=${it.value}" },
                        meta = "${report.dnsRecords.size} records",
                        evidenceLabel = EvidenceLabel.CONFIRMED_BY_PROVIDER,
                    ),
                )
            }
            if (report.ctSubdomains.isNotEmpty()) {
                add(
                    WebSource(
                        refId = "N2",
                        title = "Certificate Transparency Logs: ${report.domain}",
                        url = "https://crt.sh/?q=${report.domain}",
                        platform = SourcePlatform.DNS,
                        snippet = report.ctSubdomains.take(10).joinToString(", "),
                        meta = "${report.ctSubdomains.size} subdomains",
                        evidenceLabel = EvidenceLabel.CONFIRMED_BY_PROVIDER,
                    ),
                )
            }
            addAll(report.relatedCves)
        }
        val verdict = "Inspected ${report.domain}: ${report.dnsRecords.size} DNS records, ${report.ctSubdomains.size} CT subdomains, ${report.relatedCves.size} NVD advisories."
        return InvestigationResult(
            query = "Domain Intel: ${report.domain}",
            module = InvestigationModule.DOMAIN_INTEL,
            modelTier = ResearchModelTier.PRO,
            verdict = verdict,
            executiveSummary = verdict,
            keyFacts = facts,
            pros = emptyList(),
            cons = listOf(DEFAULT_ABSENCE_DISCLAIMER),
            followUpQueries = emptyList(),
            sources = sources,
            providerHealth = report.providerHealth,
            remediationSteps = listOf(
                RemediationStep(
                    title = "Verify SPF, DMARC & CAA Records",
                    detail = "Publish strict TXT SPF/DMARC policies and CAA issuer locks to reduce spoofing and unauthorized certificates.",
                    priority = "Recommended",
                ),
            ),
            absenceDisclaimer = DEFAULT_ABSENCE_DISCLAIMER,
            checkedAtMillis = report.checkedAtMillis,
        )
    }
}
