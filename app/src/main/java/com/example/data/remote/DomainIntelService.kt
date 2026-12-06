package com.example.data.remote

import android.util.Log
import com.example.data.model.DomainDnsRecord
import com.example.data.model.DomainIntelReport
import com.example.data.model.EvidenceLabel
import com.example.data.model.ProviderHealth
import com.example.data.model.ProviderStatus
import com.example.data.model.SourcePlatform
import com.example.data.model.WebSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val TAG = "DomainIntelService"
private const val DOMAIN_USER_AGENT = "Holmes-Android-V2.000 (Domain & DNS Intelligence)"

class DomainIntelService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build(),
) {

    suspend fun inspectDomain(rawInput: String): DomainIntelReport = withContext(Dispatchers.IO) {
        val domain = normalizeDomain(rawInput)
        val now = System.currentTimeMillis()
        if (!isValidDomain(domain)) {
            return@withContext DomainIntelReport(
                domain = rawInput.trim(),
                dnsRecords = emptyList(),
                ctSubdomains = emptyList(),
                relatedCves = emptyList(),
                providerHealth = listOf(
                    ProviderHealth(
                        providerName = "Domain Validator",
                        status = ProviderStatus.FAILED,
                        detail = "Enter a valid domain name (e.g., example.org).",
                        checkedAtMillis = now,
                    ),
                ),
                checkedAtMillis = now,
            )
        }

        coroutineScope {
            val dnsDeferred = async { fetchDnsRecords(domain) }
            val ctDeferred = async { fetchCertificateTransparency(domain) }
            val cveDeferred = async { fetchDomainCves(domain) }

            val (dnsRecords, dnsHealth) = dnsDeferred.await()
            val (subdomains, ctHealth) = ctDeferred.await()
            val (cves, cveHealth) = cveDeferred.await()

            DomainIntelReport(
                domain = domain,
                dnsRecords = dnsRecords,
                ctSubdomains = subdomains,
                relatedCves = cves,
                providerHealth = listOf(dnsHealth, ctHealth, cveHealth),
                checkedAtMillis = System.currentTimeMillis(),
            )
        }
    }

    private fun fetchDnsRecords(domain: String): Pair<List<DomainDnsRecord>, ProviderHealth> {
        val types = listOf("A", "AAAA", "MX", "TXT", "NS", "CAA")
        val collected = mutableListOf<DomainDnsRecord>()
        var anyOk = false
        var lastError = ""

        for (recordType in types) {
            try {
                val url = "https://dns.google/resolve?name=${encode(domain)}&type=$recordType"
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .header("User-Agent", DOMAIN_USER_AGENT)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        anyOk = true
                        val parsed = parseGoogleDnsAnswer(recordType, resp.body?.string().orEmpty())
                        collected.addAll(parsed)
                    } else {
                        lastError = "HTTP ${resp.code}"
                    }
                }
            } catch (_: SocketTimeoutException) {
                lastError = "DNS timeout"
            } catch (e: Exception) {
                lastError = e.localizedMessage ?: "DNS error"
            }
        }

        val health = when {
            !anyOk && lastError.contains("timeout", ignoreCase = true) ->
                ProviderHealth("Google DoH DNS", ProviderStatus.TIMEOUT, lastError)
            !anyOk ->
                ProviderHealth("Google DoH DNS", ProviderStatus.FAILED, lastError.ifBlank { "DNS query failed" })
            collected.isEmpty() ->
                ProviderHealth("Google DoH DNS", ProviderStatus.NO_MATCH, "0 A/AAAA/MX/TXT/NS/CAA records returned.")
            else ->
                ProviderHealth("Google DoH DNS", ProviderStatus.OK, "${collected.size} DNS record(s) resolved.", collected.size)
        }
        return collected to health
    }

    private fun fetchCertificateTransparency(domain: String): Pair<List<String>, ProviderHealth> {
        return try {
            val url = "https://crt.sh/?q=%25.${encode(domain)}&output=json"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", DOMAIN_USER_AGENT)
                .build()
            client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    200 -> {
                        val subdomains = parseCrtShSubdomains(resp.body?.string().orEmpty())
                        val status = if (subdomains.isEmpty()) ProviderStatus.NO_MATCH else ProviderStatus.OK
                        val detail = if (subdomains.isEmpty()) {
                            "No non-wildcard CT subdomains found in recent crt.sh log entries."
                        } else {
                            "${subdomains.size} public CT subdomain(s) observed."
                        }
                        subdomains to ProviderHealth("crt.sh CT Logs", status, detail, subdomains.size)
                    }
                    429, 503 -> emptyList<String>() to ProviderHealth(
                        "crt.sh CT Logs",
                        ProviderStatus.RATE_LIMITED,
                        "crt.sh temporarily busy (HTTP ${resp.code}).",
                    )
                    else -> emptyList<String>() to ProviderHealth(
                        "crt.sh CT Logs",
                        ProviderStatus.FAILED,
                        "crt.sh returned HTTP ${resp.code}.",
                    )
                }
            }
        } catch (_: SocketTimeoutException) {
            emptyList<String>() to ProviderHealth("crt.sh CT Logs", ProviderStatus.TIMEOUT, "crt.sh timed out.")
        } catch (e: Exception) {
            Log.w(TAG, "crt.sh check failed cleanly: ${e.javaClass.simpleName}")
            emptyList<String>() to ProviderHealth(
                "crt.sh CT Logs",
                ProviderStatus.FAILED,
                e.localizedMessage ?: "crt.sh error.",
            )
        }
    }

    private fun fetchDomainCves(domain: String): Pair<List<WebSource>, ProviderHealth> {
        val keyword = domain.substringBefore(".")
        if (keyword.length < 3) {
            return emptyList<WebSource>() to ProviderHealth("NIST NVD CVEs", ProviderStatus.SKIPPED, "Domain label too short.")
        }
        return try {
            val url = "https://services.nvd.nist.gov/rest/json/cves/2.0?keywordSearch=${encode(keyword)}&resultsPerPage=5"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", DOMAIN_USER_AGENT)
                .build()
            client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    200 -> {
                        val cves = parseNvdCves(resp.body?.string().orEmpty(), System.currentTimeMillis())
                        val status = if (cves.isEmpty()) ProviderStatus.NO_MATCH else ProviderStatus.OK
                        cves to ProviderHealth(
                            "NIST NVD CVEs",
                            status,
                            "${cves.size} advisory match(es) for '$keyword'.",
                            cves.size,
                        )
                    }
                    403, 429 -> emptyList<WebSource>() to ProviderHealth(
                        "NIST NVD CVEs",
                        ProviderStatus.RATE_LIMITED,
                        "NIST NVD rate limit reached (HTTP ${resp.code}).",
                    )
                    else -> emptyList<WebSource>() to ProviderHealth(
                        "NIST NVD CVEs",
                        ProviderStatus.FAILED,
                        "NIST NVD returned HTTP ${resp.code}.",
                    )
                }
            }
        } catch (_: SocketTimeoutException) {
            emptyList<WebSource>() to ProviderHealth("NIST NVD CVEs", ProviderStatus.TIMEOUT, "NIST NVD timed out.")
        } catch (e: Exception) {
            emptyList<WebSource>() to ProviderHealth(
                "NIST NVD CVEs",
                ProviderStatus.FAILED,
                e.localizedMessage ?: "NIST NVD error.",
            )
        }
    }

    companion object {
        fun normalizeDomain(raw: String): String =
            raw.trim()
                .lowercase()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore("/")
                .substringBefore(":")
                .trimEnd('.')

        fun isValidDomain(domain: String): Boolean =
            domain.length in 4..253 &&
                !domain.contains(" ") &&
                Regex("^[a-z0-9-]+(\\.[a-z0-9-]+)+$").matches(domain)

        fun parseGoogleDnsAnswer(recordType: String, rawJson: String): List<DomainDnsRecord> {
            if (rawJson.isBlank() || !rawJson.trimStart().startsWith("{")) return emptyList()
            val obj = JSONObject(rawJson)
            val answer = obj.optJSONArray("Answer") ?: return emptyList()
            return (0 until answer.length()).mapNotNull { i ->
                val entry = answer.optJSONObject(i) ?: return@mapNotNull null
                val data = entry.optString("data").trim()
                if (data.isBlank()) return@mapNotNull null
                DomainDnsRecord(
                    recordType = recordType,
                    value = data,
                    ttlSeconds = entry.optInt("TTL", 0),
                )
            }
        }

        fun parseCrtShSubdomains(rawJson: String): List<String> {
            if (rawJson.isBlank() || !rawJson.trimStart().startsWith("[")) return emptyList()
            val arr = JSONArray(rawJson)
            return (0 until minOf(arr.length(), 80))
                .mapNotNull { i -> arr.optJSONObject(i)?.optString("name_value")?.trim() }
                .flatMap { it.lines() }
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() && !it.startsWith("*") }
                .distinct()
                .take(25)
        }

        fun parseNvdCves(rawJson: String, checkedAtMillis: Long): List<WebSource> {
            if (rawJson.isBlank() || !rawJson.trimStart().startsWith("{")) return emptyList()
            val vulns = JSONObject(rawJson).optJSONArray("vulnerabilities") ?: return emptyList()
            return (0 until vulns.length()).mapNotNull { i ->
                val cve = vulns.optJSONObject(i)?.optJSONObject("cve") ?: return@mapNotNull null
                val id = cve.optString("id").trim()
                if (id.isBlank()) return@mapNotNull null
                val descs = cve.optJSONArray("descriptions")
                val englishDesc = (0 until (descs?.length() ?: 0))
                    .mapNotNull { d -> descs?.optJSONObject(d) }
                    .firstOrNull { it.optString("lang") == "en" }
                    ?.optString("value")
                    ?.replace(Regex("\\s+"), " ")
                    ?.trim()
                    ?.take(380)
                    .orEmpty()
                WebSource(
                    refId = "N${i + 1}",
                    title = "$id Security Advisory",
                    url = "https://nvd.nist.gov/vuln/detail/$id",
                    platform = SourcePlatform.SECURITY,
                    snippet = englishDesc.ifBlank { "Public CVE vulnerability entry $id in NIST NVD." },
                    meta = "NIST NVD Security Index",
                    evidenceLabel = EvidenceLabel.CONFIRMED_BY_PROVIDER,
                    checkedAtMillis = checkedAtMillis,
                )
            }
        }

        private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
    }
}
