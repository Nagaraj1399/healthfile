package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class DocumentType(val label: String) {
    LAB_REPORT("Lab Report"),
    PRESCRIPTION("Prescription"),
    BILL("Bill"),
    DISCHARGE("Discharge"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String?): DocumentType {
            return when (raw?.trim()?.uppercase()) {
                "LAB_REPORT", "LAB", "REPORT" -> LAB_REPORT
                "PRESCRIPTION", "RX" -> PRESCRIPTION
                "BILL", "INVOICE", "RECEIPT" -> BILL
                "DISCHARGE", "DISCHARGE_SUMMARY" -> DISCHARGE
                else -> OTHER
            }
        }
    }
}

@Entity(
    tableName = "person",
    indices = [Index(value = ["name"], unique = false)],
)
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val relation: String, // self, mother, father, spouse, child, other
    val aliases: String = "", // comma-separated e.g. "Amma,Mom"
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "source_file",
    indices = [
        Index(value = ["uri"], unique = true),
        Index(value = ["sha256"]),
        Index(value = ["d_hash"]),
    ],
)
data class SourceFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uri: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    val sha256: String,
    @ColumnInfo(name = "d_hash") val dHash: Long,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    val status: String, // INDEXED, SKIPPED_NON_MEDICAL, SKIPPED_DUP_SHA, SKIPPED_DUP_DHASH, SKIPPED_DUP_REPORT, ERROR
    @ColumnInfo(name = "skip_reason") val skipReason: String = "",
    @ColumnInfo(name = "ocr_text") val ocrText: String = "",
    @ColumnInfo(name = "ocr_confidence") val ocrConfidence: Float = 0f,
    @ColumnInfo(name = "scanned_at") val scannedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "document",
    foreignKeys = [
        ForeignKey(
            entity = SourceFileEntity::class,
            parentColumns = ["id"],
            childColumns = ["source_file_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["source_file_id"]),
        Index(value = ["person_id"]),
        Index(value = ["dedupe_key"], unique = true),
        Index(value = ["date_epoch"]),
    ],
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "source_file_id") val sourceFileId: Long,
    @ColumnInfo(name = "person_id") val personId: Long? = null,
    val type: String, // LAB_REPORT, PRESCRIPTION, BILL, DISCHARGE, OTHER
    @ColumnInfo(name = "patient_name_printed") val patientNamePrinted: String = "",
    @ColumnInfo(name = "date_iso") val dateIso: String = "", // yyyy-MM-dd
    @ColumnInfo(name = "date_epoch") val dateEpoch: Long = 0L,
    val facility: String = "",
    val doctor: String = "",
    @ColumnInfo(name = "summary_line") val summaryLine: String = "",
    val tags: String = "", // comma-separated e.g. "HANDWRITTEN,LOW_OCR"
    @ColumnInfo(name = "dedupe_key") val dedupeKey: String,
    @ColumnInfo(name = "reader_used") val readerUsed: String, // GEMMA_GPU, GEMMA_CPU, LITE_REGEX, HANDWRITTEN_SAVED
    @ColumnInfo(name = "inference_ms") val inferenceMs: Long = 0L,
    @ColumnInfo(name = "is_handwritten") val isHandwritten: Boolean = false,
    @ColumnInfo(name = "ocr_text") val ocrText: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "measurement",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["document_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["document_id"]),
        Index(value = ["person_id"]),
        Index(value = ["canonical_name"]),
        Index(value = ["date_epoch"]),
    ],
)
data class MeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "document_id") val documentId: Long,
    @ColumnInfo(name = "person_id") val personId: Long? = null,
    @ColumnInfo(name = "canonical_name") val canonicalName: String,
    @ColumnInfo(name = "name_printed") val namePrinted: String,
    @ColumnInfo(name = "value_numeric") val valueNumeric: Double? = null,
    @ColumnInfo(name = "value_secondary") val valueSecondary: Double? = null, // diastolic for BP
    @ColumnInfo(name = "value_display") val valueDisplay: String,
    val unit: String = "",
    @ColumnInfo(name = "ref_low") val refLow: Double? = null,
    @ColumnInfo(name = "ref_high") val refHigh: Double? = null,
    val flag: String = "", // LOW, HIGH, NORMAL, ""
    @ColumnInfo(name = "date_iso") val dateIso: String = "",
    @ColumnInfo(name = "date_epoch") val dateEpoch: Long = 0L,
)

@Entity(
    tableName = "medicine",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["document_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["document_id"]),
        Index(value = ["person_id"]),
        Index(value = ["date_epoch"]),
    ],
)
data class MedicineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "document_id") val documentId: Long,
    @ColumnInfo(name = "person_id") val personId: Long? = null,
    val name: String,
    val dose: String = "",
    val frequency: String = "",
    @ColumnInfo(name = "date_iso") val dateIso: String = "",
    @ColumnInfo(name = "date_epoch") val dateEpoch: Long = 0L,
)

@Entity(
    tableName = "bill",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["document_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["document_id"]),
        Index(value = ["person_id"]),
        Index(value = ["date_epoch"]),
    ],
)
data class BillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "document_id") val documentId: Long,
    @ColumnInfo(name = "person_id") val personId: Long? = null,
    val facility: String = "",
    @ColumnInfo(name = "total_amount") val totalAmount: Double,
    val currency: String = "INR",
    val category: String = "GENERAL", // MEDICINES, LAB, HOSPITAL, GENERAL
    @ColumnInfo(name = "date_iso") val dateIso: String = "",
    @ColumnInfo(name = "date_epoch") val dateEpoch: Long = 0L,
)

data class DocumentWithDetails(
    @Embedded val document: DocumentEntity,
    @Relation(parentColumn = "source_file_id", entityColumn = "id")
    val sourceFile: SourceFileEntity?,
    @Relation(parentColumn = "person_id", entityColumn = "id")
    val person: PersonEntity?,
    @Relation(parentColumn = "id", entityColumn = "document_id")
    val measurements: List<MeasurementEntity>,
    @Relation(parentColumn = "id", entityColumn = "document_id")
    val medicines: List<MedicineEntity>,
    @Relation(parentColumn = "id", entityColumn = "document_id")
    val bills: List<BillEntity>,
)

data class ParsedTest(
    val name: String,
    val value: String,
    val unit: String = "",
    val refLow: Double? = null,
    val refHigh: Double? = null,
)

data class ParsedMedicine(
    val name: String,
    val dose: String = "",
    val frequency: String = "",
)

data class ParsedDocument(
    val type: DocumentType,
    val patientName: String = "",
    val dateIso: String = "",
    val doctor: String = "",
    val facility: String = "",
    val tests: List<ParsedTest> = emptyList(),
    val medicines: List<ParsedMedicine> = emptyList(),
    val totalAmount: Double? = null,
    val currency: String = "INR",
    val billCategory: String = "GENERAL",
)

data class SourceCardInfo(
    val documentId: Long,
    val type: String,
    val facility: String,
    val dateIso: String,
    val personName: String,
    val uri: String,
    val mimeType: String,
)

data class StorageStats(
    val totalSourceFiles: Int = 0,
    val indexedDocuments: Int = 0,
    val skippedNonMedical: Int = 0,
    val skippedDuplicates: Int = 0,
)
