package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.Locale

class HealthRepository(private val dao: HealthDao) {

    val persons: Flow<List<PersonEntity>> = dao.observePersons()

    val allDocuments: Flow<List<DocumentWithDetails>> = dao.observeAllDocuments()

    val storageStats: Flow<StorageStats> = combine(
        dao.observeSourceFileCount(),
        dao.observeDocumentCount(),
        dao.observeSkippedNonMedicalCount(),
        dao.observeSkippedDuplicateCount(),
    ) { sources, docs, nonMed, dups ->
        StorageStats(
            totalSourceFiles = sources,
            indexedDocuments = docs,
            skippedNonMedical = nonMed,
            skippedDuplicates = dups,
        )
    }

    val demoDocumentCount: Flow<Int> = dao.observeDemoDocumentCount()

    fun observeDocumentById(id: Long): Flow<DocumentWithDetails?> = dao.observeDocumentById(id)

    fun observeMeasurementsForPerson(personId: Long): Flow<List<MeasurementEntity>> =
        dao.observeMeasurementsForPerson(personId)

    suspend fun getAllPersons(): List<PersonEntity> = dao.getAllPersons()

    suspend fun addPerson(name: String, relation: String, aliases: String): Long {
        return dao.insertPerson(
            PersonEntity(
                name = name.trim(),
                relation = relation.trim().lowercase(Locale.ROOT),
                aliases = aliases.trim(),
            )
        )
    }

    suspend fun deletePerson(person: PersonEntity) = dao.deletePerson(person)

    suspend fun reassignDocumentPerson(documentId: Long, personId: Long?) {
        dao.updateDocumentPerson(documentId, personId)
        dao.updateMeasurementPerson(documentId, personId)
        dao.updateMedicinePerson(documentId, personId)
        dao.updateBillPerson(documentId, personId)
    }

    suspend fun deleteDocument(documentId: Long) = dao.deleteDocumentById(documentId)

    suspend fun clearSkippedLogs() = dao.clearSkippedSourceFiles()

    suspend fun clearAllRecords() {
        dao.clearAllDocuments()
        dao.clearAllSourceFiles()
    }

    suspend fun clearDemoData() {
        dao.clearDemoSourceFiles()
        dao.clearUnusedDemoPersons()
    }

    // Pipeline helpers
    suspend fun findSourceByUri(uri: String): SourceFileEntity? = dao.findSourceByUri(uri)

    suspend fun findSourceBySha256(sha256: String): SourceFileEntity? = dao.findSourceBySha256(sha256)

    suspend fun getAllDHashes(): List<DHashProjection> = dao.getAllDHashes()

    suspend fun recordSourceFile(sourceFile: SourceFileEntity): Long = dao.insertSourceFile(sourceFile)

    suspend fun findDocumentByDedupeKey(dedupeKey: String): Long? = dao.findDocumentByDedupeKey(dedupeKey)

    suspend fun saveParsedDocument(
        sourceFileId: Long,
        personId: Long?,
        parsed: ParsedDocument,
        ocrText: String,
        readerUsed: String,
        inferenceMs: Long,
        isHandwritten: Boolean,
        tags: String,
        dedupeKey: String,
        summaryLine: String,
        dateEpoch: Long,
        measurements: List<MeasurementEntity>,
        medicines: List<MedicineEntity>,
        bill: BillEntity?,
    ): Long {
        val docId = dao.insertDocument(
            DocumentEntity(
                sourceFileId = sourceFileId,
                personId = personId,
                type = parsed.type.name,
                patientNamePrinted = parsed.patientName,
                dateIso = parsed.dateIso,
                dateEpoch = dateEpoch,
                facility = parsed.facility,
                doctor = parsed.doctor,
                summaryLine = summaryLine,
                tags = tags,
                dedupeKey = dedupeKey,
                readerUsed = readerUsed,
                inferenceMs = inferenceMs,
                isHandwritten = isHandwritten,
                ocrText = ocrText,
            )
        )
        if (measurements.isNotEmpty()) {
            dao.insertMeasurements(measurements.map { it.copy(documentId = docId, personId = personId) })
        }
        if (medicines.isNotEmpty()) {
            dao.insertMedicines(medicines.map { it.copy(documentId = docId, personId = personId) })
        }
        if (bill != null) {
            dao.insertBills(listOf(bill.copy(documentId = docId, personId = personId)))
        }
        return docId
    }

    // Tool queries
    suspend fun getAllDocuments(): List<DocumentWithDetails> = dao.getAllDocuments()
    suspend fun getDocumentById(id: Long): DocumentWithDetails? = dao.getDocumentById(id)
    suspend fun getMeasurements(personId: Long?): List<MeasurementEntity> = dao.getMeasurementsForPerson(personId)
    suspend fun getMedicines(personId: Long?): List<MedicineEntity> = dao.getMedicinesForPerson(personId)
    suspend fun getBills(personId: Long?): List<BillEntity> = dao.getBillsForPerson(personId)
    suspend fun searchDocuments(query: String, personId: Long?, limit: Int = 8): List<DocumentWithDetails> =
        dao.searchDocuments(query, personId, limit)

    /** Matches a printed patient name against registered family members / aliases. */
    suspend fun matchPersonId(printedName: String): Long? {
        if (printedName.isBlank()) return null
        val target = printedName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9 ]"), " ").trim()
        if (target.length < 2) return null
        val persons = dao.getAllPersons()
        return persons.firstOrNull { person ->
            val names = buildList {
                add(person.name)
                if (person.aliases.isNotBlank()) {
                    addAll(person.aliases.split(","))
                }
            }.map { it.trim().lowercase(Locale.ROOT) }.filter { it.length >= 2 }

            names.any { candidate ->
                target.contains(candidate) || candidate.contains(target)
            }
        }?.id
    }
}
