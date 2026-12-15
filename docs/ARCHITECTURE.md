# HealthFile — Architecture Guide

This document expands on the architecture diagrams in [`README.md`](../README.md) with component responsibilities, exact Room table definitions, the 6 local Ask tools, and the device memory/thermal lifecycle.

---

## 1. System Architecture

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

## 2. Component Responsibilities

| Component | Package / File | Responsibility |
| :--- | :--- | :--- |
| **`HealthFileApplication`** | `com.example.HealthFileApplication` | Owns app-scoped singletons (`HealthDatabase`, `HealthRepository`, `SettingsStore`, `ThermalMonitor`, `GemmaEngineManager`, `ModelDownloadManager`, `IngestPipeline`, `AskOrchestrator`). Triggers `gemmaEngineManager.unloadAsync()` on `onTrimMemory()` and `onLowMemory()`. |
| **`MainActivity`** | `com.example.MainActivity` | Edge-to-edge host managing Navigation Compose routes (`HOME`, `ASK`, `SETUP`, `CREDITS`, `DETAIL`), first-run `OnboardingScreen`, adaptive `NavigationBar` / `NavigationRail`, and incoming `ACTION_SEND` / `ACTION_SEND_MULTIPLE` intents (`image/*`, `application/pdf`). |
| **`ImageHasher`** | `ingest/ImageHasher.kt` | Streams SHA-256 byte digests, computes 64-bit perceptual dHash from a 9×8 grayscale downsample (plus `hammingDistance`), handles EXIF rotation and downscaling (`maxDim = 1600`), renders PDF page 1 via `PdfRenderer`, and writes temporary inference JPEGs inside `cacheDir/pdf_cache/`. |
| **`LiteDocumentParser`** | `ingest/LiteDocumentParser.kt` | Keyword-based medical document filter (`isMedicalDocument`), handwritten detection (`isLikelyHandwritten`), strict JSON validator for Gemma output (`parseStrictGemmaJson`), regex fallback parser for Indian labs/prescriptions/bills (`parseWithRegex`), canonical test name mapping, date parsing, and report-level `buildDedupeKey`. |
| **`IngestPipeline`** | `ingest/IngestPipeline.kt` | Serializes ingestion via a `Mutex` on `Dispatchers.IO`. Orchestrates all 7 steps, runs bundled ML Kit `TextRecognition`, retries invalid Gemma JSON once before falling back to `LiteDocumentParser`, enforces thermal pause checks between items, deletes temporary JPEGs in `finally`, and publishes `IngestProgress` telemetry (`docsPerMinute`, `lastModelMs`, step labels, counters). |
| **`FolderScanWorker`** | `ingest/FolderScanWorker.kt` | `CoroutineWorker` querying `MediaStore.Images.Media.EXTERNAL_CONTENT_URI` for user-selected folders (`Camera`, `WhatsApp Images`, `Downloads`). Enqueues up to 120 URIs per run (scanning the newest 250 matches) for either one-time `"Scan now"` (`healthfile_scan_now`) or 6-hour periodic `"Scan while charging"` (`healthfile_scan_charging` with `requiresCharging` + `requiresDeviceIdle`). |
| **`GemmaEngineManager`** | `ai/GemmaEngineManager.kt` | Single-thread daemon executor (`litertlm-engine-thread`) + `Mutex` owning at most one LiteRT-LM `Engine` (`gemma-4-E2B-it.litertlm` from `getExternalFilesDir("models")`). Tries `Backend.GPU()` first (with `visionBackend = Backend.GPU()`) and falls back to `Backend.CPU()`. Never calls `close()` on an engine whose `initialize()` threw. Closes each single-turn `Conversation` immediately after `sendMessage()`. |
| **`ModelDownloadManager`** | `ai/ModelDownloadManager.kt` | Enqueues a user-initiated, Wi-Fi-only, unmetered, non-roaming Android `DownloadManager` request for `gemma-4-E2B-it.litertlm` (~2.6 GB) and polls progress via a `Flow<DownloadStatus>`. |
| **`ThermalMonitor`** | `device/ThermalMonitor.kt` | Listens to `ACTION_BATTERY_CHANGED` (temperature) and `PowerManager.OnThermalStatusChangedListener` (API 29+), queries `getThermalHeadroom(10)` (API 30+), and reads `ActivityManager.MemoryInfo` (free/total RAM). Exposes `StateFlow<DeviceTelemetry>`. |
| **`AskOrchestrator`** | `ask/AskOrchestrator.kt` | Routes user questions to a `ToolCall` using Gemma JSON (if loaded) or deterministic English/Tamil keyword rules (`routeWithRules`), executes `HealthTools`, optionally rewrites verified `factsJson` via Gemma (1–2 concise sentences), validates with `AnswerChecker`, and returns an `AskMessage` with badge (`"Verified SQL"`, `"Gemma + Verified"`, or `"Template fallback"`) and source cards. |
| **`HealthTools`** | `ask/HealthTools.kt` | Implements the 6 read-only SQLite query tools, resolves family members by name/relation/alias (including Tamil words like `அம்மா`, `அப்பா`, `என்`), formats INR totals, and constructs `SourceCardInfo` links. |
| **`AnswerChecker`** | `ask/AnswerChecker.kt` | Extracts normalized numeric tokens (`\d[\d,]*(?:\.\d+)?`, stripping commas and `.0`/`.00` suffixes) from both the LLM-phrased candidate answer and `factsCorpusForChecker`. Returns `true` only if **every** number in the candidate exists in the verified tool facts. |
| **`VoiceController`** | `ask/VoiceController.kt` | Wraps `SpeechRecognizer` (`EXTRA_PREFER_OFFLINE = true`, partial results, live `rmsDb` for waveform bars, `en-IN` / `ta-IN`) and `TextToSpeech` (falls back to `en-IN` if requested voice data is missing). |
| **`SettingsStore`** | `data/SettingsStore.kt` | DataStore Preferences (`healthfile_settings`) storing Lite Mode toggle, folder scan toggles, charging scan flag, speech locale, TTS toggle, active model download ID, last scan summary, and onboarding completion. |
| **`DemoDataSeeder`** | `data/DemoDataSeeder.kt` | Inserts 3 family members (`Me`, `Lakshmi R`, `Ravi K`) and 6 clearly marked `DEMO_DATA` records into the exact same Room tables used by real ingestion. |

---

## 3. Room Database Schema (`healthfile_local.db`, v1)

```mermaid
erDiagram
    person ||--o{ document : "person_id (SET_NULL)"
    source_file ||--o{ document : "source_file_id (CASCADE)"
    document ||--o{ measurement : "document_id (CASCADE)"
    document ||--o{ medicine : "document_id (CASCADE)"
    document ||--o{ bill : "document_id (CASCADE)"

    person {
        INTEGER id PK
        TEXT name
        TEXT relation
        TEXT aliases
        INTEGER created_at
    }

    source_file {
        INTEGER id PK
        TEXT uri UK
        TEXT display_name
        TEXT sha256
        INTEGER d_hash
        TEXT mime_type
        TEXT status
        TEXT skip_reason
        TEXT ocr_text
        REAL ocr_confidence
        INTEGER scanned_at
    }

    document {
        INTEGER id PK
        INTEGER source_file_id FK
        INTEGER person_id FK
        TEXT type
        TEXT patient_name_printed
        TEXT date_iso
        INTEGER date_epoch
        TEXT facility
        TEXT doctor
        TEXT summary_line
        TEXT tags
        TEXT dedupe_key UK
        TEXT reader_used
        INTEGER inference_ms
        INTEGER is_handwritten
        TEXT ocr_text
        INTEGER created_at
    }

    measurement {
        INTEGER id PK
        INTEGER document_id FK
        INTEGER person_id
        TEXT canonical_name
        TEXT name_printed
        REAL value_numeric
        REAL value_secondary
        TEXT value_display
        TEXT unit
        REAL ref_low
        REAL ref_high
        TEXT flag
        TEXT date_iso
        INTEGER date_epoch
    }

    medicine {
        INTEGER id PK
        INTEGER document_id FK
        INTEGER person_id
        TEXT name
        TEXT dose
        TEXT frequency
        TEXT date_iso
        INTEGER date_epoch
    }

    bill {
        INTEGER id PK
        INTEGER document_id FK
        INTEGER person_id
        TEXT facility
        REAL total_amount
        TEXT currency
        TEXT category
        TEXT date_iso
        INTEGER date_epoch
    }
```

### Table Details & Indices

- **`person`** — Family members.
  - Columns: `id` (PK, auto), `name`, `relation` (`self`, `mother`, `father`, `spouse`, `child`, `other`), `aliases` (comma-separated, e.g. `"Amma,Mom"`), `created_at`.
  - Indices: `name`.
- **`source_file`** — Every scanned URI and its deduplication state. Gallery files are never copied permanently; `uri` holds the original `content://` reference (or `demo://healthfile/...` for demo records).
  - Columns: `id` (PK, auto), `uri` (unique), `display_name`, `sha256`, `d_hash` (64-bit `Long`), `mime_type`, `status` (`INDEXED`, `SKIPPED_NON_MEDICAL`, `SKIPPED_DUP_SHA`, `SKIPPED_DUP_DHASH`, `SKIPPED_DUP_REPORT`, `ERROR`), `skip_reason`, `ocr_text`, `ocr_confidence`, `scanned_at`.
  - Indices: `uri` (unique), `sha256`, `d_hash`.
- **`document`** — Indexed medical record metadata.
  - Columns: `id` (PK, auto), `source_file_id` (FK → `source_file.id` `CASCADE`), `person_id` (FK → `person.id` `SET_NULL`, nullable), `type` (`LAB_REPORT`, `PRESCRIPTION`, `BILL`, `DISCHARGE`, `OTHER`), `patient_name_printed`, `date_iso` (`yyyy-MM-dd`), `date_epoch`, `facility`, `doctor`, `summary_line`, `tags` (e.g. `HANDWRITTEN,LOW_OCR`, `DEMO_DATA`), `dedupe_key` (unique), `reader_used` (`GEMMA_GPU`, `GEMMA_CPU`, `LITE_REGEX`, `HANDWRITTEN_SAVED`, `DEMO_DATA`), `inference_ms`, `is_handwritten`, `ocr_text`, `created_at`.
  - Indices: `source_file_id`, `person_id`, `dedupe_key` (unique), `date_epoch`.
- **`measurement`** — Extracted lab values and vitals.
  - Columns: `id` (PK, auto), `document_id` (FK → `document.id` `CASCADE`), `person_id` (nullable), `canonical_name`, `name_printed`, `value_numeric` (systolic for BP), `value_secondary` (diastolic for BP, nullable), `value_display`, `unit`, `ref_low`, `ref_high`, `flag` (`LOW`, `HIGH`, `NORMAL`, `""`), `date_iso`, `date_epoch`.
  - Indices: `document_id`, `person_id`, `canonical_name`, `date_epoch`.
- **`medicine`** — Extracted prescription entries.
  - Columns: `id` (PK, auto), `document_id` (FK → `document.id` `CASCADE`), `person_id` (nullable), `name`, `dose`, `frequency`, `date_iso`, `date_epoch`.
  - Indices: `document_id`, `person_id`, `date_epoch`.
- **`bill`** — Extracted financial totals for spend tracking.
  - Columns: `id` (PK, auto), `document_id` (FK → `document.id` `CASCADE`), `person_id` (nullable), `facility`, `total_amount`, `currency` (default `"INR"`), `category` (`MEDICINES`, `LAB`, `HOSPITAL`, `GENERAL`), `date_iso`, `date_epoch`.
  - Indices: `document_id`, `person_id`, `date_epoch`.

> Note: `healthfile_local.db` is created with `exportSchema = false` at version `1`.

---

## 4. Ingest Pipeline Flow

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

- **BP reference flagging**: Systolic `< 90` or diastolic `< 60` is flagged `LOW`; systolic `>= 140` or diastolic `>= 90` is flagged `HIGH`; otherwise `NORMAL`. Other measurements compare `value_numeric` against printed `ref_low` / `ref_high` only.
- **Handwritten guard**: When OCR confidence is low (`LiteDocumentParser.isLikelyHandwritten`), the pipeline saves the photo with `HANDWRITTEN,LOW_OCR` tags and skips automatic value extraction.

---

## 5. Grounded Voice Answers & the 6 Ask Tools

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

All 6 tools return a `ToolExecutionResult` containing `toolName`, `factsJson`, `templateAnswer`, `sources: List<SourceCardInfo>`, and `factsCorpusForChecker`.

| Tool Name | Key `ToolCall` Parameters | What It Queries & Returns |
| :--- | :--- | :--- |
| **`get_values`** | `metric`, `mode` (`latest`, `lowest`, `highest`), `personNameOrRelation` | Queries `measurement` (filtering synonyms such as `sugar`/`glucose`/`fbs`/`ppbs` and `hba1c`/`a1c`/`glycated`). For `lowest` BP, prefers readings with systolic `< 100` or diastolic `< 65`. Returns the single chosen reading with `value`, `unit`, `date`, `facility`, `person`, `flag`, and 1 source card. |
| **`get_trend`** | `metric`, `count` (`1..10`, default `3`), `personNameOrRelation` | Queries the latest `N` matching rows from `measurement` ordered newest-first. Returns a JSON `values` array plus deduplicated source cards for each contributing report. |
| **`spend_summary`** | `month` (`1..12`), `category` (`MEDICINES`, `LAB`, `HOSPITAL`), `personNameOrRelation` | Queries `bill` filtered by optional month and category, sums `totalAmount` in INR (`₹`), and returns `total_amount`, `total_numeric`, `bill_count`, `currency`, `items` array, and unique source cards. |
| **`list_medicines`** | `personNameOrRelation` | Queries `medicine`, deduplicates by lowercased medicine name (keeping the newest entry, capped at 15), and returns `count`, `medicines` (`name`, `dose`, `frequency`, `date`), and source cards. |
| **`find_documents`** | `docType` (`DocumentType`), `month` (`1..12`), `count` (`1..10`), `personNameOrRelation` | Filters all indexed documents by person, document type, and month. Returns `count`, `documents` summary array (`type`, `facility`, `date`, `summary`), and matching source cards. |
| **`search_text`** | `searchQuery`, `personNameOrRelation` | Fallback full-text search across stored documents (up to 8 results, or newest 5 when query is blank). Returns `query`, `count`, and matching source cards. |

---

## 6. Memory & Thermal Plan

HealthFile is engineered to stay responsive and cool while running optional multimodal inference on consumer Android phones:

1. **RAM Gate (`DeviceTelemetry.hasEnoughRamForGemma`)**: Checks `totalRamGb >= 5.5f` (accounts for OS-reserved memory on 6 GB RAM phones). Devices below this threshold stay on the zero-overhead `LiteDocumentParser` path automatically.
2. **Single-Model Ownership (`GemmaEngineManager`)**:
   - Holds at most **one** `Engine` instance inside the application process.
   - Executes all `Engine` and `Conversation` calls on a single daemon thread (`litertlm-engine-thread`) guarded by a `Mutex`.
   - Attempts `Backend.GPU()` first (OpenCL via optional `libOpenCL.so` / `libvndksupport.so` declarations in `AndroidManifest.xml`), falling back cleanly to `Backend.CPU()`.
   - Closes each single-turn `Conversation` in a `finally` block right after inference to reclaim KV-cache memory immediately.
3. **Aggressive Unload on Memory Pressure (`HealthFileApplication`)**:
   - Calls `gemmaEngineManager.unloadAsync()` on `onLowMemory()` and in `onTrimMemory(level)` whenever `level >= TRIM_MEMORY_BACKGROUND`, `TRIM_MEMORY_RUNNING_CRITICAL`, or `TRIM_MEMORY_RUNNING_LOW`.
4. **Thermal Pause Gate (`ThermalMonitor` + `IngestPipeline`)**:
   - Marks `shouldPauseIngest = true` when any of these conditions triggers:
     - `PowerManager.currentThermalStatus >= THERMAL_STATUS_SEVERE` (API 29+)
     - Battery temperature `>= 43.0°C` (`ACTION_BATTERY_CHANGED`)
     - `PowerManager.getThermalHeadroom(10) >= 0.95f` (API 30+)
   - Before each document, `IngestPipeline` pauses and re-polls every **5 seconds** up to **12 ticks** (60 seconds). If the phone is still hot after cooling wait, ingestion stops gracefully without losing already-indexed documents.
5. **Charging-Only Background Scans (`FolderScanWorker`)**:
   - Periodic MediaStore scans run every **6 hours** with `requiresCharging = true` and `requiresDeviceIdle = true`, capping batch work at 120 URIs per run.
6. **Zero Permanent Photo Copies**:
   - Gallery media is accessed via `content://` URI, downscaled to `maxDim = 1600` in memory, recycled inside `finally`, and temporary JPEG files for Gemma vision input are written inside `cacheDir/pdf_cache/` and deleted immediately after inference.

---

## 7. Security & Privacy Boundaries

- **Permissions:** `INTERNET` and `ACCESS_NETWORK_STATE` exist strictly for the user-initiated Wi-Fi-only `DownloadManager` download of `gemma-4-E2B-it.litertlm`. `CAMERA`, `RECORD_AUDIO`, and `READ_MEDIA_IMAGES` (or `READ_EXTERNAL_STORAGE` up to API 32) are requested only when the user invokes those features.
- **Backup Exclusion:** `android:allowBackup="false"`, and both `res/xml/backup_rules.xml` and `res/xml/data_extraction_rules.xml` exclude `database`, `file`, and `sharedpref` from cloud backup and device transfer.
- **Non-Diagnostic Scope:** HealthFile organises personal records and surfaces `"outside printed range"` flags without diagnosis or treatment advice. It is a hackathon prototype, not a medical device.
