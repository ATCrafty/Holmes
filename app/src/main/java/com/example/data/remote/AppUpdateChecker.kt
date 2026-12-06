package com.example.data.remote

import android.content.Context
import android.os.Build
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val matchedAssetUrl: String,
    val matchedAssetName: String,
    val matchedAbiLabel: String,
    val isUpdateAvailable: Boolean,
)

sealed interface UpdateCheckResult {
    data class Available(val info: AppUpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String, val latestVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object AppUpdateChecker {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    fun currentVersionDisplay(): String {
        val raw = BuildConfig.VERSION_NAME.trim()
        return if (raw.startsWith("V", ignoreCase = true)) raw.uppercase() else "V$raw"
    }

    /**
     * Cleans stale temporary caches when upgrading from an older version or before launching an update.
     * Note: Android's system package installer replaces and removes the previous APK binary on upgrade
     * when the new signed package shares the same applicationId and has a higher versionCode.
     */
    fun cleanupOldArtifacts(context: Context): Int {
        var deletedFiles = 0
        val appContext = context.applicationContext
        val targets = listOf(
            File(appContext.cacheDir, "camera"),
            File(appContext.cacheDir, "updates"),
            File(appContext.filesDir, "legacy_exports"),
        )
        targets.forEach { dir ->
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.forEach { file ->
                    if (file.deleteRecursively()) {
                        deletedFiles++
                    }
                }
            }
        }
        return deletedFiles
    }

    suspend fun checkForUpdate(
        repoSlug: String,
        githubToken: String = "",
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val normalizedRepo = normalizeRepoSlug(repoSlug)
        if (normalizedRepo.isBlank()) {
            return@withContext UpdateCheckResult.Error(
                "Enter a GitHub repository (owner/repo) to check for updates.",
            )
        }

        val apiUrl = "https://api.github.com/repos/$normalizedRepo/releases/latest"
        val requestBuilder = Request.Builder()
            .url(apiUrl)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Holmes-Android/${BuildConfig.VERSION_NAME}")

        if (githubToken.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${githubToken.trim()}")
        }

        return@withContext try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val hint = when (response.code) {
                        404 -> "No published GitHub Release found for '$normalizedRepo'."
                        403, 429 -> "GitHub API rate limit reached. Try again later or add a GitHub token."
                        else -> "Update check returned HTTP ${response.code}."
                    }
                    return@withContext UpdateCheckResult.Error(hint)
                }

                val bodyText = response.body?.string().orEmpty()
                if (bodyText.isBlank()) {
                    return@withContext UpdateCheckResult.Error("Empty response from GitHub Releases.")
                }

                val json = JSONObject(bodyText)
                val tagName = json.optString("tag_name").trim()
                val releaseTitle = json.optString("name").ifBlank { tagName }
                val releaseNotes = json.optString("body").ifBlank { "New Holmes release available." }
                val htmlUrl = json.optString("html_url")
                    .ifBlank { "https://github.com/$normalizedRepo/releases/latest" }

                val assetsArray = json.optJSONArray("assets")
                val apkAssets = mutableListOf<Pair<String, String>>()
                if (assetsArray != null) {
                    for (i in 0 until assetsArray.length()) {
                        val asset = assetsArray.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        val downloadUrl = asset.optString("browser_download_url")
                        if (name.endsWith(".apk", ignoreCase = true) && downloadUrl.startsWith("https://")) {
                            apkAssets += name to downloadUrl
                        }
                    }
                }

                val (matchedName, matchedUrl, abiLabel) = selectBestApkAsset(apkAssets, htmlUrl)
                val currentVer = currentVersionDisplay()
                val latestVer = if (tagName.isBlank()) currentVer else {
                    if (tagName.startsWith("v", ignoreCase = true)) "V${tagName.drop(1)}" else "V$tagName"
                }

                val newer = isRemoteVersionNewer(
                    current = BuildConfig.VERSION_NAME,
                    remote = tagName,
                )

                if (newer) {
                    UpdateCheckResult.Available(
                        AppUpdateInfo(
                            currentVersion = currentVer,
                            latestVersion = latestVer,
                            releaseTitle = releaseTitle,
                            releaseNotes = releaseNotes,
                            releasePageUrl = htmlUrl,
                            matchedAssetUrl = matchedUrl,
                            matchedAssetName = matchedName,
                            matchedAbiLabel = abiLabel,
                            isUpdateAvailable = true,
                        ),
                    )
                } else {
                    UpdateCheckResult.UpToDate(
                        currentVersion = currentVer,
                        latestVersion = latestVer,
                    )
                }
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Unable to reach update server.")
        }
    }

    internal fun normalizeRepoSlug(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removeSuffix(".git")
            .trim('/')
        val parts = trimmed.split("/").filter { it.isNotBlank() }
        return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else ""
    }

    internal fun isRemoteVersionNewer(current: String, remote: String): Boolean {
        val currentParts = parseVersionParts(current)
        val remoteParts = parseVersionParts(remote)
        if (currentParts.isEmpty() || remoteParts.isEmpty()) return false
        val maxLen = maxOf(currentParts.size, remoteParts.size)
        for (i in 0 until maxLen) {
            val c = currentParts.getOrElse(i) { 0 }
            val r = remoteParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        return Regex("\\d+")
            .findAll(cleaned)
            .mapNotNull { it.value.toIntOrNull() }
            .toList()
    }

    private fun selectBestApkAsset(
        assets: List<Pair<String, String>>,
        fallbackUrl: String,
    ): Triple<String, String, String> {
        if (assets.isEmpty()) {
            return Triple("Release Page", fallbackUrl, primaryDeviceAbi())
        }

        val supportedAbis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        for (abi in supportedAbis) {
            val match = when (abi) {
                "arm64-v8a" -> assets.firstOrNull { (name, _) ->
                    name.contains("arm64", ignoreCase = true)
                }
                "armeabi-v7a" -> assets.firstOrNull { (name, _) ->
                    name.contains("armeabi-v7a", ignoreCase = true) ||
                        name.contains("arm32", ignoreCase = true)
                }
                "x86_64" -> assets.firstOrNull { (name, _) ->
                    name.contains("x86_64", ignoreCase = true) ||
                        name.contains("amd64", ignoreCase = true)
                }
                else -> null
            }
            if (match != null) {
                return Triple(match.first, match.second, abi)
            }
        }

        val universal = assets.firstOrNull { (name, _) ->
            name.contains("universal", ignoreCase = true)
        } ?: assets.first()

        return Triple(universal.first, universal.second, primaryDeviceAbi())
    }

    private fun primaryDeviceAbi(): String =
        Build.SUPPORTED_ABIS?.firstOrNull()?.takeIf { it.isNotBlank() } ?: "universal"
}
