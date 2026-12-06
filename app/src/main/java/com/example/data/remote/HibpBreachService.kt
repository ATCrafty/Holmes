package com.example.data.remote

import android.util.Log
import com.example.data.model.BreachFinding
import com.example.data.model.EvidenceLabel
import com.example.data.model.PasswordExposureResult
import com.example.data.model.ProviderHealth
import com.example.data.model.ProviderStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "HibpBreachService"
private const val HIBP_USER_AGENT = "Holmes-Android-V2.000 (Privacy & Footprint Inspector)"

data class EmailBreachCheckResponse(
    val findings: List<BreachFinding>,
    val health: ProviderHealth,
)

data class BreachCatalogueResponse(
    val breaches: List<BreachFinding>,
    val health: ProviderHealth,
)

class HibpBreachService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build(),
) {

    suspend fun checkEmailBreaches(
        email: String,
        hibpApiKey: String,
    ): EmailBreachCheckResponse = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim()
        val now = System.currentTimeMillis()

        if (!cleanEmail.contains("@") || cleanEmail.length < 5) {
            return@withContext EmailBreachCheckResponse(
                findings = emptyList(),
                health = ProviderHealth(
                    providerName = "Have I Been Pwned (Email)",
                    status = ProviderStatus.FAILED,
                    detail = "Enter a valid email address to check documented breaches.",
                    checkedAtMillis = now,
                ),
            )
        }

        val cleanKey = hibpApiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext EmailBreachCheckResponse(
                findings = emptyList(),
                health = ProviderHealth(
                    providerName = "Have I Been Pwned (Email)",
                    status = ProviderStatus.KEY_REQUIRED,
                    detail = "HIBP v3 email lookups require your own HIBP API key. Use Mozilla Monitor or Google Security Checkup below, or add an HIBP key in Setup.",
                    checkedAtMillis = now,
                ),
            )
        }

        val encoded = URLEncoder.encode(cleanEmail, "UTF-8")
        val url = "https://haveibeenpwned.com/api/v3/breachedaccount/$encoded?truncateResponse=false"

        var attempt = 0
        var backoffMs = 1500L
        while (attempt < 2) {
            attempt++
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", HIBP_USER_AGENT)
                    .header("hibp-api-key", cleanKey)
                    .header("Accept", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    val code = response.code
                    val body = response.body?.string().orEmpty()
                    when (code) {
                        200 -> {
                            val findings = parseBreachArray(body, System.currentTimeMillis())
                            return@withContext EmailBreachCheckResponse(
                                findings = findings,
                                health = ProviderHealth(
                                    providerName = "Have I Been Pwned (Email)",
                                    status = ProviderStatus.OK,
                                    detail = "${findings.size} documented breach record(s) matched.",
                                    itemCount = findings.size,
                                    checkedAtMillis = System.currentTimeMillis(),
                                ),
                            )
                        }
                        404 -> {
                            return@withContext EmailBreachCheckResponse(
                                findings = emptyList(),
                                health = ProviderHealth(
                                    providerName = "Have I Been Pwned (Email)",
                                    status = ProviderStatus.NO_MATCH,
                                    detail = "0 documented breaches returned by HIBP (absence is not proof of safety).",
                                    itemCount = 0,
                                    checkedAtMillis = System.currentTimeMillis(),
                                ),
                            )
                        }
                        401, 403 -> {
                            return@withContext EmailBreachCheckResponse(
                                findings = emptyList(),
                                health = ProviderHealth(
                                    providerName = "Have I Been Pwned (Email)",
                                    status = ProviderStatus.KEY_REQUIRED,
                                    detail = "HIBP rejected the API key (HTTP $code). Verify your subscription key.",
                                    checkedAtMillis = System.currentTimeMillis(),
                                ),
                            )
                        }
                        429, 503 -> {
                            if (attempt < 2) {
                                val retryAfterSec = response.header("Retry-After")?.toLongOrNull()
                                delay((retryAfterSec?.times(1000L) ?: backoffMs).coerceAtMost(5000L))
                                backoffMs *= 2
                            } else {
                                return@withContext EmailBreachCheckResponse(
                                    findings = emptyList(),
                                    health = ProviderHealth(
                                        providerName = "Have I Been Pwned (Email)",
                                        status = ProviderStatus.RATE_LIMITED,
                                        detail = "HIBP rate limit reached (HTTP $code). Wait briefly before retrying.",
                                        checkedAtMillis = System.currentTimeMillis(),
                                    ),
                                )
                            }
                        }
                        else -> {
                            return@withContext EmailBreachCheckResponse(
                                findings = emptyList(),
                                health = ProviderHealth(
                                    providerName = "Have I Been Pwned (Email)",
                                    status = ProviderStatus.FAILED,
                                    detail = "HIBP returned HTTP $code.",
                                    checkedAtMillis = System.currentTimeMillis(),
                                ),
                            )
                        }
                    }
                }
            } catch (_: SocketTimeoutException) {
                if (attempt >= 2) {
                    return@withContext EmailBreachCheckResponse(
                        findings = emptyList(),
                        health = ProviderHealth(
                            providerName = "Have I Been Pwned (Email)",
                            status = ProviderStatus.TIMEOUT,
                            detail = "Request to HIBP timed out.",
                            checkedAtMillis = System.currentTimeMillis(),
                        ),
                    )
                }
                delay(backoffMs)
                backoffMs *= 2
            } catch (e: Exception) {
                Log.w(TAG, "HIBP check failed cleanly: ${e.javaClass.simpleName}")
                return@withContext EmailBreachCheckResponse(
                    findings = emptyList(),
                    health = ProviderHealth(
                        providerName = "Have I Been Pwned (Email)",
                        status = ProviderStatus.FAILED,
                        detail = e.localizedMessage ?: "Network failure contacting HIBP.",
                        checkedAtMillis = System.currentTimeMillis(),
                    ),
                )
            }
        }

        EmailBreachCheckResponse(
            findings = emptyList(),
            health = ProviderHealth(
                providerName = "Have I Been Pwned (Email)",
                status = ProviderStatus.FAILED,
                detail = "Unable to complete breach lookup.",
                checkedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun fetchPublicBreachCatalogue(
        filterQuery: String = "",
    ): BreachCatalogueResponse = withContext(Dispatchers.IO) {
        val url = "https://haveibeenpwned.com/api/v3/breaches"
        return@withContext try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", HIBP_USER_AGENT)
                .header("Accept", "application/json")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext BreachCatalogueResponse(
                        breaches = emptyList(),
                        health = ProviderHealth(
                            providerName = "HIBP Breach Catalogue",
                            status = if (resp.code == 429) ProviderStatus.RATE_LIMITED else ProviderStatus.FAILED,
                            detail = "Public catalogue returned HTTP ${resp.code}.",
                        ),
                    )
                }
                val parsed = parseBreachArray(resp.body?.string().orEmpty(), System.currentTimeMillis())
                val cleanFilter = filterQuery.trim()
                val filtered = if (cleanFilter.isBlank()) {
                    parsed.sortedByDescending { it.breachDate }.take(30)
                } else {
                    parsed.filter { b ->
                        b.name.contains(cleanFilter, ignoreCase = true) ||
                            b.title.contains(cleanFilter, ignoreCase = true) ||
                            b.domain.contains(cleanFilter, ignoreCase = true) ||
                            b.dataClasses.any { it.contains(cleanFilter, ignoreCase = true) }
                    }.sortedByDescending { it.breachDate }.take(30)
                }
                BreachCatalogueResponse(
                    breaches = filtered,
                    health = ProviderHealth(
                        providerName = "HIBP Breach Catalogue",
                        status = if (filtered.isEmpty()) ProviderStatus.NO_MATCH else ProviderStatus.OK,
                        detail = "Loaded ${filtered.size} documented public breach entries.",
                        itemCount = filtered.size,
                    ),
                )
            }
        } catch (_: SocketTimeoutException) {
            BreachCatalogueResponse(
                breaches = emptyList(),
                health = ProviderHealth(
                    providerName = "HIBP Breach Catalogue",
                    status = ProviderStatus.TIMEOUT,
                    detail = "HIBP public catalogue timed out.",
                ),
            )
        } catch (e: Exception) {
            BreachCatalogueResponse(
                breaches = emptyList(),
                health = ProviderHealth(
                    providerName = "HIBP Breach Catalogue",
                    status = ProviderStatus.FAILED,
                    detail = e.localizedMessage ?: "Unable to fetch breach catalogue.",
                ),
            )
        }
    }

    /**
     * Privacy-preserving k-Anonymity check: hashes the passphrase locally with SHA-1
     * and sends ONLY the first 5 hex characters to Pwned Passwords.
     */
    suspend fun checkPasswordKAnonymity(passphrase: String): PasswordExposureResult =
        withContext(Dispatchers.IO) {
            if (passphrase.isEmpty()) {
                return@withContext PasswordExposureResult(
                    prefixHex = "",
                    isExposed = false,
                    occurrenceCount = 0L,
                    statusMessage = "Enter a passphrase to test locally with k-Anonymity.",
                    errorMessage = "Passphrase cannot be blank.",
                )
            }

            val fullHash = sha1HexUppercase(passphrase)
            val prefix = fullHash.substring(0, 5)
            val suffix = fullHash.substring(5)
            val url = "https://api.pwnedpasswords.com/range/$prefix"

            return@withContext try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", HIBP_USER_AGENT)
                    .header("Add-Padding", "true")
                    .build()

                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext PasswordExposureResult(
                            prefixHex = prefix,
                            isExposed = false,
                            occurrenceCount = 0L,
                            statusMessage = "Password range API returned HTTP ${resp.code}.",
                            errorMessage = "HTTP ${resp.code} from Pwned Passwords.",
                        )
                    }
                    val body = resp.body?.string().orEmpty()
                    val count = parseKAnonymityRangeResponse(suffix, body)
                    if (count > 0L) {
                        PasswordExposureResult(
                            prefixHex = prefix,
                            isExposed = true,
                            occurrenceCount = count,
                            statusMessage = "Matched in documented breach corpus ($count occurrences) via 5-char SHA-1 prefix $prefix.",
                        )
                    } else {
                        PasswordExposureResult(
                            prefixHex = prefix,
                            isExposed = false,
                            occurrenceCount = 0L,
                            statusMessage = "0 matches for prefix $prefix in Pwned Passwords (absence is not a guarantee of strength).",
                        )
                    }
                }
            } catch (_: SocketTimeoutException) {
                PasswordExposureResult(
                    prefixHex = prefix,
                    isExposed = false,
                    occurrenceCount = 0L,
                    statusMessage = "Timed out contacting Pwned Passwords.",
                    errorMessage = "Network timeout.",
                )
            } catch (e: Exception) {
                PasswordExposureResult(
                    prefixHex = prefix,
                    isExposed = false,
                    occurrenceCount = 0L,
                    statusMessage = "Failed checking password hash prefix.",
                    errorMessage = e.localizedMessage ?: "Network error.",
                )
            }
        }

    companion object {
        const val MOZILLA_MONITOR_URL = "https://monitor.mozilla.org/"
        const val GOOGLE_SECURITY_CHECKUP_URL = "https://myaccount.google.com/security-checkup"
        const val HIBP_HOME_URL = "https://haveibeenpwned.com/"

        fun sha1HexUppercase(input: String): String {
            val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { byte -> "%02X".format(Locale.US, byte) }
        }

        fun parseKAnonymityRangeResponse(suffixUppercase: String, responseBody: String): Long {
            if (suffixUppercase.isBlank() || responseBody.isBlank()) return 0L
            val target = suffixUppercase.trim().uppercase(Locale.US)
            responseBody.lineSequence().forEach { line ->
                val idx = line.indexOf(':')
                if (idx > 0) {
                    val candidate = line.substring(0, idx).trim().uppercase(Locale.US)
                    if (candidate == target) {
                        return line.substring(idx + 1).trim().toLongOrNull() ?: 0L
                    }
                }
            }
            return 0L
        }

        fun parseBreachArray(rawJson: String, checkedAtMillis: Long): List<BreachFinding> {
            if (rawJson.isBlank() || !rawJson.trimStart().startsWith("[")) return emptyList()
            val arr = JSONArray(rawJson)
            return (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                parseSingleBreach(obj, checkedAtMillis)
            }
        }

        private fun parseSingleBreach(obj: JSONObject, checkedAtMillis: Long): BreachFinding? {
            val name = obj.optString("Name").trim()
            val title = obj.optString("Title").trim().ifBlank { name }
            if (title.isBlank()) return null
            val domain = obj.optString("Domain").trim()
            val breachDate = obj.optString("BreachDate").trim()
            val pwnCount = obj.optLong("PwnCount", 0L)
            val isVerified = obj.optBoolean("IsVerified", false)
            val rawDesc = obj.optString("Description")
                .replace(Regex("</?(b|strong|i|em|a|code|span)[^>]*>", RegexOption.IGNORE_CASE), "")
                .replace(Regex("<[^>]*>"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(420)
            val classesArr = obj.optJSONArray("DataClasses")
            val dataClasses = buildList {
                if (classesArr != null) {
                    for (j in 0 until classesArr.length()) {
                        val item = classesArr.optString(j).trim()
                        if (item.isNotBlank()) add(item)
                    }
                }
            }
            return BreachFinding(
                name = name.ifBlank { title },
                title = title,
                domain = domain,
                breachDate = breachDate.ifBlank { "Undisclosed date" },
                pwnCount = pwnCount,
                dataClasses = dataClasses,
                description = rawDesc,
                isVerified = isVerified,
                evidenceLabel = if (isVerified) {
                    EvidenceLabel.CONFIRMED_BY_PROVIDER
                } else {
                    EvidenceLabel.REPORTED_BY_EXTERNAL_SOURCE
                },
                sourceUrl = "https://haveibeenpwned.com/PwnedWebsites#${name.ifBlank { title }}",
                checkedAtMillis = checkedAtMillis,
            )
        }
    }
}
