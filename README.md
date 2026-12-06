<div align="center" id="holmes">
  <img src="assets/logo.png" width="140" alt="Holmes 2.0 App Logo" />

  <h1>Sherlock Holmes 2.0</h1>

  <p><strong>Privacy-First Personal Digital Footprint, Data Breach &amp; OSINT Intelligence Platform for Android 7.0+ &amp; Windows (via x86-64 APK)</strong></p>

  <p>
    Inspect your own publicly exposed digital footprint, check documented breach records, explore consumer data broker opt-out directories, audit authorized source repositories for secret leaks, examine domain DNS and Certificate Transparency logs, and export verifiable research dossiers to standalone HTML or PDF.
  </p>

  <p>
    <img src="https://img.shields.io/badge/Android-7.0%2B%20Phones%20(API%2024--36)-3DDC84?style=for-the-badge&amp;logo=android&amp;logoColor=white" alt="Android 7.0+ Phones" />
    <img src="https://img.shields.io/badge/Windows-10%2F11%20via%20x86__64%20APK-0078D6?style=for-the-badge&amp;logo=windows&amp;logoColor=white" alt="Windows Support via x86-64 APK" />
    <img src="https://img.shields.io/badge/Security-Android%20Keystore%20%2B%20DataStore-10B981?style=for-the-badge&amp;logo=androidsecurity&amp;logoColor=white" alt="Android Keystore AES-GCM" />
    <img src="https://img.shields.io/badge/Language-Kotlin%202.4-7F52FF?style=for-the-badge&amp;logo=kotlin&amp;logoColor=white" alt="Kotlin" />
    <img src="https://img.shields.io/badge/UI-Jetpack%20Compose%20M3-4285F4?style=for-the-badge&amp;logo=jetpackcompose&amp;logoColor=white" alt="Jetpack Compose" />
    <img src="https://img.shields.io/badge/Version-V2.000-A855F7?style=for-the-badge" alt="Version V2.000" />
    <img src="https://img.shields.io/badge/Builds-Universal%20%7C%20ARM32%20%7C%20ARM64%20%7C%20x86__64-22D3EE?style=for-the-badge" alt="Multi-ABI APKs" />
  </p>
</div>

---

> **Minimum Android Requirement:** Built for **Android 7.0 (Nougat, API 24) and newer** (`minSdk = 24`, `targetSdk = 36`).
> **Strict Privacy Safeguard:** All credentials and preferences are encrypted using **Android Keystore AES-256-GCM** inside **Jetpack DataStore**. Zero mock breach findings, zero fabricated URLs, and zero plain secret logging. Every finding carries an explicit **Evidence Label** (`Confirmed by provider`, `Reported by an external source`, or `Unverified / possible match`).
> **Core Principle:** *Absence of a match in checked sources is not proof of safety.*

---

## Table of Contents

- [Screenshots &amp; Preview](#screenshots--preview)
- [About the Project](#about-the-project)
- [Core Privacy &amp; Ethical Principles](#core-privacy--ethical-principles)
- [Features](#features)
- [Tech Stack](#tech-stack)
- [Installation &amp; Downloads (Android 7+ &amp; Windows)](#installation--downloads-android-7--windows)
- [Project Structure](#project-structure)
- [How to Use &amp; Auto-Updates](#how-to-use--auto-updates)
- [Configuration](#configuration)
- [Roadmap](#roadmap)
- [Contributing](#contributing)
- [License](#license)
- [Acknowledgements](#acknowledgements)
- [Support &amp; Contact](#support--contact)

---

## Screenshots &amp; Preview

> **Visual Assets Note:** Below are the bundled visual assets shipped in `assets/logo.png` and `assets/hero.jpg`, accompanied by an architectural breakdown of the implemented 2.0 interface.

<div align="center">
  <table>
    <tr>
      <td align="center">
        <img src="assets/logo.png" width="180" alt="Holmes 2.0 Shield Logo" /><br />
        <sub><b>Holmes 2.0 Protective Emblem</b><br />(<code>assets/logo.png</code>)</sub>
      </td>
      <td align="center">
        <img src="assets/hero.jpg" width="320" alt="Holmes 2.0 Cyber HUD Hero Artwork" /><br />
        <sub><b>Cyber Footprint Intelligence HUD</b><br />(<code>assets/hero.jpg</code>)</sub>
      </td>
    </tr>
  </table>
</div>

### Implemented Compose Interface Modules

| Screen / Section | File | Key Capabilities &amp; Architecture |
| :--- | :--- | :--- |
| **Intelligence Hub** | `IntelligenceHubScreen.kt` | Interactive 6-module dashboard: Breach Monitor, Data Brokers, API Audit, Domain Intel, Footprint OSINT &amp; Security Feed. |
| **Breach &amp; Hash Monitor** | `HubModulePanels.kt` | HIBP v3 email breach checker, privacy-preserving 5-char SHA-1 k-Anonymity passphrase exposure tester, and documented public breach incident directory. |
| **Data Broker Directory** | `DataBrokerCatalog.kt` | Searchable directory distinguishing Credit Bureaus, Enterprise Aggregators &amp; People-Search Brokers, with official opt-out and privacy policy links. |
| **Repo Secret Hygiene** | `GitHubAuditService.kt` | Inspects authorized GitHub repositories for open secret scanning alerts and tracked sensitive files (`.env`, `.pem`, `.jks`, `service-account.json`) without exposing raw secret values. |
| **Domain &amp; DNS Intel** | `DomainIntelService.kt` | Queries Google DoH DNS (`A`, `AAAA`, `MX`, `TXT`, `NS`, `CAA`), crt.sh Certificate Transparency subdomains, and NIST NVD CVE security advisories. |
| **Search &amp; Photo OSINT** | `InvestigateScreen.kt` | Guided stepper (`Input → Sources → Scan → Dossier`), live Camera/Gallery photo analysis, 4 depth tiers (`Alpha`, `Pro`, `Ultra`, `Max`), interactive evidence graph, and HTML/PDF export. |
| **Searches Archive** | `CasebookScreen.kt` | Auto-saved search history with filtering, **Pin**, **Rename**, **Delete**, and private **Temporary Search** mode. |
| **Monitoring &amp; Audit** | `MonitoringAndSourcesScreens.kt` | Scheduled check cadence, sanitized local audit log viewer, provider health matrix, and **Delete All My Data** full-wipe control. |
| **Keystore Setup &amp; Onboarding** | `SetupScreen.kt` | AES-256-GCM Keystore encrypted onboarding for Gemini API key, optional HIBP key, GitHub token, update repo, and explicit consent toggles. |

---

## About the Project

**Sherlock Holmes 2.0** (`V2.000`) is a privacy-first personal footprint, breach intelligence, and open-source intelligence platform.

### What Problem It Solves
- Most personal data footprint tools either simulate fake results, scrape illicit dumps, or lock basic breach checks behind invasive sign-ups.
- Holmes 2.0 puts the user in control: you test your own accounts using legitimate APIs (such as Have I Been Pwned and Google DoH), verify if passphrases appear in documented breach corpora without sending the password to anyone (using local SHA-1 prefix k-Anonymity), review which data brokers aggregate your information and how to opt out, and audit your authorized repositories for accidentally committed credentials.

### Who It Is For
- Developers, security researchers, system administrators, journalists, privacy-conscious individuals, and students who need grounded, verifiable digital intelligence.

---

## Core Privacy &amp; Ethical Principles

1. **Privacy Tool, Not an Illicit Dump Scraper:** Holmes investigates information belonging to the user or lawfully available public intelligence. It never accesses, stores, or simulates stolen private dumps, plaintext passwords, or session tokens.
2. **No Mock Breaches or Fabricated Scans:** If an API endpoint is unavailable, rate-limited, or returns 0 matches, Holmes reports that exact state honestly.
3. **Absence is Not Proof of Safety:** Every dossier explicitly notes that absence of a match in checked sources does not guarantee an identifier was never exposed elsewhere.
4. **Strict Source Traceability:** Every finding carries an explicit `EvidenceLabel`:
   - `Confirmed by provider`
   - `Reported by an external source`
   - `Unverified / possible match`
5. **Data Minimization &amp; Consent:** Minimum identifiers only; explicit consent toggles for external requests and AI synthesis; zero raw secret exposure in reports or logs.

---

## Features

- **Personal Data Breach Scanner**
  - Check email addresses against documented breach corpora via Have I Been Pwned v3 API (with retry and backoff).
  - Search recent publicly documented corporate breach incidents without needing an API key.
- **k-Anonymity Password Exposure Check**
  - Passphrases are hashed locally with SHA-1; only the 5-character prefix is sent to Pwned Passwords. The full password or hash never leaves the device.
- **Consumer Data Broker Directory**
  - Clear distinction between **Credit Bureaus** (Experian, Equifax, TransUnion), **Enterprise Aggregators** (Acxiom, LexisNexis), and **Consumer People-Search Brokers** (Spokeo, Whitepages, BeenVerified, Intelius, Radaris, TruePeopleSearch).
  - Explicit warning that brokers are compliance references and not scanned automatically, with direct links to official opt-out and privacy pages.
- **Authorized Repository Secret &amp; Hygiene Audit**
  - Connects to authorized GitHub repositories to review open secret scanning alerts.
  - Recursively audits git trees for tracked sensitive files (`.env`, keystores, private keys, cloud service accounts), skipping safe `.example` templates.
- **Domain, DNS &amp; Certificate Transparency Intelligence**
  - Real-time DNS lookups via Google DoH (`A`, `AAAA`, `MX`, `TXT`, `NS`, `CAA`).
  - Subdomain enumeration via public crt.sh Certificate Transparency logs.
  - NIST NVD CVE advisory checks.
- **14+ Keyless OSINT Adapters Across 4 Tiers**
  - Wikipedia, Wikimedia Commons, Reddit, Bluesky, Mastodon, Hacker News, StackOverflow, GitHub, arXiv, OpenAlex, Internet Archive, NVD, crt.sh &amp; DuckDuckGo.
  - Four depth tiers: **Alpha (Fast)**, **Pro (Medium)**, **Ultra (Deep)**, and **Max (up to 10-minute multi-wave recursive crawl)**.
- **Interactive Evidence Graph &amp; Timeline**
  - Custom Jetpack Compose Canvas graph with pulse animations, node selection, touch target compliance, and reduced-motion accessibility support.
  - Exposure timeline displaying timestamped provider checks.
- **Dossier Export to HTML &amp; PDF**
  - Export full reports via Android Storage Access Framework (`CreateDocument`) into standalone sanitized HTML documents or formatted native PDF files.
- **Android Keystore AES-256-GCM + Jetpack DataStore Security**
  - Replaces plain storage with hardware-backed key encryption for all stored credentials and preferences.
  - Single-tap **Delete All My Data** wipes local DataStore, saved searches, audit logs, caches, and user-owned cloud records.

---

## Tech Stack

| Layer | Technology | Version / Implementation |
| :--- | :--- | :--- |
| **Language** | Kotlin | `2.4.21` (Coroutines `1.10.2`, StateFlow, KSP `2.3.14`) |
| **Platform Target** | Android 7.0+ Phones &amp; Windows PCs | `minSdk 24` (Android 7.0 Nougat), `targetSdk 36`, `compileSdk 36.1` |
| **UI Framework** | Jetpack Compose + Material 3 | Compose BOM `2024.09.00`, Extended Material Icons |
| **Cryptography &amp; Storage** | Android Keystore &amp; Jetpack DataStore | AES-256-GCM (`KeystoreCryptoManager.kt`), DataStore Preferences `1.1.7` |
| **Networking** | OkHttp | `4.10.0` with connection pooling, exponential backoff &amp; URL canonicalization |
| **Document Export** | Android SAF &amp; `android.graphics.pdf.PdfDocument` | Standalone sanitized HTML (`DossierExporter.kt`) and multi-page vector PDF |
| **AI Synthesis** | Google Gemini Developer REST &amp; Firebase AI | `gemini-2.5-flash` / `gemini-2.5-flash-lite` with non-AI grounded fallback |
| **Image Loading** | Coil Compose | `2.7.0` |
| **Cloud Sync (Optional)** | Firebase Auth &amp; Firestore | Firebase BOM `35.1.0`, Credential Manager Google Sign-In |
| **Build System &amp; CI** | Gradle + AGP + GitHub Actions | Gradle `9.3.1`, AGP `9.1.1`, `.github/workflows/release.yml` |

---

## Installation &amp; Downloads (Android 7+ &amp; Windows)

### Supported Builds (`release/` — Current Version `V2.000`)

All builds target **Android 7.0+ (API 24+)** phones or **x86-64 Windows Android runtimes**:

| Package | Architecture | Target Devices | Download File |
| :--- | :--- | :--- | :--- |
| **Universal APK** | All Android ABIs | Any **Android 7.0+ phone or tablet** (recommended if unsure) | [`release/Holmes-V2.000-universal.apk`](release/Holmes-V2.000-universal.apk) |
| **ARM64 APK** | `arm64-v8a` (AArch64) | Modern **64-bit Android 7.0+ phones** | [`release/Holmes-V2.000-arm64-v8a.apk`](release/Holmes-V2.000-arm64-v8a.apk) |
| **ARM32 APK** | `armeabi-v7a` (ARM32 RISC) | Older **32-bit Android 7.0+ phones** &amp; embedded ARM devices | [`release/Holmes-V2.000-arm32-armeabi-v7a.apk`](release/Holmes-V2.000-arm32-armeabi-v7a.apk) |
| **x86-64 APK** | `x86_64` (AMD64 CISC) | **Windows 10/11 PCs** (via WSA / x86-64 Android Emulator) &amp; Android-x86 | [`release/Holmes-V2.000-x86_64.apk`](release/Holmes-V2.000-x86_64.apk) |

> **Honest Note Regarding Windows `.exe` Files:** Because Holmes is built with the Android SDK and Jetpack Compose, the Gradle build pipeline outputs Android APK packages rather than a native Windows PE `.exe`. On **64-bit x86-64 Windows 10/11 PCs**, install [`release/Holmes-V2.000-x86_64.apk`](release/Holmes-V2.000-x86_64.apk) using **Windows Subsystem for Android (WSA)** or any x86-64 Android emulator following the Windows guide below.

---

### Guide A: Installing on Android 7.0+ Phones

1. Ensure your phone runs **Android 7.0 (Nougat) or higher** (*Settings → About phone → Android version*).
2. Download the matching APK from [`release/`](release/):
   - Modern phones (2017+): **`Holmes-V2.000-arm64-v8a.apk`**
   - Older 32-bit phones: **`Holmes-V2.000-arm32-armeabi-v7a.apk`**
   - Universal build (works on any device): **`Holmes-V2.000-universal.apk`**
3. Open the downloaded `.apk` in your browser or **Files** app.
4. When prompted, allow **Install unknown apps** for your browser or file manager.
5. Tap **Install**, open **Holmes 2.0**, and complete the setup screen.

#### Install via USB (`adb`):
```bash
adb devices
adb install -r release/Holmes-V2.000-universal.apk
```

---

### Guide B: Installing on Windows 10 / 11 PCs (x86-64)

Windows 10 and 11 PCs run **Holmes 2.0** natively using the 64-bit **`Holmes-V2.000-x86_64.apk`** build.

#### Option 1 — Windows Subsystem for Android (Windows 11)
1. Ensure **Virtual Machine Platform** and **Windows Subsystem for Android** are installed.
2. In **Windows Subsystem for Android Settings → Developer**, toggle **Developer mode** **On** and note the ADB address (e.g., `127.0.0.1:58526`).
3. Download [`release/Holmes-V2.000-x86_64.apk`](release/Holmes-V2.000-x86_64.apk).
4. Run in PowerShell or Command Prompt:
   ```powershell
   adb connect 127.0.0.1:58526
   adb install -r .\release\Holmes-V2.000-x86_64.apk
   ```
   *(Or double-click using tools like WSA-Pacman or WSATools.)*
5. Open **Holmes 2.0** from your **Windows Start Menu**. The adaptive Navigation Rail layout adjusts automatically for desktop windows.

#### Option 2 — x86-64 Android Emulator (Windows 10 / 11)
1. Open Android Studio AVD Manager with an `x86_64` system image (API 24+) or an x86-64 desktop runtime (such as BlueStacks 5 x64 or LDPlayer).
2. Drag and drop `release/Holmes-V2.000-x86_64.apk` into the emulator window, or execute:
   ```powershell
   adb install -r .\release\Holmes-V2.000-x86_64.apk
   ```

---

### Guide C: Building from Source

```bash
git clone https://github.com/<your-username>/<your-repo>.git
cd <your-repo>

# Run Robolectric unit tests
gradle :app:testDebugUnitTest

# Build standard debug APK
gradle :app:assembleDebug

# Build all 4 multi-ABI release APKs
gradle :app:assembleDebug -PenableAbiSplits=true --no-configuration-cache
```

---

## Project Structure

```text
.
├── .github/
│   └── workflows/
│       └── release.yml                # CI workflow building Universal, ARM32, ARM64 & x86-64 APKs
├── assets/
│   ├── hero.jpg                       # Bundled cyber research hero artwork
│   └── logo.png                       # Centered README logo (2D shield emblem)
├── release/
│   ├── Holmes-V2.000-universal.apk            # Universal APK (Android 7.0+)
│   ├── Holmes-V2.000-arm64-v8a.apk            # 64-bit ARM64 (AArch64) APK
│   ├── Holmes-V2.000-arm32-armeabi-v7a.apk    # 32-bit ARM (ARM32) APK
│   └── Holmes-V2.000-x86_64.apk               # 64-bit x86-64 (AMD64) APK for Windows WSA / Emulators
├── app/
│   ├── build.gradle.kts               # minSdk 24, targetSdk 36, versionCode 2, versionName "2.000"
│   └── src/
│       ├── test/java/com/example/
│       │   └── Holmes2SecurityAndAdapterTest.kt # Robolectric unit tests for security & parsers
│       └── main/java/com/example/
│           ├── MainActivity.kt        # Secure DataStore gate & edge-to-edge root
│           ├── data/
│           │   ├── ai/
│           │   │   └── SherlockAiEngine.kt    # Grounded synthesis & non-AI fallback
│           │   ├── local/
│           │   │   ├── AuditLogStore.kt       # Sanitized audit events
│           │   │   ├── DataBrokerCatalog.kt   # Curated data broker compliance directory
│           │   │   ├── LocalSearchesStore.kt  # Keystore-encrypted search history
│           │   │   └── SetupPreferences.kt    # Keystore AES-GCM Jetpack DataStore preferences
│           │   ├── model/
│           │   │   └── InvestigationModels.kt # EvidenceLabel, InvestigationModule, ProviderHealth
│           │   ├── remote/
│           │   │   ├── AppUpdateChecker.kt    # V2.000 update detection & artifact cleaner
│           │   │   ├── DomainIntelService.kt  # Google DoH DNS, crt.sh CT & NVD CVE inspector
│           │   │   ├── GitHubAuditService.kt  # Secret scanning alerts & git tree file audit
│           │   │   ├── HibpBreachService.kt   # HIBP v3 email check & k-Anonymity password check
│           │   │   └── WebInvestigationService.kt # 14+ concurrent OSINT fetchers & URL canonicalizer
│           │   └── repository/
│           │       └── InvestigationRepository.kt # Firestore cloud sync & full user deletion
│           ├── export/
│           │   ├── CameraFileHelper.kt        # SAF camera image provider
│           │   └── DossierExporter.kt         # HTML (sanitized) & PDF document exporter
│           ├── security/
│           │   └── KeystoreCryptoManager.kt   # Android Keystore AES-256-GCM cipher
│           └── ui/
│               ├── components/
│               │   ├── AppUpdateDialog.kt     # In-app update checker dialog
│               │   ├── DossierComponents.kt   # Dossier view with HTML/PDF export buttons
│               │   └── EvidenceGraphAndTimeline.kt # Compose Canvas evidence graph & badges
│               ├── screens/
│               │   ├── CasebookScreen.kt      # Searches tab (pin, rename, delete, temporary mode)
│               │   ├── HubModulePanels.kt     # Breach, broker, repo audit & domain panels
│               │   ├── IntelligenceHubScreen.kt # 6-module intelligence center
│               │   ├── InvestigateScreen.kt   # Search & photo OSINT workspace
│               │   ├── MonitoringAndSourcesScreens.kt # Monitoring, audit log & source manager
│               │   ├── SetupScreen.kt         # Keystore onboarding & consent toggles
│               │   └── SherlockMainScreen.kt  # 5-tab adaptive navigation container
│               ├── theme/                     # Color.kt, Theme.kt, Type.kt
│               └── viewmodel/                 # PrivacyHubViewModel.kt, InvestigationViewModel.kt
```

---

## How to Use &amp; Auto-Updates

1. **First-Time Setup:**
   - Launch **Holmes 2.0**. Enter your display name/email or connect Google.
   - Review and toggle **External Provider Lookups** and **Gemini AI Synthesis**.
   - Optionally enter your own **Gemini API Key**, **HIBP API Key** (for email breach queries), and **GitHub Token**.
   - All credentials are encrypted immediately via Android Keystore.
2. **Explore the Intelligence Hub:**
   - **Breach Monitor:** Check email breach exposure, verify passphrase hashes with k-Anonymity, and explore public breach incidents.
   - **Data Brokers:** Filter credit bureaus and people-search brokers, and open official opt-out requests.
   - **API &amp; Secret Audit:** Audit an authorized GitHub repository for open secret alerts and sensitive configuration files.
   - **Domain Intel:** Inspect DNS records, CT subdomains, and CVE advisories.
3. **Run a Web / Photo OSINT Search:**
   - Switch to the **Search** tab. Enter a query or attach a photo from Camera or Gallery.
   - Pick your depth tier (`Alpha`, `Pro`, `Ultra`, or `Max`).
   - Interact with the **Evidence Graph**, review **Evidence Labels**, and tap **HTML** or **PDF** to export.
4. **Monitoring &amp; Data Control:**
   - Switch to **Monitor** to configure automated check targets, view the local audit log, or tap **Delete All My Data** to completely purge all stored credentials, searches, and cloud records.
5. **App Updates (`V2.000`):**
   - Access **App Updates (`V2.000`)** from the top-right account menu to check for newer releases and download the matching ABI APK.

---

## Configuration

### Android Permissions (`AndroidManifest.xml`)

| Permission | Type | Reason |
| :--- | :--- | :--- |
| `android.permission.INTERNET` | Install-time | Query public APIs, Gemini endpoints &amp; release checks |
| `android.permission.ACCESS_NETWORK_STATE` | Install-time | Verify connectivity before dispatching network requests |
| `android.permission.CAMERA` | Runtime | Capture live photos for visual search *(optional)* |
| `android.permission.POST_NOTIFICATIONS` | Runtime (Android 13+) | Notify when background research or monitor checks complete |

---

## Roadmap

### Completed (V2.000)
- [x] Android Keystore AES-256-GCM + Jetpack DataStore encryption foundation
- [x] Personal Data Breach Scanner (HIBP email lookups + keyless k-Anonymity passphrase testing)
- [x] Data Broker Exposure Intelligence compliance directory with official opt-out links
- [x] Authorized GitHub repository secret scanning &amp; sensitive-file hygiene audit
- [x] Domain DNS DoH, Certificate Transparency subdomains &amp; NIST NVD CVE inspector
- [x] Interactive Evidence Graph (Canvas with pulse animations &amp; node inspection)
- [x] Evidence Labels (`Confirmed by provider`, `Reported by an external source`, `Unverified / possible match`)
- [x] Absence != proof of safety caveats prominently displayed
- [x] Dossier export to standalone sanitized HTML and native vector PDF via SAF
- [x] Complete local &amp; cloud data wipe ("Delete All My Data")
- [x] 4 Multi-ABI Android 7.0+ APKs (`universal`, `arm64-v8a`, `armeabi-v7a`, `x86_64`)

### Planned
- [ ] On-device SQLite/Room offline cache for downloaded public CVE and broker datasets
- [ ] Native Compose Multiplatform desktop distribution for Windows, macOS, and Linux

---

## Contributing

1. Fork the repository.
2. Create your branch (`git checkout -b feature/improvement`).
3. Never commit personal API keys, `.env`, `debug.keystore`, or credentials.
4. Verify tests pass:
   ```bash
   gradle :app:testDebugUnitTest
   ```
5. Open a Pull Request.

---

## License

No `LICENSE` file is currently included in this repository. Add an appropriate open-source license (such as Apache-2.0 or MIT) before redistributing publicly.

---

## Acknowledgements

- [Jetpack Compose](https://developer.android.com/compose) &amp; [Material Design 3](https://m3.material.io/)
- [Have I Been Pwned](https://haveibeenpwned.com/) &amp; Troy Hunt for the k-Anonymity Pwned Passwords API
- [Google DoH](https://dns.google/) &amp; [crt.sh](https://crt.sh/)
- [NIST National Vulnerability Database (NVD)](https://nvd.nist.gov/)
- Public OSINT sources: Wikipedia, Wikimedia Commons, Reddit, Bluesky, Mastodon, Hacker News, StackExchange, GitHub, arXiv, OpenAlex, Internet Archive, and DuckDuckGo

---

## Support &amp; Contact

- **Issues &amp; Vulnerability Reports:** Open a ticket in the repository **Issues** tab.
- **Discussions:** Start a topic in **Discussions**.

---

<div align="center">
  <p><strong>Sherlock Holmes 2.0</strong> — Built with Kotlin &amp; Jetpack Compose for Android 7.0+ &amp; Windows (x86-64 WSA)</p>
  <p><a href="#holmes">Back to top &uarr;</a></p>
</div>
