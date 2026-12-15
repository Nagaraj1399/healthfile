package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HealthDao {

    // ---------- Person ----------
    @Query("SELECT * FROM person ORDER BY created_at ASC")
    fun observePersons(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM person ORDER BY created_at ASC")
    suspend fun getAllPersons(): List<PersonEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPerson(person: PersonEntity): Long

    @Update
    suspend fun updatePerson(person: PersonEntity)

    @Delete
    suspend fun deletePerson(person: PersonEntity)

    // ---------- Source File ----------
    @Query("SELECT * FROM source_file WHERE uri = :uri LIMIT 1")
    suspend fun findSourceByUri(uri: String): SourceFileEntity?

    @Query("SELECT * FROM source_file WHERE sha256 = :sha256 LIMIT 1")
    suspend fun findSourceBySha256(sha256: String): SourceFileEntity?

    @Query("SELECT id, d_hash FROM source_file WHERE d_hash != 0")
    suspend fun getAllDHashes(): List<DHashProjection>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSourceFile(sourceFile: SourceFileEntity): Long

    @Query("SELECT COUNT(*) FROM source_file")
    fun observeSourceFileCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM source_file WHERE status = 'SKIPPED_NON_MEDICAL'")
    fun observeSkippedNonMedicalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM source_file WHERE status LIKE 'SKIPPED_DUP%'")
    fun observeSkippedDuplicateCount(): Flow<Int>

    @Query("DELETE FROM source_file WHERE status LIKE 'SKIPPED%' OR status = 'ERROR'")
    suspend fun clearSkippedSourceFiles()

    @Query("DELETE FROM source_file")
    suspend fun clearAllSourceFiles()

    @Query("DELETE FROM source_file WHERE uri LIKE 'demo://%'")
    suspend fun clearDemoSourceFiles()

    @Query("DELETE FROM person WHERE name IN ('Me', 'Lakshmi R', 'Ravi K') AND id NOT IN (SELECT DISTINCT person_id FROM document WHERE person_id IS NOT NULL)")
    suspend fun clearUnusedDemoPersons()

    // ---------- Document ----------
    @Transaction
    @Query("SELECT * FROM document ORDER BY CASE WHEN date_epoch > 0 THEN date_epoch ELSE created_at END DESC, created_at DESC")
    fun observeAllDocuments(): Flow<List<DocumentWithDetails>>

    @Transaction
    @Query("SELECT * FROM document WHERE person_id = :personId ORDER BY CASE WHEN date_epoch > 0 THEN date_epoch ELSE created_at END DESC, created_at DESC")
    fun observeDocumentsForPerson(personId: Long): Flow<List<DocumentWithDetails>>

    @Transaction
    @Query("SELECT * FROM document WHERE id = :documentId LIMIT 1")
    fun observeDocumentById(documentId: Long): Flow<DocumentWithDetails?>

    @Transaction
    @Query("SELECT * FROM document WHERE id = :documentId LIMIT 1")
    suspend fun getDocumentById(documentId: Long): DocumentWithDetails?

    @Transaction
    @Query("SELECT * FROM document ORDER BY CASE WHEN date_epoch > 0 THEN date_epoch ELSE created_at END DESC, created_at DESC")
    suspend fun getAllDocuments(): List<DocumentWithDetails>

    @Query("SELECT id FROM document WHERE dedupe_key = :dedupeKey LIMIT 1")
    suspend fun findDocumentByDedupeKey(dedupeKey: String): Long?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDocument(document: DocumentEntity): Long

    @Query("UPDATE document SET person_id = :personId WHERE id = :documentId")
    suspend fun updateDocumentPerson(documentId: Long, personId: Long?)

    @Query("UPDATE measurement SET person_id = :personId WHERE document_id = :documentId")
    suspend fun updateMeasurementPerson(documentId: Long, personId: Long?)

    @Query("UPDATE medicine SET person_id = :personId WHERE document_id = :documentId")
    suspend fun updateMedicinePerson(documentId: Long, personId: Long?)

    @Query("UPDATE bill SET person_id = :personId WHERE document_id = :documentId")
    suspend fun updateBillPerson(documentId: Long, personId: Long?)

    @Query("DELETE FROM document WHERE id = :documentId")
    suspend fun deleteDocumentById(documentId: Long)

    @Query("DELETE FROM document")
    suspend fun clearAllDocuments()

    @Query("SELECT COUNT(*) FROM document")
    fun observeDocumentCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM document WHERE tags LIKE '%DEMO_DATA%'")
    fun observeDemoDocumentCount(): Flow<Int>

    // ---------- Measurements ----------
    @Insert
    suspend fun insertMeasurements(items: List<MeasurementEntity>)

    @Query("SELECT * FROM measurement ORDER BY date_epoch DESC, id DESC")
    suspend fun getAllMeasurements(): List<MeasurementEntity>

    @Query("SELECT * FROM measurement WHERE (:personId IS NULL OR person_id = :personId) ORDER BY date_epoch DESC, id DESC")
    suspend fun getMeasurementsForPerson(personId: Long?): List<MeasurementEntity>

    @Query("SELECT * FROM measurement WHERE person_id = :personId ORDER BY date_epoch ASC, id ASC")
    fun observeMeasurementsForPerson(personId: Long): Flow<List<MeasurementEntity>>

    // ---------- Medicines ----------
    @Insert
    suspend fun insertMedicines(items: List<MedicineEntity>)

    @Query("SELECT * FROM medicine WHERE (:personId IS NULL OR person_id = :personId) ORDER BY date_epoch DESC, id DESC")
    suspend fun getMedicinesForPerson(personId: Long?): List<MedicineEntity>

    // ---------- Bills ----------
    @Insert
    suspend fun insertBills(items: List<BillEntity>)

    @Query("SELECT * FROM bill WHERE (:personId IS NULL OR person_id = :personId) ORDER BY date_epoch DESC, id DESC")
    suspend fun getBillsForPerson(personId: Long?): List<BillEntity>

    // ---------- Full-text search ----------
    @Transaction
    @Query(
        """
        SELECT * FROM document
        WHERE (:personId IS NULL OR person_id = :personId)
          AND (
            LOWER(ocr_text) LIKE '%' || LOWER(:query) || '%'
            OR LOWER(facility) LIKE '%' || LOWER(:query) || '%'
            OR LOWER(doctor) LIKE '%' || LOWER(:query) || '%'
            OR LOWER(summary_line) LIKE '%' || LOWER(:query) || '%'
            OR LOWER(patient_name_printed) LIKE '%' || LOWER(:query) || '%'
            OR LOWER(tags) LIKE '%' || LOWER(:query) || '%'
          )
        ORDER BY CASE WHEN date_epoch > 0 THEN date_epoch ELSE created_at END DESC
        LIMIT :limit
        """
    )
    suspend fun searchDocuments(query: String, personId: Long?, limit: Int = 10): List<DocumentWithDetails>
}

data class DHashProjection(
    val id: Long,
    @androidx.room.ColumnInfo(name = "d_hash") val dHash: Long,
)
