package com.example.data

import com.example.ingest.LiteDocumentParser

/**
 * Inserts clearly labelled DEMO DATA records through the exact same Room tables
 * (person, source_file, document, measurement, medicine, bill) so Ask tools,
 * AnswerChecker, Person Trends sparklines, and Detail screens work identically.
 */
object DemoDataSeeder {

    const val DEMO_TAG = "DEMO_DATA"
    private const val DEMO_READER = "DEMO_DATA"

    suspend fun loadDemoFamilyRecords(repository: HealthRepository): Int {
        // Ensure clean idempotent reload
        repository.clearDemoData()

        val existingPersons = repository.getAllPersons()
        suspend fun ensurePerson(name: String, relation: String, aliases: String): Long {
            val found = existingPersons.firstOrNull { it.name.equals(name, ignoreCase = true) }
            return found?.id ?: repository.addPerson(name, relation, aliases)
        }

        ensurePerson("Me", "self", "me,my,myself")
        val lakshmiId = ensurePerson("Lakshmi R", "mother", "Amma,Mom")
        val raviId = ensurePerson("Ravi K", "father", "Appa,Dad")

        var inserted = 0

        // Helper to insert a single demo document
        suspend fun insertDemo(
            uriSuffix: String,
            displayName: String,
            personId: Long,
            parsed: ParsedDocument,
            ocrText: String,
            summaryLine: String,
            measurements: List<MeasurementEntity> = emptyList(),
            medicines: List<MedicineEntity> = emptyList(),
            bill: BillEntity? = null,
        ) {
            val uri = "demo://healthfile/$uriSuffix"
            if (repository.findSourceByUri(uri) != null) return
            val sourceId = repository.recordSourceFile(
                SourceFileEntity(
                    uri = uri,
                    displayName = displayName,
                    sha256 = "demo_sha_$uriSuffix",
                    dHash = 0L,
                    mimeType = "application/pdf",
                    status = "INDEXED",
                    ocrText = ocrText,
                    ocrConfidence = 0.99f,
                )
            )
            if (sourceId <= 0L) return
            val epoch = LiteDocumentParser.parseDateToEpoch(parsed.dateIso)
            val dedupeKey = "demo_key|$uriSuffix"
            if (repository.findDocumentByDedupeKey(dedupeKey) != null) return

            repository.saveParsedDocument(
                sourceFileId = sourceId,
                personId = personId,
                parsed = parsed,
                ocrText = ocrText,
                readerUsed = DEMO_READER,
                inferenceMs = 420L,
                isHandwritten = false,
                tags = DEMO_TAG,
                dedupeKey = dedupeKey,
                summaryLine = summaryLine,
                dateEpoch = epoch,
                measurements = measurements.map { it.copy(dateIso = parsed.dateIso, dateEpoch = epoch) },
                medicines = medicines.map { it.copy(dateIso = parsed.dateIso, dateEpoch = epoch) },
                bill = bill?.copy(dateIso = parsed.dateIso, dateEpoch = epoch),
            )
            inserted++
        }

        // 1. Lakshmi R — 12 Jan 2026 Lab Report
        insertDemo(
            uriSuffix = "lakshmi_lab_2026_01_12",
            displayName = "[DEMO] Sri Meenakshi Diagnostics — 12 Jan 2026",
            personId = lakshmiId,
            parsed = ParsedDocument(
                type = DocumentType.LAB_REPORT,
                patientName = "Lakshmi R",
                dateIso = "2026-01-12",
                doctor = "Dr. Kavitha Sundaram",
                facility = "Sri Meenakshi Diagnostics",
            ),
            ocrText = "[DEMO DATA — FAKE SAMPLE]\nSri Meenakshi Diagnostics\nPatient: Lakshmi R\nDate: 12/01/2026\nHbA1c: 7.8 % (Ref: 4.0 - 5.6)\nFasting Blood Sugar: 142 mg/dL (Ref: 70 - 100)",
            summaryLine = "HbA1c 7.8 % • Fasting Sugar 142 mg/dL",
            measurements = listOf(
                MeasurementEntity(
                    documentId = 0L, canonicalName = "HbA1c", namePrinted = "HbA1c",
                    valueNumeric = 7.8, valueDisplay = "7.8", unit = "%",
                    refLow = 4.0, refHigh = 5.6, flag = "HIGH",
                ),
                MeasurementEntity(
                    documentId = 0L, canonicalName = "Fasting Sugar", namePrinted = "Fasting Sugar",
                    valueNumeric = 142.0, valueDisplay = "142", unit = "mg/dL",
                    refLow = 70.0, refHigh = 100.0, flag = "HIGH",
                ),
            ),
        )

        // 2. Lakshmi R — 14 Feb 2026 Lab Report
        insertDemo(
            uriSuffix = "lakshmi_lab_2026_02_14",
            displayName = "[DEMO] Sri Meenakshi Diagnostics — 14 Feb 2026",
            personId = lakshmiId,
            parsed = ParsedDocument(
                type = DocumentType.LAB_REPORT,
                patientName = "Lakshmi R",
                dateIso = "2026-02-14",
                doctor = "Dr. Kavitha Sundaram",
                facility = "Sri Meenakshi Diagnostics",
            ),
            ocrText = "[DEMO DATA — FAKE SAMPLE]\nSri Meenakshi Diagnostics\nPatient: Lakshmi R\nDate: 14/02/2026\nFasting Blood Sugar: 128 mg/dL (Ref: 70 - 100)\nPP Blood Sugar: 176 mg/dL (Ref: 70 - 140)",
            summaryLine = "Fasting Sugar 128 mg/dL • PP Sugar 176 mg/dL",
            measurements = listOf(
                MeasurementEntity(
                    documentId = 0L, canonicalName = "Fasting Sugar", namePrinted = "Fasting Sugar",
                    valueNumeric = 128.0, valueDisplay = "128", unit = "mg/dL",
                    refLow = 70.0, refHigh = 100.0, flag = "HIGH",
                ),
                MeasurementEntity(
                    documentId = 0L, canonicalName = "PP Sugar", namePrinted = "PP Sugar",
                    valueNumeric = 176.0, valueDisplay = "176", unit = "mg/dL",
                    refLow = 70.0, refHigh = 140.0, flag = "HIGH",
                ),
            ),
        )

        // 3. Lakshmi R — 16 Mar 2026 Lab Report
        insertDemo(
            uriSuffix = "lakshmi_lab_2026_03_16",
            displayName = "[DEMO] Sri Meenakshi Diagnostics — 16 Mar 2026",
            personId = lakshmiId,
            parsed = ParsedDocument(
                type = DocumentType.LAB_REPORT,
                patientName = "Lakshmi R",
                dateIso = "2026-03-16",
                doctor = "Dr. Kavitha Sundaram",
                facility = "Sri Meenakshi Diagnostics",
            ),
            ocrText = "[DEMO DATA — FAKE SAMPLE]\nSri Meenakshi Diagnostics\nPatient: Lakshmi R\nDate: 16/03/2026\nHbA1c: 7.1 % (Ref: 4.0 - 5.6)\nFasting Blood Sugar: 118 mg/dL (Ref: 70 - 100)",
            summaryLine = "HbA1c 7.1 % • Fasting Sugar 118 mg/dL",
            measurements = listOf(
                MeasurementEntity(
                    documentId = 0L, canonicalName = "HbA1c", namePrinted = "HbA1c",
                    valueNumeric = 7.1, valueDisplay = "7.1", unit = "%",
                    refLow = 4.0, refHigh = 5.6, flag = "HIGH",
                ),
                MeasurementEntity(
                    documentId = 0L, canonicalName = "Fasting Sugar", namePrinted = "Fasting Sugar",
                    valueNumeric = 118.0, valueDisplay = "118", unit = "mg/dL",
                    refLow = 70.0, refHigh = 100.0, flag = "HIGH",
                ),
            ),
        )

        // 4. Ravi K — 5 Mar 2026 Clinic Visit & Prescription
        insertDemo(
            uriSuffix = "ravi_clinic_2026_03_05",
            displayName = "[DEMO] Anna Nagar Family Clinic — 05 Mar 2026",
            personId = raviId,
            parsed = ParsedDocument(
                type = DocumentType.PRESCRIPTION,
                patientName = "Ravi K",
                dateIso = "2026-03-05",
                doctor = "Dr. S. Balakrishnan",
                facility = "Anna Nagar Family Clinic",
            ),
            ocrText = "[DEMO DATA — FAKE SAMPLE]\nAnna Nagar Family Clinic\nPatient: Ravi K\nDate: 05/03/2026\nBP: 98/62 mmHg\nTab Telmisartan 40 mg 1-0-0\nTab Metformin 500 mg 1-0-1\nTab Atorvastatin 10 mg 0-0-1",
            summaryLine = "BP 98/62 mmHg • 3 medicines",
            measurements = listOf(
                MeasurementEntity(
                    documentId = 0L, canonicalName = "BP", namePrinted = "BP",
                    valueNumeric = 98.0, valueSecondary = 62.0, valueDisplay = "98/62", unit = "mmHg",
                    refLow = 100.0, refHigh = 130.0, flag = "LOW",
                ),
            ),
            medicines = listOf(
                MedicineEntity(documentId = 0L, name = "Tab Telmisartan", dose = "40 mg", frequency = "1-0-0"),
                MedicineEntity(documentId = 0L, name = "Tab Metformin", dose = "500 mg", frequency = "1-0-1"),
                MedicineEntity(documentId = 0L, name = "Tab Atorvastatin", dose = "10 mg", frequency = "0-0-1"),
            ),
        )

        // 5. Pharmacy Bill — 18 Mar 2026 Rs 1,240
        insertDemo(
            uriSuffix = "apollo_pharmacy_bill_2026_03_18",
            displayName = "[DEMO] Apollo Care Pharmacy — 18 Mar 2026",
            personId = raviId,
            parsed = ParsedDocument(
                type = DocumentType.BILL,
                patientName = "Ravi K",
                dateIso = "2026-03-18",
                facility = "Apollo Care Pharmacy",
                totalAmount = 1240.0,
                billCategory = "MEDICINES",
            ),
            ocrText = "[DEMO DATA — FAKE SAMPLE]\nApollo Care Pharmacy\nPatient: Ravi K\nDate: 18/03/2026\nGST Pharmacy Invoice\nGrand Total: Rs 1,240",
            summaryLine = "Medicines bill • ₹1,240",
            bill = BillEntity(
                documentId = 0L, facility = "Apollo Care Pharmacy",
                totalAmount = 1240.0, currency = "INR", category = "MEDICINES",
            ),
        )

        // 6. Hospital Bill — 22 Mar 2026 Rs 15,530
        insertDemo(
            uriSuffix = "vadamalayan_bill_2026_03_22",
            displayName = "[DEMO] Vadamalayan Hospitals — 22 Mar 2026",
            personId = lakshmiId,
            parsed = ParsedDocument(
                type = DocumentType.DISCHARGE,
                patientName = "Lakshmi R",
                dateIso = "2026-03-22",
                doctor = "Dr. Aravind Natarajan",
                facility = "Vadamalayan Hospitals",
                totalAmount = 15530.0,
                billCategory = "HOSPITAL",
            ),
            ocrText = "[DEMO DATA — FAKE SAMPLE]\nVadamalayan Hospitals\nPatient: Lakshmi R\nDate: 22/03/2026\nHospital Bill & Discharge Summary\nGrand Total: Rs 15,530",
            summaryLine = "Hospital bill • ₹15,530",
            bill = BillEntity(
                documentId = 0L, facility = "Vadamalayan Hospitals",
                totalAmount = 15530.0, currency = "INR", category = "HOSPITAL",
            ),
        )

        return inserted
    }
}
