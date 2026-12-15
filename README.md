<div align="center">

# 🩺 HealthFile

**Your family's health file — built by your phone, from the photos already on it.**

Private · Voice-first · 100% on-device AI

![Android Native](https://img.shields.io/badge/Android-Native%20(API%2026--35)-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin + Jetpack Compose](https://img.shields.io/badge/Kotlin%20%2B%20Compose-2.4.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Gemma 4 E2B](https://img.shields.io/badge/Gemma%204%20E2B-LiteRT--LM%200.18.0-6FD3B0?style=for-the-badge)
![ML Kit OCR](https://img.shields.io/badge/ML%20Kit-On--Device%20OCR-4285F4?style=for-the-badge&logo=google&logoColor=white)
![Works Offline](https://img.shields.io/badge/Works-Offline-0F1A17?style=for-the-badge)
![iQOO Builders Cup](https://img.shields.io/badge/iQOO%20Builders%20Cup-HealthTech-F2C27B?style=for-the-badge)

</div>

---

## Table of Contents

- [The Problem](#the-problem)
- [What HealthFile Does](#what-healthfile-does)
- [Screenshots](#screenshots)
- [User Flow](#user-flow)
- [Architecture](#architecture)
- [7-Step Ingest Pipeline](#7-step-ingest-pipeline)
- [Grounded Voice Answers](#grounded-voice-answers)
- [Tech Stack](#tech-stack)
- [Project Structure](#project-structure)
- [Getting Started](#getting-started)
- [Privacy, Safety & Device Care](#privacy-safety--device-care)
- [Roadmap](#roadmap)
- [Team Nexora](#team-nexora)
- [Credits & Disclaimer](#credits--disclaimer)

---

## The Problem

Indian families keep prescriptions, lab reports, discharge summaries, and pharmacy bills scattered across random camera photos and WhatsApp forwards. When a doctor asks for the last three HbA1c readings or a family needs a total of medical expenses for reimbursement, finding the right photo takes minutes — and uploading private health records to a cloud chatbot feels wrong.

According to the **National Health Accounts 2023-24**, Indian households pay **42.7%** of India's total health spending out of pocket. Families deserve a private, searchable record vault that runs entirely on the phone they already carry.

---

## What HealthFile Does

| | Feature | What's Built |
| :--- | :--- | :--- |
| 📂 | **Finds records by itself** | Photo Picker (`PickMultipleVisualMedia`), in-app camera (`TakePicture` + `FileProvider`), Android Share Sheet (`ACTION_SEND` / `ACTION_SEND_MULTIPLE` for images & PDFs), and optional MediaStore folder scans (Camera, WhatsApp Images, Downloads) via `WorkManager` ("Scan now" or periodic "Scan while charging"). |
| 🩺 | **Keeps only medical documents** | Runs bundled on-device ML Kit text recognition and filters out selfies, memes, and receipts without medical keywords before any heavy model runs. Low-confidence handwritten notes are saved as photos with `HANDWRITTEN` / `LOW_OCR` tags without guessing text. |
| ♻️ | **Never stores the same report twice** | Three-layer deduplication: exact URI check, SHA-256 byte hash, 64-bit perceptual dHash (Hamming distance `< 6` to catch recompressed WhatsApp forwards), plus a report-level duplicate key (`personId \| dateIso \| facility \| type \| values`). |
| 🧠 | **On-device reading with graceful fallback** | Uses **Gemma 4 E2B** (`litertlm-android`, GPU first with CPU fallback) returning strict JSON (validated with one retry) when the optional model file is present and device RAM is `>= 5.5 GB`. Automatically falls back to `LiteDocumentParser` regex rules for Indian labs, prescriptions, and bills. |
| 📈 | **Family timeline & sparkline trends** | Filter records by family member (`Me`, `Lakshmi R`, `Ravi K`, or any member you add) with colour-coded document chips, out-of-range markers (`"outside printed range"`, no advice), and Compose Canvas sparklines for **HbA1c**, **Fasting Sugar**, and **BP**. |
| 🎙️ | **Voice Ask in English & Tamil** | Push-to-talk `SpeechRecognizer` (prefers offline, `en-IN` / `ta-IN` toggle) with live waveform bars and `TextToSpeech` playback. Supports English and Tamil keywords for family relations, metrics, months, and spend queries. |
| ✅ | **AnswerChecker grounding** | `AskOrchestrator` never answers from LLM memory. It executes one of 6 local SQLite tools and checks every numeric token in the phrased reply via `AnswerChecker`. Any invented or mismatched number falls back to the deterministic SQL template. Every answer card links back to its original document. |
| 🧾 | **Medical spend summary (+ claim pack roadmap)** | Tracks bills by category (`MEDICINES`, `LAB`, `HOSPITAL`, `GENERAL`) and answers monthly/category spend queries in INR (`₹`) via `spend_summary`. *One-tap Claim Pack PDF export is planned on the Roadmap — not yet implemented.* |
| 🧪 | **Demo mode with `DEMO DATA`** | Setup includes **Load demo family records** inserting 6 clearly labelled `DEMO_DATA` records (3 lab reports for Lakshmi R, 1 clinic visit + prescription for Ravi K, 1 pharmacy bill, 1 hospital discharge bill) through the exact same Room tables so every chart and voice query works immediately. |

---

## Screenshots

> Add captured emulator/device images under `docs/screenshots/` to populate this gallery.

| Onboarding | Family Vault | Person Trends | Grounded Voice Ask |
| :---: | :---: | :---: | :---: |
| ![Onboarding](docs/screenshots/onboarding.png) | ![Vault](docs/screenshots/vault.png) | ![Trends](docs/screenshots/trends.png) | ![Voice Ask](docs/screenshots/ask.png) |

---

## User Flow

```mermaid
flowchart LR
    subgraph WaysIn["Ways In"]
        W1["Photo Picker & Camera"]
        W2["Share Intent (Image / PDF)"]
        W3["Folder Scan (Camera / WhatsApp / Downloads)"]
    end

    WaysIn --> Pipe["7-Step On-Device Ingest Pipeline"]
    Pipe --> Vault[("Family Health File (Local Room DB)")]

    Vault --> Timeline["Timeline & Person Sparkline Trends"]
    Vault --> Spend["Medical Spend Summary (INR)"]
    Spend -.-> Claim["Claim Pack PDF (Planned)"]

    Voice["User Voice / Text (en-IN / ta-IN)"] --> Ask["AskOrchestrator"]
    Ask --> Tools["HealthTools (6 SQLite Tools)"]
    Tools --> Vault
    Vault --> Checker["AnswerChecker + Source Cards"]
    Checker --> Reply["Spoken Answer + Open Original"]
```

---

## Architecture

HealthFile keeps all inference, indexing, and storage strictly inside the app process using singletons wired in `HealthFileApplication`. See [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) for full schema columns, tool contracts, and thermal/memory policy.

```mermaid
flowchart TB
    subgraph UI["UI (Jetpack Compose)"]
        Home["HomeScreen (Vault)"]
        Ask["AskScreen"]
        Detail["DocumentDetailScreen"]
        Setup["SetupScreen"]
        Onboard["OnboardingScreen & CreditsScreen"]
    end

    subgraph WaysIn["Ways In"]
        Picker["Photo Picker"]
        Share["Share Intent (SEND / SEND_MULTIPLE)"]
        Cam["Camera (FileProvider)"]
        Worker["FolderScanWorker (MediaStore + WorkManager)"]
    end

    subgraph Pipeline["IngestPipeline"]
        Hasher["ImageHasher (SHA-256 / dHash / PDF page 1)"]
        OCR["ML Kit OCR (bundled on-device)"]
        Gemma["GemmaEngineManager (LiteRT-LM GPU -> CPU)"]
        Lite["LiteDocumentParser (filter + regex + JSON validator)"]
    end

    subgraph DB["Room Database (healthfile_local.db)"]
        T1[("person")]
        T2[("source_file")]
        T3[("document")]
        T4[("measurement")]
        T5[("medicine")]
        T6[("bill")]
    end

    subgraph AskEngine["Ask Engine"]
        Orch["AskOrchestrator"]
        Tools["HealthTools (6 SQLite tools)"]
        Check["AnswerChecker"]
        Voice["VoiceController (SpeechRecognizer + TTS)"]
    end

    Thermal["ThermalMonitor (status, headroom, battery temp, RAM)"]

    Picker & Share & Cam & Worker --> Pipeline
    Home --> Picker
    Home --> Cam
    Setup --> Worker
    Thermal --> Pipeline
    Thermal --> Orch
    Hasher --> OCR --> Lite
    Lite --> Gemma
    Gemma --> Lite
    Pipeline --> DB
    Home & Detail & Setup --> DB

    Ask --> Voice
    Voice --> Orch
    Orch --> Gemma
    Orch --> Tools
    Tools --> DB
    Orch --> Check
    Check --> Ask
    Detail --> Hasher
```

---

## 7-Step Ingest Pipeline

Cheapest checks run first so non-medical photos and duplicates are discarded before OCR or Gemma inference ever starts.

```mermaid
flowchart TD
    Start(["Incoming URI (Image or PDF page 1)"]) --> S1["Step 1: URI seen before?"]
    S1 -- "Yes" --> Skip1["Skip (already indexed)"]
    S1 -- "No" --> S2["Step 2: SHA-256 exact hash match?"]

    S2 -- "Yes" --> Skip2["Skip (SKIPPED_DUP_SHA)"]
    S2 -- "No" --> S3["Step 3: 64-bit dHash Hamming < 6?"]

    S3 -- "Yes" --> Skip3["Skip (SKIPPED_DUP_DHASH)"]
    S3 -- "No" --> S4["Step 4: ML Kit OCR + medical keyword filter"]

    S4 -- "Non-medical" --> Skip4["Skip (SKIPPED_NON_MEDICAL)"]
    S4 -- "Low OCR confidence" --> HW["Flag HANDWRITTEN (skip auto-read)"]
    S4 -- "Medical text" --> S5["Step 5: Read (Gemma 4 E2B retry x1, else Lite regex)"]

    HW --> S6["Step 6: Report-level duplicate key match?"]
    S5 --> S6

    S6 -- "Yes" --> Skip6["Skip (SKIPPED_DUP_REPORT)"]
    S6 -- "No" --> S7["Step 7: Save to Room (person, source_file, document, measurement, medicine, bill)"]
    S7 --> Done(["Visible in Vault Timeline & Ask"])
```

---

## Grounded Voice Answers

```mermaid
sequenceDiagram
    actor User
    participant VC as VoiceController
    participant AO as AskOrchestrator
    participant HT as HealthTools
    participant DB as Room (healthfile_local.db)
    participant AC as AnswerChecker

    User->>VC: Speak or type question (en-IN / ta-IN)
    VC-->>AO: Final transcript
    AO->>AO: Route to tool (Gemma JSON if loaded, else keyword rules)
    AO->>HT: execute(ToolCall)
    HT->>DB: Query measurements / medicines / bills / documents
    DB-->>HT: Matching local rows + source metadata
    HT-->>AO: factsJson + templateAnswer + SourceCardInfo[]
    opt Gemma 4 E2B loaded and sources non-empty
        AO->>AO: Rewrite factsJson in 1-2 factual sentences
        AO->>AC: isGrounded(candidateAnswer, factsCorpus)
        AC-->>AO: Pass -> "Gemma + Verified" | Fail -> "Template fallback"
    end
    AO-->>User: Answer card with badge, source chips, and Open Original
    AO->>VC: speak(finalText, locale)
    VC-->>User: Spoken reply via TextToSpeech
```

---

## Tech Stack

| Layer | Library / Technology | Version |
| :--- | :--- | :--- |
| Language & Build | Kotlin, AGP, KSP | `2.4.21` / `9.1.1` / `2.3.14` |
| Android Targets | `minSdk` / `targetSdk` / `compileSdk` | `26` / `35` / `36.1` |
| UI & Navigation | Jetpack Compose BOM, Material 3, Navigation Compose, Activity Compose | `2024.09.00` / `2.8.9` / `1.10.1` |
| Local AI Runtime | LiteRT-LM (`com.google.ai.edge.litertlm:litertlm-android`) — Gemma 4 E2B (`gemma-4-E2B-it.litertlm`, downloaded optionally on Wi-Fi) | `0.18.0` |
| On-Device OCR | Google ML Kit Text Recognition (bundled offline Latin model) | `16.0.1` |
| Database & Settings | Room (`healthfile_local.db`, v1), DataStore Preferences (`healthfile_settings`) | `2.7.0` / `1.1.7` |
| Background Work | WorkManager (`FolderScanWorker`) | `2.10.1` |
| Media & Rendering | Coil Compose, Android `PdfRenderer`, `ExifInterface`, `FileProvider` | `2.7.0` / Platform |
| Voice I/O | Android `SpeechRecognizer` (prefers offline) & `TextToSpeech` | Platform |
| Async & Testing | Kotlin Coroutines, JUnit, Robolectric | `1.10.2` / `4.13.2` / `4.16.1` |

---

## Project Structure

```text
.
├── README.md
├── docs/
│   ├── ARCHITECTURE.md
│   └── screenshots/
│       └── .gitkeep
├── gradle/
│   └── libs.versions.toml
└── app/src/
    ├── main/
    │   ├── AndroidManifest.xml
    │   ├── java/com/example/
    │   │   ├── HealthFileApplication.kt      # App singletons & onTrimMemory() unload
    │   │   ├── MainActivity.kt               # Edge-to-edge shell, nav, share intents
    │   │   ├── ai/
    │   │   │   ├── GemmaEngineManager.kt     # Single-thread LiteRT-LM owner (GPU -> CPU)
    │   │   │   └── ModelDownloadManager.kt   # Wi-Fi-only DownloadManager for Gemma 4 E2B
    │   │   ├── ask/
    │   │   │   ├── AnswerChecker.kt          # Numeric grounding guard
    │   │   │   ├── AskOrchestrator.kt        # Route -> SQLite tool -> phrase -> verify
    │   │   │   ├── HealthTools.kt            # 6 local SQLite query tools
    │   │   │   └── VoiceController.kt        # Offline-preferring STT + TTS
    │   │   ├── data/
    │   │   │   ├── DemoDataSeeder.kt         # 6 tagged DEMO_DATA sample records
    │   │   │   ├── Entities.kt               # 6 Room entities & parsed models
    │   │   │   ├── HealthDao.kt              # Room DAO queries
    │   │   │   ├── HealthDatabase.kt         # Room DB (healthfile_local.db, v1)
    │   │   │   ├── HealthRepository.kt       # Person matching & repository API
    │   │   │   └── SettingsStore.kt          # DataStore (healthfile_settings)
    │   │   ├── device/
    │   │   │   └── ThermalMonitor.kt         # Thermal status, headroom, battery, RAM
    │   │   ├── ingest/
    │   │   │   ├── FolderScanWorker.kt       # MediaStore + WorkManager folder scan
    │   │   │   ├── ImageHasher.kt            # SHA-256, 64-bit dHash, EXIF, PDF page 1
    │   │   │   ├── IngestPipeline.kt         # 7-step pipeline + thermal pause gate
    │   │   │   └── LiteDocumentParser.kt     # Medical filter, regex reader, JSON validator
    │   │   └── ui/
    │   │       ├── HealthFileViewModel.kt    # Shared UI state & actions
    │   │       ├── components/
    │   │       │   ├── SharedComponents.kt
    │   │       │   └── VisualWidgets.kt      # Sparklines, 7-step stepper, waveform
    │   │       ├── screens/
    │   │       │   ├── AskScreen.kt
    │   │       │   ├── CreditsScreen.kt
    │   │       │   ├── DocumentDetailScreen.kt
    │   │       │   ├── HomeScreen.kt
    │   │       │   ├── OnboardingScreen.kt
    │   │       │   └── SetupScreen.kt
    │   │       └── theme/
    │   │           ├── Color.kt
    │   │           ├── Theme.kt
    │   │           └── Type.kt
    │   └── res/
    │       ├── drawable/                     # Adaptive icon & bundled art
    │       ├── font/                         # space_grotesk, plus_jakarta_sans, jetbrains_mono
    │       └── xml/                          # backup_rules, data_extraction_rules, file_paths
    └── test/java/com/example/
        ├── ExampleRobolectricTest.kt
        ├── ExampleUnitTest.kt
        └── HealthFileLogicTest.kt            # Dedupe, Lite regex, JSON validation, AnswerChecker
```

---

## Getting Started

1. **Open in Android Studio** (Ladybug or newer supporting AGP `9.1.1`) and let Gradle sync.
2. **Run** the app on an Android 8.0+ (`minSdk = 26`) device or emulator.
3. **Explore immediately with demo data**: open **Setup → Load demo family records** to insert the 6 clearly marked `DEMO_DATA` records and try timeline filters, sparklines, and Voice Ask.
4. **Optional — enable Gemma 4 E2B multimodal reading**: on a device with at least **6 GB RAM** (checked as `>= 5.5 GB` usable), open **Setup** and trigger the one-time **~2.6 GB Wi-Fi-only download** of `gemma-4-E2B-it.litertlm` into `getExternalFilesDir("models")`. Without the model file, HealthFile works fully offline using ML Kit OCR + `LiteDocumentParser`.

**Command-line build & tests:**

```bash
./gradlew assembleDebug
./gradlew :app:testDebugUnitTest
```

---

## Privacy, Safety & Device Care

- **Zero record uploads:** Health photos, PDFs, OCR text, and database rows never leave the device. The `INTERNET` permission is used strictly for the user-initiated, Wi-Fi-only `DownloadManager` fetch of the optional Gemma 4 E2B model file.
- **No cloud backups:** `android:allowBackup="false"`, and both `backup_rules.xml` and `data_extraction_rules.xml` exclude `database`, `file`, and `sharedpref` domains from cloud backup and device-to-device transfer.
- **No duplicate gallery copies:** Gallery images are referenced by `content://` URI rather than copied permanently into app storage. PDF page 1 is rendered transiently to `cacheDir/pdf_cache/` for inference and deleted immediately in `finally`.
- **Grounded, non-diagnostic replies:** Every number is backed by a SQLite row and checked by `AnswerChecker`. Out-of-range lab values show only `"outside printed range"` — never medical advice or diagnosis. Every Ask answer card links straight to the source report.
- **Thermal & memory protection:**
  - `ThermalMonitor` pauses ingestion if Android thermal status reaches `THERMAL_STATUS_SEVERE`, battery temperature hits `>= 43°C`, or thermal headroom reaches `>= 0.95f` (up to 12 × 5-second cooling checks before safely stopping).
  - Heavy background folder scans run with `requiresCharging = true` and `requiresDeviceIdle = true` every 6 hours.
  - `GemmaEngineManager` owns at most **one** LiteRT-LM `Engine` on a single daemon thread and unloads immediately on `Application.onTrimMemory()` / `onLowMemory()`.
- **Clearly labelled demo records:** All sample records inserted from Setup carry the `DEMO_DATA` tag and reader marker and contain completely fictional data.

---

## Roadmap

**Done**
- [x] Four ways in: Photo Picker, Camera (`FileProvider`), Share Intent (`image/*` & `application/pdf`), and optional MediaStore folder scan (`WorkManager`)
- [x] 7-step on-device ingest pipeline with SHA-256, 64-bit dHash, ML Kit OCR filter, handwritten detection, and report-level deduplication
- [x] Optional on-device Gemma 4 E2B reader (LiteRT-LM, GPU → CPU fallback, strict JSON + retry) with `LiteDocumentParser` regex fallback
- [x] Family timeline, Compose Canvas sparkline trends (HbA1c, Fasting Sugar, BP), and INR spend summary
- [x] Voice-first Ask (`en-IN` / `ta-IN`), 6 SQLite tools, `AnswerChecker` numeric grounding, and source cards with Open Original
- [x] Demo Mode (`DEMO_DATA`), thermal pause guard, and local unit tests (`HealthFileLogicTest`)

**Next**
- [ ] One-tap insurance **Claim Pack PDF** export bundled with bill summaries and source scans
- [ ] Offline **Tamil speech recognition** using AI4Bharat IndicConformer
- [ ] On-device semantic search with **EmbeddingGemma**
- [ ] Performance and thermal tuning on **iQOO 16**

---

## Team Nexora

- **Nagarajan R** *(team lead)*
- **Venket Raj S**
- **Mohammed Sharuk M S**

---

## Credits & Disclaimer

- **Models & ML:** [Gemma 4](https://ai.google.dev/gemma) (Apache-2.0), [LiteRT-LM](https://ai.google.dev/edge/litert), Google ML Kit Text Recognition
- **Android Stack:** Jetpack Compose, Material 3, Room, DataStore, WorkManager, Coil
- **Typography (SIL OFL):** Space Grotesk, Plus Jakarta Sans, JetBrains Mono (bundled locally in `app/src/main/res/font/`)

> **Disclaimer:** HealthFile is a hackathon prototype for organising a family's own records. It is not a medical device and does not provide diagnosis or treatment advice.
