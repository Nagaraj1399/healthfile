package com.example

import com.example.ask.AnswerChecker
import com.example.data.DocumentType
import com.example.ingest.ImageHasher
import com.example.ingest.LiteDocumentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HealthFileLogicTest {

    @Test
    fun medicalKeywordFilterAcceptsLabAndSkipsVacationPhoto() {
        val lab = """
            Apollo Diagnostics
            Patient Name: Meenakshi
            Date: 14/03/2026
            HbA1c: 7.1 %  (4.0 - 5.6)
            Fasting Blood Sugar: 118 mg/dL
        """.trimIndent()
        val (isMed, _) = LiteDocumentParser.isMedicalDocument(lab)
        assertTrue(isMed)

        val vacation = "Sunset over Marina Beach Chennai 2026 with friends"
        val (isNonMed, _) = LiteDocumentParser.isMedicalDocument(vacation)
        assertFalse(isNonMed)
    }

    @Test
    fun liteRegexExtractsLabsMedicinesBillAndDate() {
        val ocr = """
            Kauvery Hospital Pharmacy
            Dr. Ramesh Kumar MD
            Patient Name: Subramanian
            Date: 14/03/2026
            Glycated Haemoglobin: 7.1 % 4.0-5.6
            BP: 130/80 mmHg
            Tab. Metformin 500 mg 1-0-1
            Cap. Pantoprazole 40 mg OD
            Grand Total: ₹1,240.50
        """.trimIndent()

        val parsed = LiteDocumentParser.parseWithRegex(ocr)
        assertEquals("2026-03-14", parsed.dateIso)
        assertEquals("Subramanian", parsed.patientName)
        assertTrue(parsed.doctor.contains("Ramesh Kumar"))

        val hba1c = parsed.tests.firstOrNull { it.name == "HbA1c" }
        assertNotNull(hba1c)
        assertEquals("7.1", hba1c?.value)
        assertEquals(4.0, hba1c?.refLow)
        assertEquals(5.6, hba1c?.refHigh)

        val bp = parsed.tests.firstOrNull { it.name == "BP" }
        assertNotNull(bp)
        assertEquals("130/80", bp?.value)

        assertTrue(parsed.medicines.any { it.name.contains("Metformin", ignoreCase = true) && it.frequency == "1-0-1" })
        assertEquals(1240.5, parsed.totalAmount)
    }

    @Test
    fun strictGemmaJsonValidatorAcceptsValidAndRejectsBadType() {
        val valid = """
            ```json
            {"type":"LAB_REPORT","patient_name":"Amma","date":"2026-02-10","doctor":"Dr. Rao","facility":"Metropolis Lab","tests":[{"name":"HbA1c","value":"6.8","unit":"%","ref_low":4.0,"ref_high":5.6}],"medicines":[],"total_amount":null}
            ```
        """.trimIndent()
        val parsed = LiteDocumentParser.parseStrictGemmaJson(valid)
        assertNotNull(parsed)
        assertEquals(DocumentType.LAB_REPORT, parsed?.type)
        assertEquals("HbA1c", parsed?.tests?.firstOrNull()?.name)

        val invalidType = """{"type":"SELFIE","patient_name":"X","tests":[],"medicines":[]}"""
        assertNull(LiteDocumentParser.parseStrictGemmaJson(invalidType))
    }

    @Test
    fun answerCheckerRejectsHallucinatedNumbers() {
        val facts = """{"value":"118/76","date":"2026-03-14","facility":"Apollo"}"""
        assertTrue(AnswerChecker.isGrounded("Your BP was 118/76 mmHg on 2026-03-14 at Apollo.", facts))
        assertFalse(AnswerChecker.isGrounded("Your BP was 110/70 mmHg on 2026-03-14.", facts))
        assertTrue(AnswerChecker.isGrounded("Total spent was ₹1,240 across 2 bills.", """{"total_amount":"1240","bill_count":2}"""))
    }

    @Test
    fun hammingDistanceDetectsLookAlikeHashes() {
        val a = 0b1010101010L
        val b = 0b1010101110L
        assertEquals(1, ImageHasher.hammingDistance(a, b))
        assertTrue(ImageHasher.hammingDistance(a, b) < 6)
    }
}
