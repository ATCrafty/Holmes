package com.example

import com.example.data.local.DataBrokerCatalog
import com.example.data.model.BrokerCategory
import com.example.data.model.EvidenceLabel
import com.example.data.model.InvestigationModule
import com.example.data.model.InvestigationResult
import com.example.data.model.KeyFact
import com.example.data.model.KeyFactCategory
import com.example.data.model.RemediationStep
import com.example.data.model.ResearchModelTier
import com.example.data.model.SourcePlatform
import com.example.data.model.WebSource
import com.example.data.remote.AppUpdateChecker
import com.example.data.remote.DomainIntelService
import com.example.data.remote.GitHubAuditService
import com.example.data.remote.HibpBreachService
import com.example.data.remote.WebInvestigationService
import com.example.export.DossierExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Holmes2SecurityAndAdapterTest {

    @Test
    fun hibpSha1AndKAnonymityRangeParsing_detectsMatchAndZerosWithoutExposingInput() {
        val fullHash = HibpBreachService.sha1HexUppercase("password")
        assertEquals(40, fullHash.length)
        assertEquals("5BAA6", fullHash.substring(0, 5))
        val suffix = fullHash.substring(5)

        val mockRangeBody = """
            0018A45C4D1DEF81644B54AB7F969B88D65:21
            $suffix:3861493
            01D3D3F76F1B5AA6A7A8925A132018C9129:7
        """.trimIndent()

        assertEquals(3861493L, HibpBreachService.parseKAnonymityRangeResponse(suffix, mockRangeBody))
        assertEquals(0L, HibpBreachService.parseKAnonymityRangeResponse("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFF", mockRangeBody))
        assertEquals(0L, HibpBreachService.parseKAnonymityRangeResponse(suffix, ""))
    }

    @Test
    fun hibpBreachArrayParser_parsesVerifiedFlagsAndHandlesMalformedInputGracefully() {
        val sampleJson = """
            [
              {
                "Name": "ExampleService",
                "Title": "Example Service",
                "Domain": "example.org",
                "BreachDate": "2023-05-12",
                "PwnCount": 120000,
                "Description": "<p>Disclosed incident <b>summary</b>.</p>",
                "DataClasses": ["Email addresses", "Passwords"],
                "IsVerified": true
              },
              {
                "Name": "UnverifiedForum",
                "Title": "Unverified Forum",
                "Domain": "forum.invalid",
                "BreachDate": "2022-01-01",
                "PwnCount": 500,
                "Description": "Reported by community",
                "DataClasses": ["Usernames"],
                "IsVerified": false
              }
            ]
        """.trimIndent()

        val parsed = HibpBreachService.parseBreachArray(sampleJson, 1700000000000L)
        assertEquals(2, parsed.size)
        assertEquals(EvidenceLabel.CONFIRMED_BY_PROVIDER, parsed[0].evidenceLabel)
        assertEquals("Disclosed incident summary.", parsed[0].description)
        assertEquals(EvidenceLabel.REPORTED_BY_EXTERNAL_SOURCE, parsed[1].evidenceLabel)

        assertTrue(HibpBreachService.parseBreachArray("not-json", 0L).isEmpty())
        assertTrue(HibpBreachService.parseBreachArray("", 0L).isEmpty())
    }

    @Test
    fun gitHubAuditService_flagsSensitiveFilesSkipsExamplesAndNeverStoresSecretValues() {
        val repoPaths = listOf(
            "README.md",
            ".env.example",
            "app/google-services.json.example",
            ".env",
            "config/service-account.json",
            "certs/signing.jks",
            "src/MainActivity.kt",
        )
        val fileFindings = GitHubAuditService.auditSensitiveFilePaths("owner/repo", repoPaths, 1000L)
        assertEquals(3, fileFindings.size)
        assertTrue(fileFindings.any { it.filePath == ".env" })
        assertTrue(fileFindings.any { it.filePath == "config/service-account.json" })
        assertTrue(fileFindings.any { it.filePath == "certs/signing.jks" })
        assertFalse(fileFindings.any { it.filePath.endsWith(".example") })

        val alertsJson = """
            [
              {
                "number": 42,
                "state": "open",
                "secret_type_display_name": "GitHub Personal Access Token",
                "secret": "ghp_SHOULD_NEVER_APPEAR_ANYWHERE",
                "html_url": "https://github.com/owner/repo/security/secret-scanning/42"
              }
            ]
        """.trimIndent()
        val alerts = GitHubAuditService.parseSecretScanningAlerts("owner/repo", alertsJson, 1000L)
        assertEquals(1, alerts.size)
        val combinedText = alerts[0].toString()
        assertFalse(combinedText.contains("ghp_SHOULD_NEVER_APPEAR_ANYWHERE"))
        assertEquals(EvidenceLabel.CONFIRMED_BY_PROVIDER, alerts[0].evidenceLabel)
    }

    @Test
    fun domainIntelParsers_extractDnsCtSubdomainsAndNvdCves() {
        val dnsJson = """{"Status":0,"Answer":[{"name":"example.org.","type":1,"TTL":300,"data":"93.184.216.34"}]}"""
        val dnsRecords = DomainIntelService.parseGoogleDnsAnswer("A", dnsJson)
        assertEquals(1, dnsRecords.size)
        assertEquals("93.184.216.34", dnsRecords[0].value)

        val crtJson = """
            [
              {"name_value": "*.example.org\napp.example.org\nAPP.EXAMPLE.ORG"},
              {"name_value": "api.example.org"}
            ]
        """.trimIndent()
        val subdomains = DomainIntelService.parseCrtShSubdomains(crtJson)
        assertEquals(listOf("app.example.org", "api.example.org"), subdomains)

        val nvdJson = """
            {
              "vulnerabilities": [
                {
                  "cve": {
                    "id": "CVE-2024-99999",
                    "descriptions": [{"lang": "en", "value": "Example advisory description."}]
                  }
                }
              ]
            }
        """.trimIndent()
        val cves = DomainIntelService.parseNvdCves(nvdJson, 1000L)
        assertEquals(1, cves.size)
        assertEquals("https://nvd.nist.gov/vuln/detail/CVE-2024-99999", cves[0].url)
        assertEquals(EvidenceLabel.CONFIRMED_BY_PROVIDER, cves[0].evidenceLabel)
    }

    @Test
    fun webInvestigationService_canonicalizesAndDeduplicatesUrlsCleanly() {
        val service = WebInvestigationService()
        assertEquals(
            service.canonicalizeUrl("https://www.Example.org/Path/"),
            service.canonicalizeUrl("http://example.org/path#section"),
        )
        val dupSources = listOf(
            WebSource(title = "First", url = "https://www.example.org/docs/", platform = SourcePlatform.WEB),
            WebSource(title = "Dup", url = "http://example.org/docs#top", platform = SourcePlatform.WEB),
            WebSource(title = "Wiki", url = "https://en.wikipedia.org/wiki/OSINT", platform = SourcePlatform.WIKIPEDIA),
        )
        val finalized = service.finalizeSources(dupSources, ResearchModelTier.PRO)
        assertEquals(2, finalized.size)
        assertEquals(EvidenceLabel.CONFIRMED_BY_PROVIDER, finalized.first { it.platform == SourcePlatform.WIKIPEDIA }.evidenceLabel)
        assertEquals(EvidenceLabel.REPORTED_BY_EXTERNAL_SOURCE, finalized.first { it.platform == SourcePlatform.WEB }.evidenceLabel)
    }

    @Test
    fun dataBrokerCatalog_distinguishesBureausAndMarksNoAutomatedIntegration() {
        val bureaus = DataBrokerCatalog.search("", BrokerCategory.CREDIT_BUREAU)
        val brokers = DataBrokerCatalog.search("", BrokerCategory.PEOPLE_SEARCH_BROKER)
        assertTrue(bureaus.any { it.name == "Experian" })
        assertTrue(brokers.any { it.name == "Spokeo" })
        assertTrue(DataBrokerCatalog.entries.all { !it.hasAutomatedIntegration })
    }

    @Test
    fun dossierExporter_htmlEscapesScriptsAndRejectsUnsafeSchemes() {
        assertNull(DossierExporter.sanitizeHttpsUrl("javascript:alert(1)"))
        assertEquals("https://example.org/test", DossierExporter.sanitizeHttpsUrl("https://example.org/test"))

        val dirty = InvestigationResult(
            query = "<script>alert(1)</script>",
            module = InvestigationModule.FOOTPRINT_OSINT,
            verdict = "Safe <b>verdict</b>",
            executiveSummary = "Summary body",
            keyFacts = listOf(KeyFact(KeyFactCategory.CORE_FACT, "<img src=x onerror=alert(1)>", "[W1]")),
            pros = emptyList(),
            cons = emptyList(),
            followUpQueries = emptyList(),
            sources = listOf(
                WebSource(
                    refId = "W1",
                    title = "Unsafe Link",
                    url = "javascript:alert(1)",
                    platform = SourcePlatform.WIKIPEDIA,
                ),
            ),
            remediationSteps = listOf(RemediationStep("Rotate", "Change password", "High", "https://monitor.mozilla.org/")),
        )
        val html = DossierExporter.buildSafeHtmlDocument(dirty)
        assertFalse(html.contains("<script>alert(1)</script>"))
        assertFalse(html.contains("javascript:alert(1)"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertTrue(html.contains("https://monitor.mozilla.org/"))
    }

    @Test
    fun appUpdateChecker_comparesV2VersionsAccurately() {
        assertTrue(AppUpdateChecker.isRemoteVersionNewer("2.000", "2.001"))
        assertTrue(AppUpdateChecker.isRemoteVersionNewer("2.000", "V2.100"))
        assertFalse(AppUpdateChecker.isRemoteVersionNewer("2.000", "2.000"))
        assertFalse(AppUpdateChecker.isRemoteVersionNewer("2.000", "1.000"))
    }
}
