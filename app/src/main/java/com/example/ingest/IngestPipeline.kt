package com.example.ingest

import android.content.Context
import android.net.Uri
import com.example.ai.ActiveReader
import com.example.ai.GemmaEngineManager
import com.example.data.BillEntity
import com.example.data.DocumentType
import com.example.data.HealthRepository
import com.example.data.MeasurementEntity
import com.example.data.MedicineEntity
import com.example.data.ParsedDocument
import com.example.data.SettingsStore
import com.example.data.SourceFileEntity
import com.example.device.ThermalMonitor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

data class IngestProgress(
    val isRunning: Boolean = false,
    val isPausedForThermal: Boolean = false,
    val pauseReason: String? = null,
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val stepLabel: String = "",
    val indexedCount: Int = 0,
    val skippedDuplicateCount: Int = 0,
    val skippedNonMedicalCount: Int = 0,
    val handwrittenCount: Int = 0,
    val lastReaderUsed: String = "Lite",
    val lastModelMs: Long = 0L,
    val docsPerMinute: Float = 0f,
    val completedBanner: String? = null,
)

class IngestPipeline(
    private val context: Context,
    private val repository: HealthRepository,
    private val engineManager: GemmaEngineManager,
    private val thermalMonitor: ThermalMonitor,
    private val settingsStore: SettingsStore,
) {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val pipelineMutex = Mutex()

    private val _progress = MutableStateFlow(IngestProgress())
    val progress: StateFlow<IngestProgress> = _progress.asStateFlow()

    companion object {
        private const val DHASH_HAMMING_THRESHOLD = 6

        private const val EXTRACTION_SYSTEM_PROMPT =
            "You extract structured facts from Indian medical documents (lab reports, prescriptions, pharmacy bills, discharge summaries). Output ONLY strict valid JSON with no markdown fences or commentary. Never add medical advice."

        private const val EXTRACTION_USER_PROMPT =
            """Extract fields strictly matching this JSON schema:
{"type":"LAB_REPORT|PRESCRIPTION|BILL|DISCHARGE|OTHER","patient_name":"","date":"YYYY-MM-DD","doctor":"","facility":"","tests":[{"name":"","value":"","unit":"","ref_low":null,"ref_high":null}],"medicines":[{"name":"","dose":"","frequency":""}],"total_amount":null}
Return empty strings or empty arrays when unknown."""
    }

    suspend fun ingestUris(uris: List<Uri>, sourceTag: String = "manual"): IngestProgress =
        withContext(Dispatchers.IO) {
            if (uris.isEmpty()) return@withContext _progress.value

            pipelineMutex.withLock {
                val startTime = System.currentTimeMillis()
                var indexed = 0
                var skippedDup = 0
                var skippedNonMed = 0
                var handwritten = 0
                var lastReader = ActiveReader.LITE.badgeLabel
                var lastMs = 0L

                val settings = settingsStore.getSettings()
                val telemetry = thermalMonitor.refresh()
                val allowGemma = !settings.liteMode && telemetry.hasEnoughRamForGemma

                _progress.value = IngestProgress(
                    isRunning = true,
                    currentIndex = 0,
                    totalCount = uris.size,
                    stepLabel = "Starting ingest…",
                )

                for ((idx, uri) in uris.withIndex()) {
                    // Thermal pause gate
                    var thermalSnap = thermalMonitor.refresh()
                    if (thermalSnap.shouldPauseIngest) {
                        _progress.value = _progress.value.copy(
                            isPausedForThermal = true,
                            pauseReason = thermalSnap.pauseReason,
                            stepLabel = "Paused to cool down (${thermalSnap.thermalStatusLabel})",
                        )
                        var waitTicks = 0
                        while (thermalSnap.shouldPauseIngest && waitTicks < 12) {
                            delay(5000L)
                            thermalSnap = thermalMonitor.refresh()
                            waitTicks++
                        }
                        if (thermalSnap.shouldPauseIngest) {
                            break
                        }
                        _progress.value = _progress.value.copy(isPausedForThermal = false, pauseReason = null)
                    }

                    val uriStr = uri.toString()
                    updateProgress(idx + 1, uris.size, "1/7 Checking URI…", indexed, skippedDup, skippedNonMed, handwritten, lastReader, lastMs, startTime)

                    // Step 1: Skip URIs already seen
                    if (repository.findSourceByUri(uriStr) != null) {
                        skippedDup++
                        continue
                    }

                    val displayName = ImageHasher.getDisplayName(context, uri)
                    val mimeType = ImageHasher.getMimeType(context, uri)

                    // Step 2: SHA-256 exact duplicate
                    updateProgress(idx + 1, uris.size, "2/7 Hashing SHA-256…", indexed, skippedDup, skippedNonMed, handwritten, lastReader, lastMs, startTime)
                    val sha = ImageHasher.sha256(context, uri)
                    if (sha.isBlank()) {
                        continue
                    }
                    if (repository.findSourceBySha256(sha) != null) {
                        repository.recordSourceFile(
                            SourceFileEntity(
                                uri = uriStr,
                                displayName = displayName,
                                sha256 = sha,
                                dHash = 0L,
                                mimeType = mimeType,
                                status = "SKIPPED_DUP_SHA",
                                skipReason = "Exact SHA-256 duplicate",
                            )
                        )
                        skippedDup++
                        continue
                    }

                    // Decode bitmap (page 1 if PDF)
                    val bitmap = ImageHasher.loadBitmapForProcessing(context, uri, mimeType, maxDim = 1600)
                    if (bitmap == null) {
                        repository.recordSourceFile(
                            SourceFileEntity(
                                uri = uriStr,
                                displayName = displayName,
                                sha256 = sha,
                                dHash = 0L,
                                mimeType = mimeType,
                                status = "ERROR",
                                skipReason = "Could not decode image/PDF",
                            )
                        )
                        continue
                    }

                    var tempInferFile: java.io.File? = null
                    try {
                        // Step 3: 64-bit dHash look-alike duplicate (Hamming < 6)
                        updateProgress(idx + 1, uris.size, "3/7 Checking look-alike dHash…", indexed, skippedDup, skippedNonMed, handwritten, lastReader, lastMs, startTime)
                        val dHash = ImageHasher.computeDHash(bitmap)
                        val existingHashes = repository.getAllDHashes()
                        val nearDuplicate = existingHashes.any {
                            ImageHasher.hammingDistance(it.dHash, dHash) < DHASH_HAMMING_THRESHOLD
                        }
                        if (nearDuplicate) {
                            repository.recordSourceFile(
                                SourceFileEntity(
                                    uri = uriStr,
                                    displayName = displayName,
                                    sha256 = sha,
                                    dHash = dHash,
                                    mimeType = mimeType,
                                    status = "SKIPPED_DUP_DHASH",
                                    skipReason = "Look-alike photo (dHash < $DHASH_HAMMING_THRESHOLD)",
                                )
                            )
                            skippedDup++
                            continue
                        }

                        // Step 4: ML Kit on-device OCR + medical keyword filter
                        updateProgress(idx + 1, uris.size, "4/7 On-device OCR & filter…", indexed, skippedDup, skippedNonMed, handwritten, lastReader, lastMs, startTime)
                        val ocrResult = runMlKitOcr(bitmap)
                        val (isMedical, _) = LiteDocumentParser.isMedicalDocument(ocrResult.text)
                        val looksHandwritten = ocrResult.confidence in 0.01f..0.48f && ocrResult.text.length < 180

                        if (!isMedical && !looksHandwritten) {
                            repository.recordSourceFile(
                                SourceFileEntity(
                                    uri = uriStr,
                                    displayName = displayName,
                                    sha256 = sha,
                                    dHash = dHash,
                                    mimeType = mimeType,
                                    status = "SKIPPED_NON_MEDICAL",
                                    skipReason = "No medical keywords found",
                                    ocrText = ocrResult.text.take(400),
                                    ocrConfidence = ocrResult.confidence,
                                )
                            )
                            skippedNonMed++
                            continue
                        }

                        val isLowConfidenceHandwritten = LiteDocumentParser.isLikelyHandwritten(ocrResult.text, ocrResult.confidence)

                        // Step 5: Read & file (Gemma 4 E2B -> retry once -> fallback Lite regex; skip auto-read if handwritten)
                        var parsed: ParsedDocument
                        var readerUsed: String
                        var inferMs = 0L
                        var tagsList = mutableListOf<String>()
                        if (sourceTag != "manual") tagsList.add(sourceTag.uppercase(Locale.ROOT))

                        if (isLowConfidenceHandwritten) {
                            updateProgress(idx + 1, uris.size, "5/7 Handwritten — saving photo…", indexed, skippedDup, skippedNonMed, handwritten, lastReader, lastMs, startTime)
                            parsed = ParsedDocument(
                                type = DocumentType.PRESCRIPTION,
                                dateIso = LiteDocumentParser.extractDateIso(ocrResult.text),
                                facility = "Handwritten note",
                            )
                            readerUsed = "HANDWRITTEN_SAVED"
                            tagsList.add("HANDWRITTEN")
                            tagsList.add("LOW_OCR")
                            handwritten++
                        } else {
                            val activeReader = if (allowGemma) {
                                updateProgress(idx + 1, uris.size, "5/7 Loading Gemma 4 E2B…", indexed, skippedDup, skippedNonMed, handwritten, lastReader, lastMs, startTime)
                                engineManager.ensureLoaded(allowGemma = true)
                            } else {
                                ActiveReader.LITE
                            }

                            var gemmaParsed: ParsedDocument? = null
                            if (activeReader != ActiveReader.LITE) {
                                updateProgress(idx + 1, uris.size, "5/7 Reading with ${activeReader.badgeLabel}…", indexed, skippedDup, skippedNonMed, handwritten, activeReader.badgeLabel, lastMs, startTime)
                                tempInferFile = ImageHasher.writeTempJpegForInference(context, bitmap)
                                // Attempt 1 + Retry once if JSON validation fails
                                for (attempt in 1..2) {
                                    val prompt = if (attempt == 1) {
                                        "$EXTRACTION_USER_PROMPT\n\nOCR reference text:\n${ocrResult.text.take(1800)}"
                                    } else {
                                        "Previous reply was invalid JSON. Output ONLY a valid JSON object matching this schema with no markdown:\n$EXTRACTION_USER_PROMPT\n\nOCR:\n${ocrResult.text.take(1500)}"
                                    }
                                    val out = engineManager.generateWithImage(
                                        imageFilePath = tempInferFile.absolutePath,
                                        prompt = prompt,
                                        systemInstruction = EXTRACTION_SYSTEM_PROMPT,
                                    )
                                    if (out != null) {
                                        inferMs += out.second
                                        gemmaParsed = LiteDocumentParser.parseStrictGemmaJson(out.first)
                                        if (gemmaParsed != null) break
                                    } else {
                                        break
                                    }
                                }
                            }

                            if (gemmaParsed != null) {
                                parsed = gemmaParsed
                                readerUsed = if (activeReader == ActiveReader.GEMMA_GPU) "GEMMA_GPU" else "GEMMA_CPU"
                                lastReader = activeReader.badgeLabel
                                lastMs = inferMs
                            } else {
                                updateProgress(idx + 1, uris.size, "5/7 Reading with Lite regex…", indexed, skippedDup, skippedNonMed, handwritten, ActiveReader.LITE.badgeLabel, lastMs, startTime)
                                val liteStart = System.currentTimeMillis()
                                parsed = LiteDocumentParser.parseWithRegex(ocrResult.text)
                                inferMs = System.currentTimeMillis() - liteStart
                                readerUsed = "LITE_REGEX"
                                lastReader = ActiveReader.LITE.badgeLabel
                                lastMs = inferMs
                            }
                        }

                        // Step 6: Report-level duplicate key
                        updateProgress(idx + 1, uris.size, "6/7 Checking report duplicate…", indexed, skippedDup, skippedNonMed, handwritten, lastReader, lastMs, startTime)
                        val matchedPersonId = repository.matchPersonId(parsed.patientName)
                        val rawDedupeKey = LiteDocumentParser.buildDedupeKey(matchedPersonId, parsed)
                        val finalDedupeKey = if (isLowConfidenceHandwritten || (parsed.tests.isEmpty() && parsed.medicines.isEmpty() && parsed.totalAmount == null)) {
                            "$rawDedupeKey|sha:${sha.take(12)}"
                        } else {
                            rawDedupeKey
                        }

                        if (repository.findDocumentByDedupeKey(finalDedupeKey) != null) {
                            repository.recordSourceFile(
                                SourceFileEntity(
                                    uri = uriStr,
                                    displayName = displayName,
                                    sha256 = sha,
                                    dHash = dHash,
                                    mimeType = mimeType,
                                    status = "SKIPPED_DUP_REPORT",
                                    skipReason = "Duplicate report values",
                                    ocrText = ocrResult.text,
                                    ocrConfidence = ocrResult.confidence,
                                )
                            )
                            skippedDup++
                            continue
                        }

                        // Step 7: Persist to SQLite tables
                        updateProgress(idx + 1, uris.size, "7/7 Saving to vault…", indexed, skippedDup, skippedNonMed, handwritten, lastReader, lastMs, startTime)
                        val sourceId = repository.recordSourceFile(
                            SourceFileEntity(
                                uri = uriStr,
                                displayName = displayName,
                                sha256 = sha,
                                dHash = dHash,
                                mimeType = mimeType,
                                status = "INDEXED",
                                ocrText = ocrResult.text,
                                ocrConfidence = ocrResult.confidence,
                            )
                        )
                        if (sourceId <= 0L) continue

                        val dateEpoch = LiteDocumentParser.parseDateToEpoch(parsed.dateIso)
                        val measurements = parsed.tests.map { test ->
                            val isBp = test.name == "BP" && test.value.contains("/")
                            val primaryNum: Double?
                            val secondaryNum: Double?
                            if (isBp) {
                                val parts = test.value.split("/")
                                primaryNum = parts.getOrNull(0)?.trim()?.toDoubleOrNull()
                                secondaryNum = parts.getOrNull(1)?.trim()?.toDoubleOrNull()
                            } else {
                                primaryNum = test.value.replace(",", "").toDoubleOrNull()
                                secondaryNum = null
                            }

                            val flag = when {
                                isBp && primaryNum != null && secondaryNum != null -> when {
                                    primaryNum < 90 || secondaryNum < 60 -> "LOW"
                                    primaryNum >= 140 || secondaryNum >= 90 -> "HIGH"
                                    else -> "NORMAL"
                                }
                                primaryNum != null && test.refLow != null && primaryNum < test.refLow -> "LOW"
                                primaryNum != null && test.refHigh != null && primaryNum > test.refHigh -> "HIGH"
                                primaryNum != null && (test.refLow != null || test.refHigh != null) -> "NORMAL"
                                else -> ""
                            }

                            MeasurementEntity(
                                documentId = 0L,
                                personId = matchedPersonId,
                                canonicalName = LiteDocumentParser.canonicalizeTestName(test.name),
                                namePrinted = test.name,
                                valueNumeric = primaryNum,
                                valueSecondary = secondaryNum,
                                valueDisplay = test.value,
                                unit = test.unit,
                                refLow = test.refLow,
                                refHigh = test.refHigh,
                                flag = flag,
                                dateIso = parsed.dateIso,
                                dateEpoch = dateEpoch,
                            )
                        }

                        val medicines = parsed.medicines.map { med ->
                            MedicineEntity(
                                documentId = 0L,
                                personId = matchedPersonId,
                                name = med.name,
                                dose = med.dose,
                                frequency = med.frequency,
                                dateIso = parsed.dateIso,
                                dateEpoch = dateEpoch,
                            )
                        }

                        val bill = parsed.totalAmount?.let { amount ->
                            BillEntity(
                                documentId = 0L,
                                personId = matchedPersonId,
                                facility = parsed.facility,
                                totalAmount = amount,
                                currency = parsed.currency,
                                category = parsed.billCategory,
                                dateIso = parsed.dateIso,
                                dateEpoch = dateEpoch,
                            )
                        }

                        val summary = buildSummaryLine(parsed, isLowConfidenceHandwritten)
                        repository.saveParsedDocument(
                            sourceFileId = sourceId,
                            personId = matchedPersonId,
                            parsed = parsed,
                            ocrText = ocrResult.text,
                            readerUsed = readerUsed,
                            inferenceMs = inferMs,
                            isHandwritten = isLowConfidenceHandwritten,
                            tags = tagsList.joinToString(","),
                            dedupeKey = finalDedupeKey,
                            summaryLine = summary,
                            dateEpoch = dateEpoch,
                            measurements = measurements,
                            medicines = medicines,
                            bill = bill,
                        )
                        indexed++
                    } finally {
                        tempInferFile?.let { runCatching { it.delete() } }
                        bitmap.recycle()
                    }
                }

                val elapsedMin = maxOf((System.currentTimeMillis() - startTime) / 60_000f, 0.016f)
                val docsPerMin = if (indexed > 0) indexed / elapsedMin else 0f
                val banner = buildString {
                    append("Added $indexed")
                    if (handwritten > 0) append(" ($handwritten handwritten)")
                    if (skippedDup > 0) append(" • $skippedDup duplicate")
                    if (skippedNonMed > 0) append(" • $skippedNonMed non-medical")
                }

                val finalState = IngestProgress(
                    isRunning = false,
                    currentIndex = uris.size,
                    totalCount = uris.size,
                    stepLabel = banner,
                    indexedCount = indexed,
                    skippedDuplicateCount = skippedDup,
                    skippedNonMedicalCount = skippedNonMed,
                    handwrittenCount = handwritten,
                    lastReaderUsed = lastReader,
                    lastModelMs = lastMs,
                    docsPerMinute = docsPerMin,
                    completedBanner = banner,
                )
                _progress.value = finalState
                finalState
            }
        }

    fun clearBanner() {
        _progress.value = _progress.value.copy(completedBanner = null)
    }

    private fun updateProgress(
        current: Int,
        total: Int,
        step: String,
        indexed: Int,
        dup: Int,
        nonMed: Int,
        handwritten: Int,
        reader: String,
        ms: Long,
        startTimeMs: Long,
    ) {
        val elapsedMin = maxOf((System.currentTimeMillis() - startTimeMs) / 60_000f, 0.016f)
        _progress.value = IngestProgress(
            isRunning = true,
            currentIndex = current,
            totalCount = total,
            stepLabel = step,
            indexedCount = indexed,
            skippedDuplicateCount = dup,
            skippedNonMedicalCount = nonMed,
            handwrittenCount = handwritten,
            lastReaderUsed = reader,
            lastModelMs = ms,
            docsPerMinute = if (indexed > 0) indexed / elapsedMin else 0f,
        )
    }

    private fun buildSummaryLine(parsed: ParsedDocument, isHandwritten: Boolean): String {
        if (isHandwritten) return "Handwritten photo saved (low OCR confidence)"
        val parts = mutableListOf<String>()
        parsed.tests.take(2).forEach {
            val u = if (it.unit.isNotBlank()) " ${it.unit}" else ""
            parts.add("${it.name} ${it.value}$u")
        }
        if (parts.isEmpty() && parsed.medicines.isNotEmpty()) {
            parts.add("${parsed.medicines.size} medicine" + if (parsed.medicines.size == 1) "" else "s")
            parsed.medicines.firstOrNull()?.let { parts.add(it.name) }
        }
        parsed.totalAmount?.let {
            val formatted = if (it % 1.0 == 0.0) "₹${it.toLong()}" else "₹${"%.2f".format(Locale.US, it)}"
            parts.add(formatted)
        }
        return if (parts.isNotEmpty()) parts.joinToString(" • ") else parsed.type.label
    }

    private data class OcrOutput(val text: String, val confidence: Float)

    private suspend fun runMlKitOcr(bitmap: android.graphics.Bitmap): OcrOutput =
        suspendCancellableCoroutine { cont ->
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    val confidences = mutableListOf<Float>()
                    for (block in result.textBlocks) {
                        for (line in block.lines) {
                            line.confidence.takeIf { it > 0f }?.let { confidences.add(it) }
                        }
                    }
                    val avgConf = if (confidences.isNotEmpty()) {
                        confidences.average().toFloat()
                    } else if (result.text.isNotBlank()) {
                        0.72f
                    } else {
                        0f
                    }
                    cont.resume(OcrOutput(result.text, avgConf))
                }
                .addOnFailureListener {
                    cont.resume(OcrOutput("", 0f))
                }
        }
}
