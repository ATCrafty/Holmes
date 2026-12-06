package com.example.data.remote

import android.util.Log
import com.example.data.model.EvidenceLabel
import com.example.data.model.ProviderHealth
import com.example.data.model.ProviderStatus
import com.example.data.model.SecretAuditFinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

private const val TAG = "GitHubAuditService"
private const val AUDIT_USER_AGENT = "Holmes-Android-V2.000 (Authorized Repo Auditor)"

data class GitHubAuditResponse(
    val repoSlug: String,
    val findings: List<SecretAuditFinding>,
    val health: List<ProviderHealth>,
)

class GitHubAuditService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build(),
) {

    suspend fun auditAuthorizedRepository(
        repoInput: String,
        githubToken: String,
    ): GitHubAuditResponse = withContext(Dispatchers.IO) {
        val repoSlug = AppUpdateChecker.normalizeRepoSlug(repoInput)
        val now = System.currentTimeMillis()
        if (repoSlug.isBlank()) {
            return@withContext GitHubAuditResponse(
                repoSlug = repoInput.trim(),
                findings = emptyList(),
                health = listOf(
                    ProviderHealth(
                        providerName = "GitHub Authorized Audit",
                        status = ProviderStatus.FAILED,
                        detail = "Enter a valid authorized repository in owner/repo format.",
                        checkedAtMillis = now,
                    ),
                ),
            )
        }

        val token = githubToken.trim()
        val findings = mutableListOf<SecretAuditFinding>()
        val healthList = mutableListOf<ProviderHealth>()

        // 1. GitHub Secret Scanning Alerts (requires user PAT on authorized repo)
        if (token.isBlank()) {
            healthList.add(
                ProviderHealth(
                    providerName = "GitHub Secret Scanning",
                    status = ProviderStatus.KEY_REQUIRED,
                    detail = "Requires a GitHub token with security_events/repo scope for private/secret alerts.",
                    checkedAtMillis = now,
                ),
            )
        } else {
            val alertsUrl = "https://api.github.com/repos/$repoSlug/secret-scanning/alerts?state=open&per_page=25"
            try {
                val req = Request.Builder()
                    .url(alertsUrl)
                    .header("Accept", "application/vnd.github+json")
                    .header("Authorization", "Bearer $token")
                    .header("User-Agent", AUDIT_USER_AGENT)
                    .build()

                client.newCall(req).execute().use { resp ->
                    val code = resp.code
                    val body = resp.body?.string().orEmpty()
                    when (code) {
                        200 -> {
                            val parsed = parseSecretScanningAlerts(repoSlug, body, System.currentTimeMillis())
                            findings.addAll(parsed)
                            healthList.add(
                                ProviderHealth(
                                    providerName = "GitHub Secret Scanning",
                                    status = if (parsed.isEmpty()) ProviderStatus.NO_MATCH else ProviderStatus.OK,
                                    detail = if (parsed.isEmpty()) "0 open secret scanning alerts reported." else "${parsed.size} open alert(s) found.",
                                    itemCount = parsed.size,
                                ),
                            )
                        }
                        403, 404 -> {
                            healthList.add(
                                ProviderHealth(
                                    providerName = "GitHub Secret Scanning",
                                    status = ProviderStatus.KEY_REQUIRED,
                                    detail = "Secret scanning alerts disabled or token lacks permission on $repoSlug (HTTP $code).",
                                ),
                            )
                        }
                        429 -> {
                            healthList.add(
                                ProviderHealth(
                                    providerName = "GitHub Secret Scanning",
                                    status = ProviderStatus.RATE_LIMITED,
                                    detail = "GitHub API rate limit reached.",
                                ),
                            )
                        }
                        else -> {
                            healthList.add(
                                ProviderHealth(
                                    providerName = "GitHub Secret Scanning",
                                    status = ProviderStatus.FAILED,
                                    detail = "Returned HTTP $code.",
                                ),
                            )
                        }
                    }
                }
            } catch (_: SocketTimeoutException) {
                healthList.add(
                    ProviderHealth(
                        providerName = "GitHub Secret Scanning",
                        status = ProviderStatus.TIMEOUT,
                        detail = "Secret scanning request timed out.",
                    ),
                )
            } catch (e: Exception) {
                Log.w(TAG, "Secret scanning audit error: ${e.javaClass.simpleName}")
                healthList.add(
                    ProviderHealth(
                        providerName = "GitHub Secret Scanning",
                        status = ProviderStatus.FAILED,
                        detail = e.localizedMessage ?: "Request failed.",
                    ),
                )
            }
        }

        // 2. Repository Tracked Sensitive-File Hygiene Audit (public or PAT-authorized)
        val treeUrl = "https://api.github.com/repos/$repoSlug/git/trees/HEAD?recursive=1"
        try {
            val reqBuilder = Request.Builder()
                .url(treeUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", AUDIT_USER_AGENT)
            if (token.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $token")
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                val code = resp.code
                val body = resp.body?.string().orEmpty()
                when (code) {
                    200 -> {
                        val paths = extractTreePaths(body)
                        val fileFindings = auditSensitiveFilePaths(repoSlug, paths, System.currentTimeMillis())
                        findings.addAll(fileFindings)
                        healthList.add(
                            ProviderHealth(
                                providerName = "GitHub Repo Tree Hygiene",
                                status = if (fileFindings.isEmpty()) ProviderStatus.NO_MATCH else ProviderStatus.OK,
                                detail = "Audited ${paths.size} tracked file paths (${fileFindings.size} sensitive config match(es)).",
                                itemCount = fileFindings.size,
                            ),
                        )
                    }
                    403, 429 -> {
                        healthList.add(
                            ProviderHealth(
                                providerName = "GitHub Repo Tree Hygiene",
                                status = ProviderStatus.RATE_LIMITED,
                                detail = "GitHub API rate limit or authorization needed (HTTP $code).",
                            ),
                        )
                    }
                    404 -> {
                        healthList.add(
                            ProviderHealth(
                                providerName = "GitHub Repo Tree Hygiene",
                                status = ProviderStatus.FAILED,
                                detail = "Repository '$repoSlug' not found or requires an authorized token.",
                            ),
                        )
                    }
                    else -> {
                        healthList.add(
                            ProviderHealth(
                                providerName = "GitHub Repo Tree Hygiene",
                                status = ProviderStatus.FAILED,
                                detail = "Tree API returned HTTP $code.",
                            ),
                        )
                    }
                }
            }
        } catch (_: SocketTimeoutException) {
            healthList.add(
                ProviderHealth(
                    providerName = "GitHub Repo Tree Hygiene",
                    status = ProviderStatus.TIMEOUT,
                    detail = "Repository tree inspection timed out.",
                ),
            )
        } catch (e: Exception) {
            Log.w(TAG, "Tree audit failed: ${e.javaClass.simpleName}")
            healthList.add(
                ProviderHealth(
                    providerName = "GitHub Repo Tree Hygiene",
                    status = ProviderStatus.FAILED,
                    detail = e.localizedMessage ?: "Tree inspection failed.",
                ),
            )
        }

        GitHubAuditResponse(
            repoSlug = repoSlug,
            findings = findings,
            health = healthList,
        )
    }

    companion object {
        private val RISKY_PATH_RULES: List<Triple<Regex, String, String>> = listOf(
            Triple(
                Regex("(^|/)\\.env(\\.[a-zA-Z0-9._-]+)?$"),
                "Environment Secret File (.env)",
                "High",
            ),
            Triple(
                Regex("(^|/)(id_rsa|id_dsa|id_ed25519|.*\\.pem|.*\\.p12|.*\\.pfx|.*\\.jks|.*\\.keystore)$", RegexOption.IGNORE_CASE),
                "Private Key / Keystore Material",
                "Critical",
            ),
            Triple(
                Regex("(^|/)(google-services\\.json|firebase_applet_config\\.xml|.*service[-_]?account.*\\.json)$", RegexOption.IGNORE_CASE),
                "Cloud Config / Service Credential File",
                "High",
            ),
            Triple(
                Regex("(^|/)(secrets\\.properties|local\\.properties|credentials\\.json)$", RegexOption.IGNORE_CASE),
                "Local Credential / Secrets File",
                "High",
            ),
        )

        fun parseSecretScanningAlerts(
            repoSlug: String,
            rawJson: String,
            checkedAtMillis: Long,
        ): List<SecretAuditFinding> {
            if (rawJson.isBlank() || !rawJson.trimStart().startsWith("[")) return emptyList()
            val arr = JSONArray(rawJson)
            return (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val number = obj.optInt("number", 0)
                val rule = obj.optString("secret_type_display_name")
                    .ifBlank { obj.optString("secret_type") }
                    .ifBlank { "Secret Alert #$number" }
                val state = obj.optString("state").ifBlank { "open" }
                val htmlUrl = obj.optString("html_url")
                    .ifBlank { "https://github.com/$repoSlug/security/secret-scanning" }
                // Intentionally never extract or surface obj.optString("secret")
                SecretAuditFinding(
                    repository = repoSlug,
                    filePath = "Alert #$number (open GitHub alert link for exact commit location)",
                    ruleName = rule,
                    severity = "Critical",
                    state = state,
                    guidance = "Revoke and rotate this credential immediately, purge affected commits with git filter-repo, and verify push protection is enabled.",
                    evidenceLabel = EvidenceLabel.CONFIRMED_BY_PROVIDER,
                    sourceUrl = htmlUrl,
                    checkedAtMillis = checkedAtMillis,
                )
            }
        }

        fun extractTreePaths(rawJson: String): List<String> {
            if (rawJson.isBlank() || !rawJson.trimStart().startsWith("{")) return emptyList()
            val tree = JSONObject(rawJson).optJSONArray("tree") ?: return emptyList()
            return (0 until tree.length()).mapNotNull { i ->
                val node = tree.optJSONObject(i) ?: return@mapNotNull null
                if (node.optString("type") == "blob") node.optString("path").takeIf { it.isNotBlank() } else null
            }
        }

        fun auditSensitiveFilePaths(
            repoSlug: String,
            paths: List<String>,
            checkedAtMillis: Long,
        ): List<SecretAuditFinding> {
            val out = mutableListOf<SecretAuditFinding>()
            for (path in paths) {
                // Skip .example / .sample templates intentionally meant for safe public sharing
                if (path.endsWith(".example", ignoreCase = true) ||
                    path.endsWith(".sample", ignoreCase = true) ||
                    path.endsWith(".template", ignoreCase = true)
                ) {
                    continue
                }
                val matched = RISKY_PATH_RULES.firstOrNull { (regex, _, _) -> regex.containsMatchIn(path) }
                if (matched != null) {
                    val (_, ruleName, severity) = matched
                    out.add(
                        SecretAuditFinding(
                            repository = repoSlug,
                            filePath = path,
                            ruleName = ruleName,
                            severity = severity,
                            state = "tracked in git tree",
                            guidance = "Remove '$path' from version control, add it to .gitignore, rotate any secrets it held, and rewrite git history if committed.",
                            evidenceLabel = EvidenceLabel.CONFIRMED_BY_PROVIDER,
                            sourceUrl = "https://github.com/$repoSlug/blob/HEAD/$path",
                            checkedAtMillis = checkedAtMillis,
                        ),
                    )
                }
            }
            return out
        }
    }
}
