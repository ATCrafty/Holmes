package com.example.data.remote

import android.text.Html
import android.util.Log
import com.example.data.model.EvidenceLabel
import com.example.data.model.ProviderHealth
import com.example.data.model.ProviderStatus
import com.example.data.model.ResearchModelTier
import com.example.data.model.SearchScope
import com.example.data.model.SourcePlatform
import com.example.data.model.WebSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val TAG = "WebInvestigationService"
private const val HOLMES_USER_AGENT =
    "android:com.aistudio.sherlockholmes.krmqvx:v3.0 (Holmes clearnet & photo OSINT client)"

class WebInvestigationService(
    private val githubTokenProvider: () -> String = { "" },
) {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val nodeHealthMap = ConcurrentHashMap<String, ProviderHealth>()

    fun snapshotProviderHealth(): List<ProviderHealth> =
        nodeHealthMap.values.sortedBy { it.providerName }

    fun resetProviderHealth() {
        nodeHealthMap.clear()
    }

    private fun recordNodeHealth(nodeName: String, foundCount: Int) {
        val existing = nodeHealthMap[nodeName]
        if (existing != null && existing.status != ProviderStatus.OK && existing.status != ProviderStatus.NO_MATCH) {
            return
        }
        nodeHealthMap[nodeName] = ProviderHealth(
            providerName = nodeName,
            status = if (foundCount > 0) ProviderStatus.OK else ProviderStatus.NO_MATCH,
            detail = if (foundCount > 0) "$foundCount result(s) retrieved" else "0 matches",
            itemCount = foundCount,
            checkedAtMillis = System.currentTimeMillis(),
        )
    }

    suspend fun searchWaveOne(
        query: String,
        alternateQueries: List<String> = emptyList(),
        scope: SearchScope,
        tier: ResearchModelTier,
        onNodeComplete: suspend (nodeName: String, found: List<WebSource>) -> Unit = { _, _ -> },
    ): List<WebSource> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        require(trimmed.isNotBlank()) { "Query cannot be blank." }
        resetProviderHealth()

        val includeSocial = scope == SearchScope.ALL || scope == SearchScope.SOCIAL
        val includeWiki = scope == SearchScope.ALL || scope == SearchScope.WIKIPEDIA
        val includeForums = scope == SearchScope.ALL || scope == SearchScope.FORUMS
        val includeArchive = scope == SearchScope.ALL || scope == SearchScope.DEEP_ARCHIVE

        val redditLimit = when (tier) {
            ResearchModelTier.ALPHA -> 4
            ResearchModelTier.PRO -> 6
            ResearchModelTier.ULTRA -> 8
            ResearchModelTier.MAX -> 12
        }
        val fetchComments = tier != ResearchModelTier.ALPHA
        val secondaryQuery = alternateQueries.firstOrNull()?.takeIf { it.isNotBlank() } ?: trimmed

        coroutineScope {
            val tasks = buildList {
                if (includeWiki) {
                    add(
                        async {
                            fetchWikipediaSources(trimmed, tier).also {
                                onNodeComplete("Wikipedia", it)
                            }
                        },
                    )
                    if (tier.depthLevel >= 2 || alternateQueries.isNotEmpty()) {
                        add(
                            async {
                                fetchWikimediaCommonsSources(secondaryQuery).also {
                                    onNodeComplete("Wikimedia Commons", it)
                                }
                            },
                        )
                    }
                }
                if (includeSocial) {
                    add(
                        async {
                            fetchRedditSources(trimmed, redditLimit, fetchComments).also {
                                onNodeComplete("Reddit", it)
                            }
                        },
                    )
                    if (tier.depthLevel >= 2) {
                        add(
                            async {
                                fetchBlueskySources(trimmed).also {
                                    onNodeComplete("Bluesky Social", it)
                                }
                            },
                        )
                    }
                    if (tier.depthLevel >= 3) {
                        add(
                            async {
                                fetchMastodonSources(secondaryQuery).also {
                                    onNodeComplete("Mastodon Fediverse", it)
                                }
                            },
                        )
                    }
                }
                if (includeForums) {
                    if (tier.depthLevel >= 2) {
                        add(
                            async {
                                fetchHackerNewsSources(trimmed, fetchComments).also {
                                    onNodeComplete("Hacker News", it)
                                }
                            },
                        )
                        add(
                            async {
                                fetchStackExchangeSources(trimmed).also {
                                    onNodeComplete("StackOverflow", it)
                                }
                            },
                        )
                    }
                }
                if ((includeForums || includeSocial) && tier.depthLevel >= 3) {
                    add(
                        async {
                            fetchGitHubSources(trimmed).also {
                                onNodeComplete("GitHub", it)
                            }
                        },
                    )
                }
                if (includeArchive && tier.depthLevel >= 3) {
                    add(
                        async {
                            fetchArxivSources(trimmed).also {
                                onNodeComplete("arXiv Papers", it)
                            }
                        },
                    )
                    add(
                        async {
                            fetchOpenAlexSources(trimmed).also {
                                onNodeComplete("OpenAlex Archive", it)
                            }
                        },
                    )
                    add(
                        async {
                            fetchInternetArchiveSources(trimmed).also {
                                onNodeComplete("Internet Archive", it)
                            }
                        },
                    )
                    add(
                        async {
                            fetchNvdCveSources(trimmed).also {
                                onNodeComplete("NVD Security CVE", it)
                            }
                        },
                    )
                }
                if ((includeArchive || scope == SearchScope.ALL) && looksLikeDomain(trimmed)) {
                    add(
                        async {
                            fetchDomainOsintSources(trimmed).also {
                                onNodeComplete("Domain OSINT & Wayback", it)
                            }
                        },
                    )
                }
                if (scope == SearchScope.ALL) {
                    add(
                        async {
                            fetchDuckDuckGoAbstract(trimmed).also {
                                onNodeComplete("DuckDuckGo Index", it)
                            }
                        },
                    )
                }
            }
            tasks.awaitAll().flatten()
        }
    }

    suspend fun searchDeepeningWave(
        subQuery: String,
        scope: SearchScope,
        includeExtraArchives: Boolean,
        onNodeComplete: suspend (nodeName: String, found: List<WebSource>) -> Unit = { _, _ -> },
    ): List<WebSource> = withContext(Dispatchers.IO) {
        val includeSocial = scope == SearchScope.ALL || scope == SearchScope.SOCIAL
        val includeWiki = scope == SearchScope.ALL || scope == SearchScope.WIKIPEDIA
        val includeForums = scope == SearchScope.ALL || scope == SearchScope.FORUMS
        val includeArchive = scope == SearchScope.ALL || scope == SearchScope.DEEP_ARCHIVE

        coroutineScope {
            val tasks = buildList {
                if (includeSocial) {
                    add(
                        async {
                            fetchRedditSources(subQuery, limit = 5, fetchComments = true).also {
                                onNodeComplete("Reddit Deep ($subQuery)", it)
                            }
                        },
                    )
                    add(
                        async {
                            fetchBlueskySources(subQuery).also {
                                onNodeComplete("Bluesky ($subQuery)", it)
                            }
                        },
                    )
                }
                if (includeForums) {
                    add(
                        async {
                            fetchHackerNewsSources(subQuery, fetchComments = true).also {
                                onNodeComplete("HN Deep ($subQuery)", it)
                            }
                        },
                    )
                }
                if (includeWiki) {
                    add(
                        async {
                            fetchWikimediaCommonsSources(subQuery).also {
                                onNodeComplete("Wikimedia ($subQuery)", it)
                            }
                        },
                    )
                }
                if (includeArchive || includeExtraArchives) {
                    add(
                        async {
                            fetchArxivSources(subQuery).also {
                                onNodeComplete("arXiv ($subQuery)", it)
                            }
                        },
                    )
                    add(
                        async {
                            fetchOpenAlexSources(subQuery).also {
                                onNodeComplete("OpenAlex ($subQuery)", it)
                            }
                        },
                    )
                    add(
                        async {
                            fetchInternetArchiveSources(subQuery).also {
                                onNodeComplete("Archive.org ($subQuery)", it)
                            }
                        },
                    )
                }
                if (looksLikeDomain(subQuery)) {
                    add(
                        async {
                            fetchDomainOsintSources(subQuery).also {
                                onNodeComplete("OSINT ($subQuery)", it)
                            }
                        },
                    )
                }
            }
            tasks.awaitAll().flatten()
        }
    }

    fun finalizeSources(
        rawSources: List<WebSource>,
        tier: ResearchModelTier,
    ): List<WebSource> {
        val limit = when (tier) {
            ResearchModelTier.ALPHA -> 12
            ResearchModelTier.PRO -> 20
            ResearchModelTier.ULTRA -> 30
            ResearchModelTier.MAX -> 48
        }
        val deduplicated = rawSources
            .filter { it.url.isNotBlank() && it.title.isNotBlank() }
            .distinctBy { canonicalizeUrl(it.url) }
            .take(limit)

        val counters = mutableMapOf<String, Int>()
        return deduplicated.map { src ->
            val code = src.platform.badgeCode
            val nextNum = (counters[code] ?: 0) + 1
            counters[code] = nextNum
            val defaultLabel = when (src.platform) {
                SourcePlatform.WIKIPEDIA,
                SourcePlatform.SECURITY,
                SourcePlatform.GITHUB,
                SourcePlatform.BREACH,
                SourcePlatform.DNS,
                -> EvidenceLabel.CONFIRMED_BY_PROVIDER
                else -> EvidenceLabel.REPORTED_BY_EXTERNAL_SOURCE
            }
            src.copy(
                refId = "$code$nextNum",
                evidenceLabel = defaultLabel,
            )
        }
    }

    fun canonicalizeUrl(rawUrl: String): String =
        rawUrl.trim()
            .lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .substringBefore("#")
            .trimEnd('/')

    private suspend fun fetchRedditSources(
        query: String,
        limit: Int,
        fetchComments: Boolean,
    ): List<WebSource> = coroutineScope {
        try {
            val encoded = encode(query)
            val url = "https://www.reddit.com/search.json?q=$encoded&sort=relevance&limit=$limit&raw_json=1"
            val body = executeGet(url) ?: return@coroutineScope fetchRedditFallback(encoded, limit)
            val children = JSONObject(body)
                .optJSONObject("data")
                ?.optJSONArray("children") ?: return@coroutineScope emptyList()

            val rawPosts = (0 until children.length()).mapNotNull { i ->
                val data = children.optJSONObject(i)?.optJSONObject("data") ?: return@mapNotNull null
                val title = data.optString("title").trim()
                if (title.isBlank()) return@mapNotNull null
                val permalink = data.optString("permalink").trim()
                val fullUrl = if (permalink.startsWith("/")) {
                    "https://www.reddit.com$permalink"
                } else {
                    data.optString("url").ifBlank { "https://www.reddit.com" }
                }
                val subreddit = data.optString("subreddit_name_prefixed").ifBlank { "Reddit" }
                val selftext = cleanText(data.optString("selftext")).take(450)
                val score = data.optInt("score", 0)
                val numComments = data.optInt("num_comments", 0)
                val author = data.optString("author").ifBlank { "redditor" }

                Triple(
                    WebSource(
                        title = title,
                        url = fullUrl,
                        platform = SourcePlatform.REDDIT,
                        snippet = selftext.ifBlank { "Discussion in $subreddit by u/$author ($numComments comments)." },
                        meta = "$subreddit • u/$author",
                        score = score,
                        commentsCount = numComments,
                    ),
                    permalink,
                    numComments,
                )
            }

            rawPosts.mapIndexed { index, (source, permalink, numComments) ->
                async {
                    if (fetchComments && index < 3 && permalink.startsWith("/") && numComments > 0) {
                        source.copy(topComments = fetchRedditTopComments(permalink))
                    } else {
                        source
                    }
                }
            }.awaitAll()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Reddit fetch failed: ${e.message}")
            fetchRedditFallback(encode(query), limit)
        }
    }

    private fun fetchRedditFallback(encodedQuery: String, limit: Int): List<WebSource> {
        return try {
            val url = "https://api.pullpush.io/reddit/search/submission/?q=$encodedQuery&size=$limit"
            val body = executeGet(url) ?: return emptyList()
            val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
            (0 until data.length()).mapNotNull { i ->
                val obj = data.optJSONObject(i) ?: return@mapNotNull null
                val title = obj.optString("title").trim()
                if (title.isBlank()) return@mapNotNull null
                val sub = obj.optString("subreddit").let { if (it.isNotBlank()) "r/$it" else "Reddit" }
                val permalink = obj.optString("permalink")
                val link = if (permalink.startsWith("/")) "https://www.reddit.com$permalink" else obj.optString("full_link")
                val selftext = cleanText(obj.optString("selftext")).take(400)
                WebSource(
                    title = title,
                    url = link.ifBlank { "https://www.reddit.com" },
                    platform = SourcePlatform.REDDIT,
                    snippet = selftext.ifBlank { "Community thread on $sub." },
                    meta = sub,
                    score = obj.optInt("score", 0),
                    commentsCount = obj.optInt("num_comments", 0),
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Reddit fallback failed: ${e.message}")
            emptyList()
        }
    }

    private fun fetchRedditTopComments(permalink: String): List<String> {
        return try {
            val url = "https://www.reddit.com$permalink.json?limit=4&sort=top&raw_json=1"
            val body = executeGet(url) ?: return emptyList()
            val arr = JSONArray(body)
            if (arr.length() < 2) return emptyList()
            val children = arr.optJSONObject(1)
                ?.optJSONObject("data")
                ?.optJSONArray("children") ?: return emptyList()

            (0 until children.length()).mapNotNull { idx ->
                val commentData = children.optJSONObject(idx)?.optJSONObject("data") ?: return@mapNotNull null
                val text = cleanText(commentData.optString("body")).take(280)
                if (text.isBlank() || text == "[deleted]" || text == "[removed]") null else text
            }.take(3)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun fetchBlueskySources(query: String): List<WebSource> = coroutineScope {
        val cleanQuery = query.removePrefix("@").trim()
        val postsTask = async {
            try {
                val url = "https://public.api.bsky.app/xrpc/app.bsky.feed.searchPosts?q=${encode(cleanQuery)}&limit=5"
                val body = executeGet(url) ?: return@async emptyList()
                val posts = JSONObject(body).optJSONArray("posts") ?: return@async emptyList()
                (0 until posts.length()).mapNotNull { i ->
                    val post = posts.optJSONObject(i) ?: return@mapNotNull null
                    val author = post.optJSONObject("author")
                    val handle = author?.optString("handle").orEmpty().ifBlank { "bsky.social" }
                    val displayName = author?.optString("displayName").orEmpty().ifBlank { handle }
                    val record = post.optJSONObject("record")
                    val text = cleanText(record?.optString("text").orEmpty()).take(400)
                    if (text.isBlank()) return@mapNotNull null
                    val uri = post.optString("uri")
                    val rkey = uri.substringAfterLast("/", "")
                    val postUrl = if (rkey.isNotBlank()) "https://bsky.app/profile/$handle/post/$rkey" else "https://bsky.app/profile/$handle"
                    WebSource(
                        title = "$displayName (@$handle) on Bluesky",
                        url = postUrl,
                        platform = SourcePlatform.SOCIAL,
                        snippet = text,
                        meta = "Bluesky • @$handle",
                        score = post.optInt("likeCount", 0),
                        commentsCount = post.optInt("replyCount", 0),
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Bluesky posts failed: ${e.message}")
                emptyList()
            }
        }

        val actorsTask = async {
            try {
                val url = "https://public.api.bsky.app/xrpc/app.bsky.actor.searchActors?q=${encode(cleanQuery)}&limit=3"
                val body = executeGet(url) ?: return@async emptyList()
                val actors = JSONObject(body).optJSONArray("actors") ?: return@async emptyList()
                (0 until actors.length()).mapNotNull { i ->
                    val actor = actors.optJSONObject(i) ?: return@mapNotNull null
                    val handle = actor.optString("handle").trim()
                    if (handle.isBlank()) return@mapNotNull null
                    val name = actor.optString("displayName").trim().ifBlank { handle }
                    val bio = cleanText(actor.optString("description")).take(300)
                    WebSource(
                        title = "Profile: $name (@$handle)",
                        url = "https://bsky.app/profile/$handle",
                        platform = SourcePlatform.SOCIAL,
                        snippet = bio.ifBlank { "Public Bluesky profile @$handle." },
                        meta = "Bluesky Profile",
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        actorsTask.await() + postsTask.await()
    }

    private fun fetchMastodonSources(query: String): List<WebSource> {
        return try {
            val url = "https://mastodon.social/api/v2/search?q=${encode(query)}&limit=4&resolve=false"
            val body = executeGet(url) ?: return emptyList()
            val json = JSONObject(body)
            val results = mutableListOf<WebSource>()

            val accounts = json.optJSONArray("accounts")
            if (accounts != null) {
                for (i in 0 until minOf(accounts.length(), 2)) {
                    val acc = accounts.optJSONObject(i) ?: continue
                    val acct = acc.optString("acct").trim()
                    val display = acc.optString("display_name").trim().ifBlank { acct }
                    val profileUrl = acc.optString("url").trim()
                    val note = stripHtml(acc.optString("note")).take(280)
                    if (profileUrl.isNotBlank()) {
                        results.add(
                            WebSource(
                                title = "Mastodon Account: $display (@$acct)",
                                url = profileUrl,
                                platform = SourcePlatform.SOCIAL,
                                snippet = note.ifBlank { "Public Fediverse account @$acct." },
                                meta = "Mastodon Profile",
                                score = acc.optInt("followers_count", 0),
                            ),
                        )
                    }
                }
            }

            val statuses = json.optJSONArray("statuses")
            if (statuses != null) {
                for (i in 0 until minOf(statuses.length(), 3)) {
                    val st = statuses.optJSONObject(i) ?: continue
                    val acc = st.optJSONObject("account")
                    val acct = acc?.optString("acct").orEmpty().ifBlank { "mastodon" }
                    val statusUrl = st.optString("url").trim()
                    val content = stripHtml(st.optString("content")).take(360)
                    if (statusUrl.isNotBlank() && content.isNotBlank()) {
                        results.add(
                            WebSource(
                                title = "@$acct on Mastodon",
                                url = statusUrl,
                                platform = SourcePlatform.SOCIAL,
                                snippet = content,
                                meta = "Mastodon Post",
                                score = st.optInt("favourites_count", 0),
                                commentsCount = st.optInt("replies_count", 0),
                            ),
                        )
                    }
                }
            }
            results
        } catch (e: Exception) {
            Log.w(TAG, "Mastodon fetch failed: ${e.message}")
            emptyList()
        }
    }

    private suspend fun fetchGitHubSources(query: String): List<WebSource> = coroutineScope {
        val cleanQuery = query.removePrefix("@").trim()
        val token = githubTokenProvider().trim().ifBlank { null }
        val usersTask = async {
            try {
                val url = "https://api.github.com/search/users?q=${encode(cleanQuery)}&per_page=3"
                val body = executeGet(url, bearerToken = token) ?: return@async emptyList()
                val items = JSONObject(body).optJSONArray("items") ?: return@async emptyList()
                (0 until items.length()).mapNotNull { i ->
                    val user = items.optJSONObject(i) ?: return@mapNotNull null
                    val login = user.optString("login").trim()
                    if (login.isBlank()) return@mapNotNull null
                    val htmlUrl = user.optString("html_url").ifBlank { "https://github.com/$login" }
                    val type = user.optString("type").ifBlank { "User" }
                    WebSource(
                        title = "GitHub $type: @$login",
                        url = htmlUrl,
                        platform = SourcePlatform.GITHUB,
                        snippet = "Public developer account on GitHub ($htmlUrl).",
                        meta = "GitHub Profile • $type",
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        val reposTask = async {
            try {
                val url = "https://api.github.com/search/repositories?q=${encode(cleanQuery)}&sort=stars&per_page=4"
                val body = executeGet(url, bearerToken = token) ?: return@async emptyList()
                val items = JSONObject(body).optJSONArray("items") ?: return@async emptyList()
                (0 until items.length()).mapNotNull { i ->
                    val repo = items.optJSONObject(i) ?: return@mapNotNull null
                    val fullName = repo.optString("full_name").trim()
                    if (fullName.isBlank()) return@mapNotNull null
                    val desc = cleanText(repo.optString("description")).take(350)
                    val stars = repo.optInt("stargazers_count", 0)
                    val lang = repo.optString("language").ifBlank { "Code" }
                    WebSource(
                        title = fullName,
                        url = repo.optString("html_url"),
                        platform = SourcePlatform.GITHUB,
                        snippet = desc.ifBlank { "Open-source $lang repository ($stars stars)." },
                        meta = "GitHub • $lang",
                        score = stars,
                    )
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        usersTask.await() + reposTask.await()
    }

    private suspend fun fetchWikipediaSources(
        query: String,
        tier: ResearchModelTier,
    ): List<WebSource> = coroutineScope {
        try {
            val srLimit = if (tier == ResearchModelTier.ALPHA) 2 else 4
            val url =
                "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=${encode(query)}&format=json&utf8=1&srlimit=$srLimit"
            val body = executeGet(url) ?: return@coroutineScope emptyList()
            val results = JSONObject(body)
                .optJSONObject("query")
                ?.optJSONArray("search") ?: return@coroutineScope emptyList()

            val items = (0 until results.length()).mapNotNull { i ->
                val obj = results.optJSONObject(i) ?: return@mapNotNull null
                val title = obj.optString("title").trim()
                if (title.isBlank()) return@mapNotNull null
                val snippet = stripHtml(obj.optString("snippet")).take(350)
                val wordCount = obj.optInt("wordcount", 0)
                Triple(title, snippet, wordCount)
            }

            items.mapIndexed { index, (title, searchSnippet, wordCount) ->
                async {
                    val restSummary = if (index < 2) fetchWikipediaRestSummary(title) else null
                    val slug = URLEncoder.encode(title.replace(" ", "_"), "UTF-8")
                    val pageUrl = restSummary?.second ?: "https://en.wikipedia.org/wiki/$slug"
                    val extract = restSummary?.first?.take(550).orEmpty().ifBlank { searchSnippet }
                    WebSource(
                        title = title,
                        url = pageUrl,
                        platform = SourcePlatform.WIKIPEDIA,
                        snippet = extract,
                        meta = if (wordCount > 0) "Wikipedia • $wordCount words" else "Wikipedia",
                    )
                }
            }.awaitAll()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Wikipedia fetch failed: ${e.message}")
            emptyList()
        }
    }

    private fun fetchWikipediaRestSummary(title: String): Pair<String, String>? {
        return try {
            val encodedTitle = URLEncoder.encode(title.replace(" ", "_"), "UTF-8").replace("+", "%20")
            val url = "https://en.wikipedia.org/api/rest_v1/page/summary/$encodedTitle"
            val body = executeGet(url) ?: return null
            val json = JSONObject(body)
            val extract = json.optString("extract").trim()
            val pageUrl = json.optJSONObject("content_urls")
                ?.optJSONObject("mobile")
                ?.optString("page")
                ?.ifBlank { null }
                ?: "https://en.wikipedia.org/wiki/$encodedTitle"
            if (extract.isBlank()) null else extract to pageUrl
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchWikimediaCommonsSources(query: String): List<WebSource> {
        return try {
            val url =
                "https://commons.wikimedia.org/w/api.php?action=query&list=search&srnamespace=6&srsearch=${encode(query)}&format=json&utf8=1&srlimit=3"
            val body = executeGet(url) ?: return emptyList()
            val results = JSONObject(body)
                .optJSONObject("query")
                ?.optJSONArray("search") ?: return emptyList()
            (0 until results.length()).mapNotNull { i ->
                val obj = results.optJSONObject(i) ?: return@mapNotNull null
                val title = obj.optString("title").trim()
                if (title.isBlank()) return@mapNotNull null
                val slug = URLEncoder.encode(title.replace(" ", "_"), "UTF-8")
                val snippet = stripHtml(obj.optString("snippet")).take(320)
                WebSource(
                    title = title.removePrefix("File:"),
                    url = "https://commons.wikimedia.org/wiki/$slug",
                    platform = SourcePlatform.WIKIPEDIA,
                    snippet = snippet.ifBlank { "Public image/media file on Wikimedia Commons." },
                    meta = "Wikimedia Commons Media",
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Wikimedia Commons fetch failed: ${e.message}")
            emptyList()
        }
    }

    private suspend fun fetchHackerNewsSources(
        query: String,
        fetchComments: Boolean,
    ): List<WebSource> = coroutineScope {
        try {
            val url = "https://hn.algolia.com/api/v1/search?query=${encode(query)}&tags=story&hitsPerPage=5"
            val body = executeGet(url) ?: return@coroutineScope emptyList()
            val hits = JSONObject(body).optJSONArray("hits") ?: return@coroutineScope emptyList()

            val stories = (0 until hits.length()).mapNotNull { i ->
                val hit = hits.optJSONObject(i) ?: return@mapNotNull null
                val title = hit.optString("title").trim()
                if (title.isBlank()) return@mapNotNull null
                val objectId = hit.optString("objectID")
                val articleUrl = hit.optString("url").ifBlank {
                    "https://news.ycombinator.com/item?id=$objectId"
                }
                val storyText = stripHtml(hit.optString("story_text")).take(400)
                val points = hit.optInt("points", 0)
                val numComments = hit.optInt("num_comments", 0)
                val author = hit.optString("author").ifBlank { "hn_user" }

                Pair(
                    WebSource(
                        title = title,
                        url = articleUrl,
                        platform = SourcePlatform.FORUM,
                        snippet = storyText.ifBlank { "Hacker News forum thread ($points pts, $numComments comments)." },
                        meta = "Hacker News • @$author",
                        score = points,
                        commentsCount = numComments,
                    ),
                    objectId,
                )
            }

            stories.mapIndexed { index, (source, storyId) ->
                async {
                    if (fetchComments && index < 2 && storyId.isNotBlank() && source.commentsCount > 0) {
                        source.copy(topComments = fetchHackerNewsComments(storyId))
                    } else {
                        source
                    }
                }
            }.awaitAll()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Hacker News fetch failed: ${e.message}")
            emptyList()
        }
    }

    private fun fetchHackerNewsComments(storyId: String): List<String> {
        return try {
            val url = "https://hn.algolia.com/api/v1/search?tags=comment,story_$storyId&hitsPerPage=3"
            val body = executeGet(url) ?: return emptyList()
            val hits = JSONObject(body).optJSONArray("hits") ?: return emptyList()
            (0 until hits.length()).mapNotNull { idx ->
                val text = stripHtml(hits.optJSONObject(idx)?.optString("comment_text").orEmpty()).take(260)
                text.ifBlank { null }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun fetchStackExchangeSources(query: String): List<WebSource> {
        return try {
            val url =
                "https://api.stackexchange.com/2.3/search/advanced?order=desc&sort=relevance&q=${encode(query)}&site=stackoverflow&pagesize=4&filter=withbody"
            val body = executeGet(url) ?: return emptyList()
            val items = JSONObject(body).optJSONArray("items") ?: return emptyList()
            (0 until items.length()).mapNotNull { i ->
                val obj = items.optJSONObject(i) ?: return@mapNotNull null
                val title = stripHtml(obj.optString("title")).trim()
                if (title.isBlank()) return@mapNotNull null
                val link = obj.optString("link").ifBlank { "https://stackoverflow.com" }
                val rawBody = stripHtml(obj.optString("body")).take(400)
                val score = obj.optInt("score", 0)
                val answers = obj.optInt("answer_count", 0)
                val answered = obj.optBoolean("is_answered", false)
                WebSource(
                    title = title,
                    url = link,
                    platform = SourcePlatform.QA,
                    snippet = rawBody.ifBlank { "StackOverflow Q&A ($answers answers)." },
                    meta = "StackOverflow • ${if (answered) "Answered" else "Open"}",
                    score = score,
                    commentsCount = answers,
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "StackExchange fetch failed: ${e.message}")
            emptyList()
        }
    }

    private fun fetchArxivSources(query: String): List<WebSource> {
        return try {
            val url = "https://export.arxiv.org/api/query?search_query=all:${encode(query)}&start=0&max_results=4"
            val body = executeGet(url, accept = "application/atom+xml") ?: return emptyList()
            val factory = XmlPullParserFactory.newInstance()
            val parser = factory.newPullParser()
            parser.setInput(StringReader(body))

            val results = mutableListOf<WebSource>()
            var inEntry = false
            var tag = ""
            var title = ""
            var summary = ""
            var entryId = ""

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        tag = parser.name
                        if (tag == "entry") {
                            inEntry = true
                            title = ""
                            summary = ""
                            entryId = ""
                        }
                    }
                    XmlPullParser.TEXT -> if (inEntry) {
                        when (tag) {
                            "title" -> title += parser.text
                            "summary" -> summary += parser.text
                            "id" -> entryId += parser.text
                        }
                    }
                    XmlPullParser.END_TAG -> if (parser.name == "entry" && inEntry) {
                        val cleanTitle = cleanText(title)
                        val cleanSummary = cleanText(summary).take(450)
                        val cleanUrl = cleanText(entryId)
                        if (cleanTitle.isNotBlank() && cleanUrl.isNotBlank()) {
                            results.add(
                                WebSource(
                                    title = cleanTitle,
                                    url = cleanUrl,
                                    platform = SourcePlatform.ARCHIVE,
                                    snippet = cleanSummary,
                                    meta = "arXiv Research Paper",
                                ),
                            )
                        }
                        inEntry = false
                    }
                }
                eventType = parser.next()
            }
            results
        } catch (e: Exception) {
            Log.w(TAG, "arXiv fetch failed: ${e.message}")
            emptyList()
        }
    }

    private fun fetchOpenAlexSources(query: String): List<WebSource> {
        return try {
            val url = "https://api.openalex.org/works?search=${encode(query)}&per-page=3"
            val body = executeGet(url) ?: return emptyList()
            val results = JSONObject(body).optJSONArray("results") ?: return emptyList()
            (0 until results.length()).mapNotNull { i ->
                val work = results.optJSONObject(i) ?: return@mapNotNull null
                val title = work.optString("title").trim()
                if (title.isBlank()) return@mapNotNull null
                val landingUrl = work.optJSONObject("primary_location")
                    ?.optString("landing_page_url")
                    ?.ifBlank { null }
                    ?: work.optString("doi").ifBlank { null }
                    ?: work.optString("id")
                val year = work.optInt("publication_year", 0)
                val citedBy = work.optInt("cited_by_count", 0)
                WebSource(
                    title = title,
                    url = landingUrl,
                    platform = SourcePlatform.ARCHIVE,
                    snippet = "Published ${if (year > 0) year else "academic work"} • Cited by $citedBy papers.",
                    meta = "OpenAlex Scholarly Index",
                    score = citedBy,
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "OpenAlex fetch failed: ${e.message}")
            emptyList()
        }
    }

    private fun fetchInternetArchiveSources(query: String): List<WebSource> {
        return try {
            val url =
                "https://archive.org/advancedsearch.php?q=${encode(query)}&fl[]=identifier,title,description,mediatype,downloads&sort[]=downloads+desc&rows=4&output=json"
            val body = executeGet(url) ?: return emptyList()
            val docs = JSONObject(body)
                .optJSONObject("response")
                ?.optJSONArray("docs") ?: return emptyList()

            (0 until docs.length()).mapNotNull { i ->
                val doc = docs.optJSONObject(i) ?: return@mapNotNull null
                val identifier = doc.optString("identifier").trim()
                val title = doc.optString("title").trim().ifBlank { identifier }
                if (identifier.isBlank()) return@mapNotNull null
                val desc = cleanText(doc.optString("description")).take(400)
                val mediaType = doc.optString("mediatype").ifBlank { "archive" }
                val downloads = doc.optInt("downloads", 0)
                WebSource(
                    title = title,
                    url = "https://archive.org/details/$identifier",
                    platform = SourcePlatform.ARCHIVE,
                    snippet = desc.ifBlank { "Internet Archive ($mediaType) record with $downloads downloads." },
                    meta = "Internet Archive • $mediaType",
                    score = downloads,
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Internet Archive fetch failed: ${e.message}")
            emptyList()
        }
    }

    private fun fetchNvdCveSources(query: String): List<WebSource> {
        return try {
            val url = "https://services.nvd.nist.gov/rest/json/cves/2.0?keywordSearch=${encode(query)}&resultsPerPage=3"
            val body = executeGet(url) ?: return emptyList()
            val vulns = JSONObject(body).optJSONArray("vulnerabilities") ?: return emptyList()
            (0 until vulns.length()).mapNotNull { i ->
                val cve = vulns.optJSONObject(i)?.optJSONObject("cve") ?: return@mapNotNull null
                val id = cve.optString("id").trim()
                if (id.isBlank()) return@mapNotNull null
                val descs = cve.optJSONArray("descriptions")
                val englishDesc = (0 until (descs?.length() ?: 0))
                    .mapNotNull { d -> descs?.optJSONObject(d) }
                    .firstOrNull { it.optString("lang") == "en" }
                    ?.optString("value")
                    ?.let { cleanText(it).take(380) }
                    .orEmpty()
                WebSource(
                    title = "$id Security Advisory",
                    url = "https://nvd.nist.gov/vuln/detail/$id",
                    platform = SourcePlatform.SECURITY,
                    snippet = englishDesc.ifBlank { "Public CVE vulnerability entry $id in NVD." },
                    meta = "NVD CVE Security Index",
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "NVD CVE fetch failed: ${e.message}")
            emptyList()
        }
    }

    private fun fetchDomainOsintSources(domainQuery: String): List<WebSource> {
        val domain = domainQuery.trim().removePrefix("https://").removePrefix("http://").substringBefore("/")
        val results = mutableListOf<WebSource>()
        try {
            val waybackUrl = "https://archive.org/wayback/available?url=${encode(domain)}"
            val body = executeGet(waybackUrl)
            if (body != null) {
                val snap = JSONObject(body)
                    .optJSONObject("archived_snapshots")
                    ?.optJSONObject("closest")
                val snapUrl = snap?.optString("url").orEmpty()
                val timestamp = snap?.optString("timestamp").orEmpty()
                if (snapUrl.isNotBlank()) {
                    results.add(
                        WebSource(
                            title = "Wayback Snapshot: $domain",
                            url = snapUrl,
                            platform = SourcePlatform.ARCHIVE,
                            snippet = "Archived historical snapshot captured at timestamp $timestamp.",
                            meta = "Wayback Machine",
                        ),
                    )
                }
            }
        } catch (_: Exception) {}

        try {
            val crtUrl = "https://crt.sh/?q=%25.${encode(domain)}&output=json"
            val body = executeGet(crtUrl)
            if (body != null && body.trimStart().startsWith("[")) {
                val arr = JSONArray(body)
                val subdomains = (0 until minOf(arr.length(), 40))
                    .mapNotNull { i -> arr.optJSONObject(i)?.optString("name_value")?.trim() }
                    .flatMap { it.lines() }
                    .map { it.trim().lowercase() }
                    .filter { it.isNotBlank() && !it.startsWith("*") }
                    .distinct()
                    .take(12)
                if (subdomains.isNotEmpty()) {
                    results.add(
                        WebSource(
                            title = "Certificate Transparency Subdomains: $domain",
                            url = "https://crt.sh/?q=${encode(domain)}",
                            platform = SourcePlatform.SECURITY,
                            snippet = "Observed public TLS certificate names: ${subdomains.joinToString(", ")}",
                            meta = "crt.sh CT Logs",
                            score = subdomains.size,
                        ),
                    )
                }
            }
        } catch (_: Exception) {}

        return results
    }

    private fun fetchDuckDuckGoAbstract(query: String): List<WebSource> {
        return try {
            val url = "https://api.duckduckgo.com/?q=${encode(query)}&format=json&no_html=1&skip_disambig=1"
            val body = executeGet(url) ?: return emptyList()
            val json = JSONObject(body)
            val results = mutableListOf<WebSource>()

            val abstractText = json.optString("AbstractText").trim()
            val abstractSource = json.optString("AbstractSource").trim()
            val abstractUrl = json.optString("AbstractURL").trim()
            val heading = json.optString("Heading").trim()
            if (abstractText.isNotBlank() && abstractUrl.isNotBlank() &&
                !abstractSource.equals("Wikipedia", ignoreCase = true)
            ) {
                results.add(
                    WebSource(
                        title = heading.ifBlank { query },
                        url = abstractUrl,
                        platform = SourcePlatform.WEB,
                        snippet = abstractText.take(450),
                        meta = abstractSource.ifBlank { "Web Reference" },
                    ),
                )
            }

            val related = json.optJSONArray("RelatedTopics")
            if (related != null) {
                for (i in 0 until minOf(related.length(), 3)) {
                    val item = related.optJSONObject(i) ?: continue
                    val text = item.optString("Text").trim()
                    val firstUrl = item.optString("FirstURL").trim()
                    if (text.isNotBlank() && firstUrl.isNotBlank()) {
                        results.add(
                            WebSource(
                                title = text.substringBefore(" - ").take(120),
                                url = firstUrl,
                                platform = SourcePlatform.WEB,
                                snippet = text.take(400),
                                meta = "Web Topic",
                            ),
                        )
                    }
                }
            }
            results
        } catch (e: Exception) {
            Log.w(TAG, "DuckDuckGo fetch failed: ${e.message}")
            emptyList()
        }
    }

    private fun looksLikeDomain(query: String): Boolean =
        !query.contains(" ") && Regex("^[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}$").matches(query.trim())

    private fun executeGet(
        url: String,
        accept: String = "application/json",
        bearerToken: String? = null,
    ): String? {
        val host = runCatching { java.net.URI(url).host.orEmpty() }.getOrDefault("external")
        var attempt = 0
        var backoffMs = 900L
        while (attempt < 2) {
            attempt++
            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", HOLMES_USER_AGENT)
                .header("Accept", accept)
            if (!bearerToken.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $bearerToken")
            }
            try {
                client.newCall(builder.build()).execute().use { response ->
                    val code = response.code
                    if (response.isSuccessful) {
                        nodeHealthMap[host] = ProviderHealth(
                            providerName = host,
                            status = ProviderStatus.OK,
                            detail = "HTTP 200",
                            itemCount = 1,
                        )
                        return response.body?.string()
                    }
                    if ((code == 429 || code == 503) && attempt < 2) {
                        Thread.sleep(backoffMs)
                        backoffMs *= 2
                    } else {
                        nodeHealthMap[host] = ProviderHealth(
                            providerName = host,
                            status = if (code == 429 || code == 503) ProviderStatus.RATE_LIMITED else ProviderStatus.FAILED,
                            detail = "HTTP $code",
                        )
                        Log.w(TAG, "HTTP $code from $host")
                        return null
                    }
                }
            } catch (_: SocketTimeoutException) {
                if (attempt >= 2) {
                    nodeHealthMap[host] = ProviderHealth(
                        providerName = host,
                        status = ProviderStatus.TIMEOUT,
                        detail = "Timed out",
                    )
                    return null
                }
                Thread.sleep(backoffMs)
                backoffMs *= 2
            }
        }
        return null
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun stripHtml(raw: String): String {
        if (raw.isBlank()) return ""
        val decoded = Html.fromHtml(raw, Html.FROM_HTML_MODE_COMPACT).toString()
        return cleanText(decoded)
    }

    private fun cleanText(raw: String): String =
        raw.replace(Regex("\\s+"), " ").trim()
}
