# Sherlock Holmes 2.0 — Codebase Audit & File-by-File Implementation Plan

An architectural audit of the existing **Holmes (`V1.000`)** Android codebase followed by a phased, file-by-file blueprint to upgrade it into **Sherlock Holmes 2.0**: a privacy-first **Personal Digital Footprint, Data Breach, and OSINT Investigation Platform**.

---

## User Review & Critical Decisions

> [!IMPORTANT]
> **Three platform and integration boundaries require alignment before Phase 1 execution:**
>
> 1. **Windows `.exe` vs. Android Multi-ABI APKs (`V2.000`)**: This repository is a pure Android Jetpack Compose project (`minSdk = 24`, Android 7.0+ Nougat) built in a Linux + Android SDK environment without a Windows PE toolchain or a Compose Multiplatform Desktop module. We will produce all **4 Android APKs** (`universal`, `arm64-v8a`, `armeabi-v7a`, and `x86_64` for Windows Subsystem for Android / Android-x86 emulators), and document transparently that native `.exe` binaries cannot be compiled without a separate Desktop Multiplatform rewrite.
> 2. **Have I Been Pwned (HIBP) API Key Boundary**: HIBP's public breach catalogue (`/api/v3/breaches`) and k-Anonymity password range API (`api.pwnedpasswords.com/range/{prefix5}`) require **no API key**, whereas `/api/v3/breachedaccount/{email}` requires a user-supplied `hibp-api-key`. When no HIBP key is entered, Sherlock 2.0 will honestly report `"HIBP API key not configured"`, search the public breach catalogue, and offer direct launch links to **Mozilla Monitor** and **Google Security Checkup**—never simulating breach checks.
> 3. **On-Device Keystore Security vs. Dedicated Backend**: Since this app ships client-only (with optional user-linked Firebase), replacing plain `SharedPreferences` with **Jetpack DataStore** encrypted via **Android Keystore (AES-256-GCM)** protects stored keys locally, while privileged operations remain user-authorized at runtime with zero hardcoded secrets.

---

## Part 1: Audit of the Existing Repository

Inspection of the current `Holmes V1.000` repository confirms the following baseline state and gaps:

| Area | Current State on Disk | Audit Findings for 2.0 Upgrade |
| :--- | :--- | :--- |
| **Credential Storage** | `SetupPreferences.kt` uses plain `SharedPreferences` (`holmes_setup_prefs`); `LocalSearchesStore.kt` writes plain `holmes_searches.json`. | **Gap:** Sensitive tokens (`geminiApiKey`, `githubToken`) and personal search history are stored unencrypted; lacks Android Keystore AES-GCM wrapping and explicit external-AI consent flags. |
| **Data Models** | `InvestigationModels.kt` defines `ResearchModelTier`, `SourcePlatform`, `WebSource`, `KeyFact`, `InvestigationResult`, `SavedInvestigation`. | **Gap:** Missing `EvidenceLabel` (`Confirmed by provider`, `Reported by an external source`, `Unverified / possible match`), `BreachFinding`, `DataBrokerEntry`, `SecretAuditFinding`, `DomainIntelReport`, `ProviderHealth`, `MonitoringRule`, and `AuditEvent`. |
| **Network & OSINT** | `WebInvestigationService.kt` queries 14 clearnet APIs (Wikipedia, Wikimedia, Reddit, Bluesky, Mastodon, HN, StackOverflow, GitHub, arXiv, OpenAlex, Internet Archive, NVD CVE, `crt.sh`, DuckDuckGo). | **Gap:** Needs HIBP (`breaches`, `breachedaccount`, `pwnedpasswords` k-Anonymity), GitHub secret scanning / authorized repo checks, DNS-over-HTTPS (`dns.google`), per-provider retry/backoff, and honest `ProviderHealth` status reporting. |
| **AI Synthesis** | `SherlockAiEngine.kt` supports Gemini REST (`gemini-2.5-flash-lite` / `2.5-flash`) & optional Firebase AI. | **Gap:** Needs strict evidence-grounding rules requiring explicit `EvidenceLabel` tags, `"Absence != Proof of Safety"` disclaimers, and zero unconsented external transmission. |
| **UI & Navigation** | `SherlockMainScreen.kt`, `InvestigateScreen.kt`, `CasebookScreen.kt`, `SetupScreen.kt`, `DossierComponents.kt`. | **Gap:** Only 2 tabs (`Search`, `Searches`); needs Intelligence Center modules (`Breach Monitor`, `Data Brokers`, `API Audit`, `Domain Intel`, `Footprint & OSINT`, `Security Feed`), Evidence Graph `Canvas`, Exposure Timeline, Monitoring Center, Source Health view, and reduced-motion-aware animations. |
| **Export & Cloud Rules** | `CameraFileHelper.kt`, `InvestigationRepository.kt`, `firestore.rules`. | **Gap:** No HTML/PDF dossier exporter; `Casebook` delete only removes single items (needs full local + cloud wipe). |
| **Tests** | `ExampleUnitTest.kt` (trivial `2+2`), `ExampleRobolectricTest.kt` (app name check). | **Gap:** Needs real JVM unit tests covering k-Anonymity hashing, HIBP/GitHub/DNS/NVD parsing, malformed payloads, timeouts, deduplication, and secret redaction. |

---

## Part 2: Target System Architecture

```text
┌────────────────────────────────────────────────────────────────────────────┐
│                   Jetpack Compose UI (Reduced-Motion Aware)                │
│  Setup & Consent ─▶ Intelligence Center ─▶ Guided Wizard ─▶ Casebook & PDF │
│  (SetupScreen)      (Breach / Brokers /    (Input → Scan →  (Graph, HTML,  │
│                      API Audit / Domain /   Dossier)         Timeline)     │
│                      Footprint / CVE)                                      │
└───────────────────────────────┬────────────────────────────────────────────┘
                                │ StateFlow / MVVM
┌───────────────────────────────▼────────────────────────────────────────────┐
│                     ViewModels & Orchestration Layer                       │
│     InvestigationViewModel    PrivacyHubViewModel    CasebookViewModel     │
└──────┬──────────────────────────────┬─────────────────────────┬────────────┘
       │                              │                         │
┌──────▼──────────────┐  ┌────────────▼───────────┐  ┌──────────▼───────────┐
│  KeystoreDataStore  │  │  Network & Intel Layer │  │  Grounded AI & Export│
│ • Android Keystore  │  │ • WebInvestigationSvc  │  │ • SherlockAiEngine   │
│   AES-256-GCM       │  │ • HibpService          │  │   (Consent-gated,    │
│ • Jetpack DataStore │  │ • GitHubAuditService   │  │    Evidence-labeled) │
│ • LocalSearchesStore│  │ • DomainIntelService   │  │ • DossierExporter    │
│ • AuditLogStore     │  │ • DataBrokerCatalog    │  │   (HTML + PdfDocument│
└─────────────────────┘  └────────────────────────┘  │    via SAF)          │
                                                     └──────────────────────┘
```

### Core Privacy & Security Safeguards
- **Keystore-Protected Storage:** An AES-256-GCM key inside Android Keystore encrypts payloads persisted via Jetpack DataStore Preferences (`androidx.datastore:datastore-preferences`), avoiding deprecated `EncryptedSharedPreferences`.
- **Consent & Zero-Secret Leakage:** External/AI calls block unless explicit user consent is recorded; all logs, UI cards, and HTML/PDF exports redact tokens/secrets (`[REDACTED]`).
- **Evidence & Truthfulness Guarantees:** Every finding carries a real source URL/provider, check timestamp, and one of three labels (`Confirmed by provider`, `Reported by an external source`, or `Unverified / possible match`), paired with an explicit `"Absence != Proof of Safety"` notice.

---

## Part 3: Phased, File-by-File Implementation Plan

### Phase 1 — Security Foundation, Dependencies & Core Models
1. **`app/build.gradle.kts`**
   - Uncomment `implementation(libs.androidx.datastore.preferences)` (DataStore `1.1.7` already declared in `gradle/libs.versions.toml`).
   - Bump `versionCode = 2` and `versionName = "2.000"` while keeping `minSdk = 24` (Android 7.0+) and conditional `-PenableAbiSplits=true` intact.
2. **`app/src/main/java/com/example/security/KeystoreCryptoManager.kt`** *(New)*
   - Implement Android Keystore (`AndroidKeyStore`) AES-256-GCM key generation, encryption, and decryption helpers (`encryptToBase64`, `decryptFromBase64`) with IV prefixing and safe failure recovery.
3. **`app/src/main/java/com/example/data/local/SetupPreferences.kt`** *(Update)*
   - Migrate storage from plain `SharedPreferences` to **Jetpack DataStore Preferences** encrypted via `KeystoreCryptoManager` (with automatic one-time migration/wipe of legacy `holmes_setup_prefs`).
   - Add fields: `hibpApiKey`, `externalSearchConsentGranted`, `aiSynthesisConsentGranted`, `scheduledMonitorEnabled`, `monitorIntervalDays`, and `deleteAllLocalData()`.
4. **`app/src/main/java/com/example/data/local/LocalSearchesStore.kt`** *(Update)*
   - Encrypt persisted `holmes_searches.json` payload with `KeystoreCryptoManager`, add `clearAll()` full wipe, and persist v2.0 `evidenceLabel`, `checkedAtMillis`, `providerHealth`, and `remediationSteps`.
5. **`app/src/main/java/com/example/data/local/AuditLogStore.kt`** *(New)*
   - Store sanitized `AuditEvent` records locally (action type, provider name, timestamp, outcome — strictly zero raw queries or secrets) with full delete support.
6. **`app/src/main/java/com/example/data/model/InvestigationModels.kt`** *(Update)*
   - Add v2.0 domain models: `EvidenceLabel`, `InvestigationModule`, `ProviderStatus` & `ProviderHealth`, `BreachFinding`, `BrokerCategory` & `DataBrokerEntry`, `SecretAuditFinding`, `DomainIntelReport`, `RemediationStep`, `AuditEvent`, `MonitoringRule`, and `EvidenceGraphNode`/`Edge`.

---

### Phase 2 — Privacy, Breach & Data Broker Intelligence
7. **`app/src/main/java/com/example/data/remote/HibpBreachService.kt`** *(New)*
   - Implement real HTTP client calls with retry/exponential backoff + `User-Agent`:
     - `fetchBreachCatalogue()`: `https://haveibeenpwned.com/api/v3/breaches` (keyless public breach catalog).
     - `checkEmailBreaches(email, apiKey)`: `https://haveibeenpwned.com/api/v3/breachedaccount/{email}?truncateResponse=false` (returns honest `KEY_REQUIRED`, `RATE_LIMITED`, `NOT_FOUND`, or `Confirmed by provider` results with dates & `DataClasses`).
     - `checkPasswordKAnonymity(password)`: local SHA-1 hash -> sends only first 5 hex chars to `https://api.pwnedpasswords.com/range/{prefix5}` -> matches suffix locally in memory -> zeroes buffers cleanly.
   - Expose official external guidance links for **Mozilla Monitor** (`https://monitor.mozilla.org/`) and **Google Security Checkup** (`https://myaccount.google.com/security-checkup`).
8. **`app/src/main/java/com/example/data/local/DataBrokerCatalog.kt`** *(New)*
   - Curated, verified directory distinguishing **Credit Bureaus** (`Experian`, `Equifax`, `TransUnion`), **Enterprise Data Aggregators** (`Acxiom`, `LexisNexis`), and **Consumer People-Search Brokers** (`Spokeo`, `Whitepages`, `BeenVerified`, `Intelius`, `Radaris`, `TruePeopleSearch`).
   - Each entry provides: category, data classes collected, supported regions, privacy policy URL, official opt-out/deletion URL, `hasAutomatedIntegration = false` indicator (never implying a live scan occurred), and search/filter helpers.

---

### Phase 3 — Secret Audit, Domain Intel, Resilience & AI Guardrails
9. **`app/src/main/java/com/example/data/remote/GitHubAuditService.kt`** *(New)*
   - Audit user-authorized `owner/repo` using user's GitHub PAT:
     - Query `GET /repos/{owner}/{repo}/secret-scanning/alerts` (reporting real status if disabled/403/404).
     - Inspect user-authorized repository tree/common config filenames (e.g., `.env`, `google-services.json`, `secrets.properties`) for pattern matches, reporting **file path, rule type, severity, and rotation/git-history scrubbing steps** while **never exposing raw secret values**.
10. **`app/src/main/java/com/example/data/remote/DomainIntelService.kt`** *(New)*
    - Implement `https://dns.google/resolve` (A, AAAA, MX, TXT/SPF/DMARC, NS, CAA records), `crt.sh` Certificate Transparency subdomains, ownership verification guidance, and NVD CVE domain/tech feed with structured `ProviderHealth` metrics.
11. **`app/src/main/java/com/example/data/remote/WebInvestigationService.kt`** *(Update)*
    - Preserve all 14 existing OSINT adapters intact; add bounded per-provider timeouts, retry with exponential backoff on HTTP `429`/`503`, URL deduplication, and `ProviderHealth` tracking per source (`OK`, `TIMEOUT`, `RATE_LIMITED`, `FAILED`).
12. **`app/src/main/java/com/example/data/ai/SherlockAiEngine.kt`** *(Update)*
    - Enforce explicit consent flag before sending prompts/data to Gemini; update prompts and JSON schema to output grounded `evidenceLabel`, `checkedAt`, `"Absence != Proof of Safety"` caveat, and forbid inventing unreturned URLs, breaches, or dates.

---

### Phase 4 — Redesigned Animated UI, Evidence Graph, Timeline & Dossier Export
13. **`app/src/main/java/com/example/ui/theme/Color.kt`, `Theme.kt`, `Type.kt`** *(Update)*
    - Preserve deep navy (`#0B1324`), electric cyan (`#22D3EE`), violet (`#8B5CF6`), `Orbitron`, `Space Grotesk`, and `JetBrains Mono`. Add amber warning (`#F59E0B`), muted critical red (`#E11D48`), and a `rememberReducedMotion()` helper checking `Settings.Global.ANIMATOR_DURATION_SCALE`.
14. **`app/src/main/java/com/example/ui/screens/SetupScreen.kt`** *(Update)*
    - Add explicit consent toggles (*Allow External OSINT Lookups*, *Allow Gemini AI Synthesis*), optional HIBP API key input, data-minimization notice, and local-only/cloud storage transparency.
15. **`app/src/main/java/com/example/ui/screens/SherlockMainScreen.kt`** *(Update)*
    - Upgrade navigation shell (`NavigationBar` on phones, `NavigationRail` on tablets/WSA windows) across: **Holmes Hub**, **Search Wizard**, **Casebook**, **Monitor**, and **Sources**.
16. **`app/src/main/java/com/example/ui/screens/IntelligenceHubScreen.kt`** *(New)*
    - Animated module dashboard (`Breach Monitor`, `Data Brokers`, `API Audit`, `Domain Intel`, `Footprint & OSINT`, `Security Intelligence`) with staggered `AnimatedVisibility` cards, k-Anonymity password checker, searchable broker opt-out directory, and direct guided launch.
17. **`app/src/main/java/com/example/ui/screens/InvestigateScreen.kt` & `ui/components/DossierComponents.kt`** *(Update)*
    - Guided step indicator (`Input -> Sources -> Scan -> Dossier`), live per-provider health & animated `animateFloatAsState` progress bars, **Interactive Evidence Graph (`Canvas`)**, **Exposure Timeline**, explicit evidence badges (`Confirmed by provider` / `Reported` / `Possible match`), and remediation checklist.
18. **`app/src/main/java/com/example/export/DossierExporter.kt`** *(New)*
    - Implement Storage Access Framework exports (`CreateDocument("text/html")` and `CreateDocument("application/pdf")`) using escaped HTML (`TextUtils.htmlEncode`) and Android `PdfDocument` containing executive summary, checked sources, evidence labels, timeline, remediation steps, and zero raw secrets.
19. **`app/src/main/java/com/example/ui/screens/MonitoringAndSourcesScreens.kt`** *(New)*
    - **Monitoring Center** (configure periodic check cadence, view audit log, trigger breach/NVD refresh, delete all local/cloud data) and **Source Intelligence Manager** (live per-provider health, rate-limit status, key configuration status).
20. **`app/src/main/java/com/example/ui/screens/CasebookScreen.kt` & `ui/viewmodel/InvestigationViewModel.kt`, `CasebookViewModel.kt`, `PrivacyHubViewModel.kt`** *(Update/New)*
    - Wire new privacy modules, full local+Firestore wipe, HTML/PDF export actions, and safe cancellation/caching into ViewModels and `CasebookScreen`.
21. **`app/src/main/java/com/example/data/repository/InvestigationRepository.kt` & `firestore.rules`** *(Update)*
    - Preserve strict owner-only access (`users/{uid}/investigations/{id}`) and add `deleteAllUserInvestigations(userId)` for complete cloud deletion.

---

### Phase 5 — Verification, Unit Tests, Release APKs & Documentation
22. **`app/src/test/java/com/example/Holmes2SecurityAndAdapterTest.kt`** *(New)*
    - Pure JVM unit tests covering: HIBP k-Anonymity prefix/suffix matching, HIBP/NVD/DNS/`crt.sh` JSON parsing, malformed payload resilience, empty/404/429 handling, deduplication, secret redaction guarantees, and `DataBrokerCatalog` filtering.
23. **`release/` & `.github/workflows/release.yml` & `README.md`** *(Update)*
    - Rebuild and stage `V2.000` Android 7.0+ APKs (`Holmes-V2.000-universal.apk`, `Holmes-V2.000-arm64-v8a.apk`, `Holmes-V2.000-arm32-armeabi-v7a.apk`, `Holmes-V2.000-x86_64.apk`) with `gradle :app:assembleDebug -PenableAbiSplits=true`, verify `gradle :app:testDebugUnitTest` & `compile_applet`, and update `README.md` with Sherlock Holmes 2.0 documentation and Android 7+ / Windows installation instructions.
