package com.example.ingest

import com.example.data.DocumentType
import com.example.data.ParsedDocument
import com.example.data.ParsedMedicine
import com.example.data.ParsedTest
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object LiteDocumentParser {

    private val medicalKeywords = listOf(
        "mg", "mcg", "tablet", "tab", "tab.", "cap", "cap.", "capsule", "syrup", "inj", "injection",
        "rx", "hba1c", "a1c", "glycated", "glucose", "sugar", "fbs", "ppbs", "rbs", "fasting",
        "blood pressure", "bp", "systolic", "diastolic", "mmhg", "hemoglobin", "haemoglobin", "hb",
        "creatinine", "urea", "tsh", "thyroid", "cholesterol", "ldl", "hdl", "triglyceride",
        "platelet", "wbc", "rbc", "esr", "uric acid", "vitamin d", "b12", "bilirubin", "sgpt", "sgot",
        "hospital", "clinic", "pharmacy", "chemist", "medical", "diagnostic", "pathology", "nursing home",
        "invoice", "bill", "receipt", "gst", "cgst", "sgst", "grand total", "net amount", "discharge",
        "patient", "doctor", "dr.", "lab", "report", "specimen", "reference", "ref. range", "biological ref",
        "dosage", "frequency", "1-0-1", "1-1-1", "0-1-0", "0-0-1", "1-0-0", "od", "bd", "tds", "hs",
        "prescription", "advice", "follow up", "opd", "ipd", "ward", "admission", "uhid",
    )

    private val monthMap = mapOf(
        "jan" to 1, "january" to 1,
        "feb" to 2, "february" to 2,
        "mar" to 3, "march" to 3,
        "apr" to 4, "april" to 4,
        "may" to 5,
        "jun" to 6, "june" to 6,
        "jul" to 7, "july" to 7,
        "aug" to 8, "august" to 8,
        "sep" to 9, "sept" to 9, "september" to 9,
        "oct" to 10, "october" to 10,
        "nov" to 11, "november" to 11,
        "dec" to 12, "december" to 12,
    )

    private data class TestRule(
        val canonical: String,
        val defaultUnit: String,
        val pattern: Regex,
    )

    private val testRules = listOf(
        TestRule(
            canonical = "HbA1c",
            defaultUnit = "%",
            pattern = Regex("""(?i)(?:hb\s*a1c|hba1c|glycated\s+h[ae]*moglobin|glycosylated\s+h[ae]*moglobin)\s*[:=\-]?\s*(\d{1,2}(?:\.\d{1,2})?)\s*(%?)"""),
        ),
        TestRule(
            canonical = "Fasting Sugar",
            defaultUnit = "mg/dL",
            pattern = Regex("""(?i)(?:fasting\s+(?:blood\s+)?(?:glucose|sugar)|fbg|fbs)\s*[:=\-]?\s*(\d{2,3}(?:\.\d{1,2})?)\s*(mg/?dl|mmol/?l)?"""),
        ),
        TestRule(
            canonical = "PP Sugar",
            defaultUnit = "mg/dL",
            pattern = Regex("""(?i)(?:post\s*prandial\s+(?:blood\s+)?(?:glucose|sugar)|pp\s+(?:blood\s+)?sugar|ppbs|ppbg)\s*[:=\-]?\s*(\d{2,3}(?:\.\d{1,2})?)\s*(mg/?dl|mmol/?l)?"""),
        ),
        TestRule(
            canonical = "Random Sugar",
            defaultUnit = "mg/dL",
            pattern = Regex("""(?i)(?:random\s+(?:blood\s+)?(?:glucose|sugar)|rbs|blood\s+sugar|glucose)\s*[:=\-]?\s*(\d{2,3}(?:\.\d{1,2})?)\s*(mg/?dl|mmol/?l)?"""),
        ),
        TestRule(
            canonical = "BP",
            defaultUnit = "mmHg",
            pattern = Regex("""(?i)(?:blood\s+pressure|\bbp\b)\s*[:=\-]?\s*(\d{2,3})\s*/\s*(\d{2,3})\s*(mm\s*hg)?"""),
        ),
        TestRule(
            canonical = "Hemoglobin",
            defaultUnit = "g/dL",
            pattern = Regex("""(?i)(?:\bh[ae]*moglobin\b|\bhb\b(?![a\d]))\s*[:=\-]?\s*(\d{1,2}(?:\.\d{1,2})?)\s*(g/?dl|gm/?dl|%)?"""),
        ),
        TestRule(
            canonical = "TSH",
            defaultUnit = "uIU/mL",
            pattern = Regex("""(?i)\btsh\b(?:\s*\(?ultrasensitive\)?)?\s*[:=\-]?\s*(\d{1,2}(?:\.\d{1,3})?)\s*(uiu/?ml|miu/?l|mu/?l)?"""),
        ),
        TestRule(
            canonical = "Total Cholesterol",
            defaultUnit = "mg/dL",
            pattern = Regex("""(?i)(?:total\s+cholesterol|serum\s+cholesterol|\bcholesterol\b)\s*[:=\-]?\s*(\d{2,3}(?:\.\d{1,2})?)\s*(mg/?dl)?"""),
        ),
        TestRule(
            canonical = "LDL",
            defaultUnit = "mg/dL",
            pattern = Regex("""(?i)\bldl(?:\s+cholesterol)?\s*[:=\-]?\s*(\d{2,3}(?:\.\d{1,2})?)\s*(mg/?dl)?"""),
        ),
        TestRule(
            canonical = "HDL",
            defaultUnit = "mg/dL",
            pattern = Regex("""(?i)\bhdl(?:\s+cholesterol)?\s*[:=\-]?\s*(\d{1,3}(?:\.\d{1,2})?)\s*(mg/?dl)?"""),
        ),
        TestRule(
            canonical = "Triglycerides",
            defaultUnit = "mg/dL",
            pattern = Regex("""(?i)\btriglycerides?\b\s*[:=\-]?\s*(\d{2,4}(?:\.\d{1,2})?)\s*(mg/?dl)?"""),
        ),
        TestRule(
            canonical = "Creatinine",
            defaultUnit = "mg/dL",
            pattern = Regex("""(?i)(?:serum\s+)?creatinine\s*[:=\-]?\s*(\d{1,2}(?:\.\d{1,2})?)\s*(mg/?dl)?"""),
        ),
        TestRule(
            canonical = "Uric Acid",
            defaultUnit = "mg/dL",
            pattern = Regex("""(?i)uric\s+acid\s*[:=\-]?\s*(\d{1,2}(?:\.\d{1,2})?)\s*(mg/?dl)?"""),
        ),
        TestRule(
            canonical = "Vitamin D",
            defaultUnit = "ng/mL",
            pattern = Regex("""(?i)(?:vitamin\s*d|25[\-\s]*oh\s*vit(?:amin)?\s*d)\s*[:=\-]?\s*(\d{1,3}(?:\.\d{1,2})?)\s*(ng/?ml)?"""),
        ),
        TestRule(
            canonical = "Vitamin B12",
            defaultUnit = "pg/mL",
            pattern = Regex("""(?i)vitamin\s*b[\s\-]*12\s*[:=\-]?\s*(\d{2,4}(?:\.\d{1,2})?)\s*(pg/?ml)?"""),
        ),
        TestRule(
            canonical = "Platelets",
            defaultUnit = "/uL",
            pattern = Regex("""(?i)platelet(?:\s+count)?\s*[:=\-]?\s*(\d{1,3}(?:,\d{3})+|\d+(?:\.\d+)?)\s*(lakhs?|/ul|cumm)?"""),
        ),
    )

    private val refRangeRegex = Regex("""(\d+(?:\.\d+)?)\s*[\-–to]+\s*(\d+(?:\.\d+)?)""")

    private val grandTotalRegexes = listOf(
        Regex("""(?i)(?:grand\s+total|net\s+(?:amount|payable)|amount\s+payable|total\s+payable|bill\s+amount|total\s+amount)\s*[:=\-]?\s*(?:rs\.?|inr|₹)?\s*([\d,]+(?:\.\d{1,2})?)"""),
        Regex("""(?i)(?:\btotal\b)\s*[:=\-]?\s*(?:rs\.?|inr|₹)\s*([\d,]+(?:\.\d{1,2})?)"""),
        Regex("""(?i)₹\s*([\d,]+(?:\.\d{1,2})?)"""),
    )

    private val dateRegexes = listOf(
        Regex("""(\d{1,2})[/\-.](\d{1,2})[/\-.](20\d{2})"""), // dd/mm/yyyy
        Regex("""(20\d{2})[/\-.](\d{1,2})[/\-.](\d{1,2})"""), // yyyy-mm-dd
        Regex("""(?i)(\d{1,2})[\s\-]+(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*[\s,\-]+(20\d{2})"""), // dd MMM yyyy
        Regex("""(?i)(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*[\s\-]+(\d{1,2})[\s,\-]+(20\d{2})"""), // MMM dd, yyyy
    )

    fun isMedicalDocument(ocrText: String): Pair<Boolean, Int> {
        if (ocrText.isBlank()) return Pair(false, 0)
        val lower = ocrText.lowercase(Locale.ROOT)
        var hits = 0
        for (kw in medicalKeywords) {
            val matched = if (kw.length <= 3 && kw.all { it.isLetter() }) {
                Regex("""\b${Regex.escape(kw)}\b""").containsMatchIn(lower)
            } else {
                lower.contains(kw)
            }
            if (matched) hits++
            if (hits >= 2) return Pair(true, hits)
        }
        return Pair(false, hits)
    }

    fun isLikelyHandwritten(ocrText: String, avgConfidence: Float): Boolean {
        if (avgConfidence in 0.01f..0.48f) return true
        val trimmed = ocrText.trim()
        // If image has very low extracted alphanumeric density relative to line breaks
        val alnum = trimmed.count { it.isLetterOrDigit() }
        return avgConfidence in 0.01f..0.55f && alnum < 90
    }

    fun parseWithRegex(ocrText: String): ParsedDocument {
        val lines = ocrText.lines().map { it.trim() }.filter { it.isNotBlank() }
        val lower = ocrText.lowercase(Locale.ROOT)

        val tests = extractTests(lines)
        val medicines = extractMedicines(lines)
        val totalAmount = extractTotalAmount(lines)
        val dateIso = extractDateIso(ocrText)
        val doctor = extractDoctor(lines)
        val patient = extractPatientName(lines)
        val facility = extractFacility(lines)

        val type = when {
            lower.contains("discharge summary") || (lower.contains("discharge") && lower.contains("admission")) -> DocumentType.DISCHARGE
            totalAmount != null && (lower.contains("invoice") || lower.contains("gst") || lower.contains("bill") || lower.contains("receipt") || lower.contains("grand total")) -> DocumentType.BILL
            tests.isNotEmpty() || lower.contains("reference range") || lower.contains("pathology") || lower.contains("lab report") || lower.contains("specimen") -> DocumentType.LAB_REPORT
            medicines.isNotEmpty() || lower.contains("rx") || lower.contains("prescription") -> DocumentType.PRESCRIPTION
            totalAmount != null -> DocumentType.BILL
            else -> DocumentType.OTHER
        }

        val billCategory = when {
            lower.contains("pharmacy") || lower.contains("chemist") || medicines.isNotEmpty() || lower.contains("tablet") -> "MEDICINES"
            lower.contains("lab") || lower.contains("diagnostic") || lower.contains("pathology") || tests.isNotEmpty() -> "LAB"
            lower.contains("hospital") || lower.contains("ward") || lower.contains("discharge") -> "HOSPITAL"
            else -> "GENERAL"
        }

        return ParsedDocument(
            type = type,
            patientName = patient,
            dateIso = dateIso,
            doctor = doctor,
            facility = facility,
            tests = tests,
            medicines = medicines,
            totalAmount = totalAmount,
            currency = "INR",
            billCategory = billCategory,
        )
    }

    private fun extractTests(lines: List<String>): List<ParsedTest> {
        val results = mutableListOf<ParsedTest>()
        val seen = mutableSetOf<String>()

        for (line in lines) {
            for (rule in testRules) {
                if (rule.canonical in seen) continue
                val m = rule.pattern.find(line) ?: continue
                if (rule.canonical == "BP") {
                    val sys = m.groupValues[1]
                    val dia = m.groupValues[2]
                    val sysN = sys.toIntOrNull() ?: continue
                    val diaN = dia.toIntOrNull() ?: continue
                    if (sysN in 50..260 && diaN in 30..180) {
                        results.add(
                            ParsedTest(
                                name = "BP",
                                value = "$sys/$dia",
                                unit = "mmHg",
                                refLow = 90.0,
                                refHigh = 120.0,
                            )
                        )
                        seen.add("BP")
                    }
                } else {
                    val rawVal = m.groupValues[1].replace(",", "")
                    val unitRaw = if (m.groupValues.size > 2) m.groupValues[2].trim() else ""
                    val numVal = rawVal.toDoubleOrNull() ?: continue
                    if (numVal <= 0) continue

                    // Check trailing reference range on the same line
                    val afterMatch = line.substring(m.range.last + 1)
                    val refMatch = refRangeRegex.find(afterMatch)
                    val refLow = refMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                    val refHigh = refMatch?.groupValues?.getOrNull(2)?.toDoubleOrNull()

                    results.add(
                        ParsedTest(
                            name = rule.canonical,
                            value = rawVal,
                            unit = unitRaw.ifBlank { rule.defaultUnit },
                            refLow = refLow,
                            refHigh = refHigh,
                        )
                    )
                    seen.add(rule.canonical)
                }
            }
        }
        return results
    }

    private val medicineLineRegex = Regex(
        """(?i)^\s*(?:rx\.?\s*|\d+[.)]\s*)?(tab|tablet|cap|capsule|syr|syrup|inj|injection|drop|drops)\.?\s+([A-Za-z].+)$"""
    )

    private fun extractMedicines(lines: List<String>): List<ParsedMedicine> {
        val meds = mutableListOf<ParsedMedicine>()
        val seen = mutableSetOf<String>()
        val doseRegex = Regex("""(?i)\b(\d+(?:\.\d+)?\s*(?:mg|mcg|ml|g|iu))\b""")
        val freqRegex = Regex("""(?i)(\b[01]\s*-\s*[01]\s*-\s*[01](?:\s*-\s*[01])?\b|\b(?:OD|BD|TDS|QID|HS|SOS|STAT|once\s+daily|twice\s+daily|thrice\s+daily)\b)""")

        for (line in lines) {
            val match = medicineLineRegex.find(line) ?: continue
            val form = match.groupValues[1].replaceFirstChar { it.uppercase() }
            val tail = match.groupValues[2].trim()

            val doseMatch = doseRegex.find(tail)
            val freqMatch = freqRegex.find(tail)
            val dose = doseMatch?.groupValues?.get(1)?.trim().orEmpty()
            val freq = freqMatch?.groupValues?.get(1)?.trim()?.uppercase(Locale.ROOT)?.replace(" ", "").orEmpty()

            val cutIndex = listOfNotNull(doseMatch?.range?.first, freqMatch?.range?.first).minOrNull() ?: tail.length
            val rawName = tail.substring(0, cutIndex).trim().trimEnd('-', ',', '.')
            if (rawName.length < 2) continue
            val key = rawName.lowercase(Locale.ROOT)
            if (key in seen) continue
            seen.add(key)

            meds.add(
                ParsedMedicine(
                    name = "$form $rawName".trim(),
                    dose = dose,
                    frequency = freq,
                )
            )
        }
        return meds
    }

    private fun extractTotalAmount(lines: List<String>): Double? {
        for (regex in grandTotalRegexes) {
            for (line in lines.asReversed()) {
                val match = regex.find(line) ?: continue
                val amount = match.groupValues[1].replace(",", "").toDoubleOrNull()
                if (amount != null && amount > 0 && amount < 10_000_000) {
                    return amount
                }
            }
        }
        return null
    }

    fun extractDateIso(text: String): String {
        // 1. dd/mm/yyyy
        dateRegexes[0].find(text)?.let { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return@let
            val mo = m.groupValues[2].toIntOrNull() ?: return@let
            val y = m.groupValues[3].toIntOrNull() ?: return@let
            if (mo in 1..12 && d in 1..31 && y in 2000..2035) {
                return "%04d-%02d-%02d".format(y, mo, d)
            }
        }
        // 2. yyyy-mm-dd
        dateRegexes[1].find(text)?.let { m ->
            val y = m.groupValues[1].toIntOrNull() ?: return@let
            val mo = m.groupValues[2].toIntOrNull() ?: return@let
            val d = m.groupValues[3].toIntOrNull() ?: return@let
            if (mo in 1..12 && d in 1..31 && y in 2000..2035) {
                return "%04d-%02d-%02d".format(y, mo, d)
            }
        }
        // 3. dd MMM yyyy
        dateRegexes[2].find(text)?.let { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return@let
            val mo = monthMap[m.groupValues[2].lowercase(Locale.ROOT)] ?: return@let
            val y = m.groupValues[3].toIntOrNull() ?: return@let
            if (d in 1..31) return "%04d-%02d-%02d".format(y, mo, d)
        }
        // 4. MMM dd, yyyy
        dateRegexes[3].find(text)?.let { m ->
            val mo = monthMap[m.groupValues[1].lowercase(Locale.ROOT)] ?: return@let
            val d = m.groupValues[2].toIntOrNull() ?: return@let
            val y = m.groupValues[3].toIntOrNull() ?: return@let
            if (d in 1..31) return "%04d-%02d-%02d".format(y, mo, d)
        }
        return ""
    }

    private fun extractDoctor(lines: List<String>): String {
        val docRegex = Regex("""(?i)\b(?:dr\.?|doctor)\s+([A-Z][A-Za-z.\s]{2,32})""")
        for (line in lines) {
            val m = docRegex.find(line) ?: continue
            val clean = m.groupValues[1].split(Regex("[,|;]|MBBS|MD|MS|DNB|DM")).firstOrNull()?.trim() ?: ""
            if (clean.length >= 3) return "Dr. $clean"
        }
        return ""
    }

    private fun extractPatientName(lines: List<String>): String {
        val patRegex = Regex("""(?i)(?:patient\s*(?:name)?|name)\s*[:=\-]\s*(?:mr\.?|mrs\.?|ms\.?|smt\.?|shri\.?)?\s*([A-Za-z][A-Za-z.\s]{1,36})""")
        for (line in lines) {
            val m = patRegex.find(line) ?: continue
            val clean = m.groupValues[1].split(Regex("(?i)age|sex|gender|dob|\\d|,|\\|")).firstOrNull()?.trim() ?: ""
            if (clean.length >= 2) return clean
        }
        return ""
    }

    private fun extractFacility(lines: List<String>): String {
        val facilityKeywords = listOf("hospital", "clinic", "lab", "labs", "diagnostic", "pathology", "pharmacy", "chemist", "medical", "centre", "center", "health", "medplus", "apollo", "thyrocare", "lal path", "metropolis", "srl", "fortis", "max", "manipal", "kauvery")
        for (line in lines.take(8)) {
            val lower = line.lowercase(Locale.ROOT)
            if (facilityKeywords.any { lower.contains(it) } && line.length in 4..60) {
                return line.replace(Regex("\\s{2,}"), " ").trim()
            }
        }
        return lines.firstOrNull { it.length in 4..48 && !it.all { c -> c.isDigit() } } ?: ""
    }

    /**
     * Strict JSON validator & parser for Gemma 4 E2B output.
     * Schema: {type, patient_name, date, doctor, facility, tests[{name,value,unit,ref_low,ref_high}], medicines[{name,dose,frequency}], total_amount}
     */
    fun parseStrictGemmaJson(rawOutput: String): ParsedDocument? {
        val start = rawOutput.indexOf('{')
        val end = rawOutput.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val jsonSlice = rawOutput.substring(start, end + 1)

        return try {
            val obj = JSONObject(jsonSlice)
            val rawType = obj.optString("type", "")
            val validTypes = setOf("LAB_REPORT", "PRESCRIPTION", "BILL", "DISCHARGE", "OTHER")
            if (rawType.uppercase(Locale.ROOT) !in validTypes) return null

            val tests = mutableListOf<ParsedTest>()
            val testsArr = obj.optJSONArray("tests") ?: JSONArray()
            for (i in 0 until testsArr.length()) {
                val t = testsArr.optJSONObject(i) ?: continue
                val name = t.optString("name", "").trim()
                val value = t.optString("value", "").trim()
                if (name.isBlank() || value.isBlank()) continue
                val refLow = if (t.has("ref_low") && !t.isNull("ref_low")) t.optDouble("ref_low").takeIf { !it.isNaN() } else null
                val refHigh = if (t.has("ref_high") && !t.isNull("ref_high")) t.optDouble("ref_high").takeIf { !it.isNaN() } else null
                tests.add(
                    ParsedTest(
                        name = canonicalizeTestName(name),
                        value = value,
                        unit = t.optString("unit", "").trim(),
                        refLow = refLow,
                        refHigh = refHigh,
                    )
                )
            }

            val medicines = mutableListOf<ParsedMedicine>()
            val medsArr = obj.optJSONArray("medicines") ?: JSONArray()
            for (i in 0 until medsArr.length()) {
                val m = medsArr.optJSONObject(i) ?: continue
                val name = m.optString("name", "").trim()
                if (name.isBlank()) continue
                medicines.add(
                    ParsedMedicine(
                        name = name,
                        dose = m.optString("dose", "").trim(),
                        frequency = m.optString("frequency", "").trim(),
                    )
                )
            }

            val totalAmount = if (obj.has("total_amount") && !obj.isNull("total_amount")) {
                obj.optDouble("total_amount").takeIf { !it.isNaN() && it > 0 }
            } else null

            val rawDate = obj.optString("date", "").trim()
            val dateIso = if (rawDate.matches(Regex("""20\d{2}-\d{2}-\d{2}"""))) rawDate else extractDateIso(rawDate)

            val docType = DocumentType.fromRaw(rawType)
            val category = when (docType) {
                DocumentType.PRESCRIPTION -> "MEDICINES"
                DocumentType.LAB_REPORT -> "LAB"
                DocumentType.DISCHARGE -> "HOSPITAL"
                else -> if (medicines.isNotEmpty()) "MEDICINES" else "GENERAL"
            }

            ParsedDocument(
                type = docType,
                patientName = obj.optString("patient_name", "").trim(),
                dateIso = dateIso,
                doctor = obj.optString("doctor", "").trim(),
                facility = obj.optString("facility", "").trim(),
                tests = tests,
                medicines = medicines,
                totalAmount = totalAmount,
                currency = "INR",
                billCategory = category,
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun canonicalizeTestName(raw: String): String {
        val l = raw.trim().lowercase(Locale.ROOT)
        return when {
            l.contains("hba1c") || l.contains("glycated") || l == "a1c" -> "HbA1c"
            l.contains("fasting") && (l.contains("sugar") || l.contains("glucose")) || l == "fbs" || l == "fbg" -> "Fasting Sugar"
            (l.contains("pp") || l.contains("post")) && (l.contains("sugar") || l.contains("glucose")) || l == "ppbs" -> "PP Sugar"
            l.contains("random") && (l.contains("sugar") || l.contains("glucose")) || l == "rbs" -> "Random Sugar"
            l == "sugar" || l == "glucose" || l.contains("blood sugar") -> "Random Sugar"
            l == "bp" || l.contains("blood pressure") -> "BP"
            l == "hb" || l.contains("hemoglobin") || l.contains("haemoglobin") -> "Hemoglobin"
            l.contains("tsh") -> "TSH"
            l.contains("ldl") -> "LDL"
            l.contains("hdl") -> "HDL"
            l.contains("triglyceride") -> "Triglycerides"
            l.contains("cholesterol") -> "Total Cholesterol"
            l.contains("creatinine") -> "Creatinine"
            l.contains("uric") -> "Uric Acid"
            l.contains("vitamin d") || l.contains("vit d") -> "Vitamin D"
            l.contains("b12") -> "Vitamin B12"
            l.contains("platelet") -> "Platelets"
            else -> raw.trim()
        }
    }

    fun parseDateToEpoch(dateIso: String): Long {
        if (dateIso.isBlank()) return 0L
        return runCatching {
            val localDate = LocalDate.parse(dateIso, DateTimeFormatter.ISO_LOCAL_DATE)
            localDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrDefault(0L)
    }

    fun buildDedupeKey(personId: Long?, parsed: ParsedDocument): String {
        val valuesSignature = buildString {
            parsed.tests.sortedBy { it.name.lowercase(Locale.ROOT) }.forEach {
                append("${it.name.lowercase(Locale.ROOT)}=${it.value.lowercase(Locale.ROOT)};")
            }
            parsed.totalAmount?.let { append("amt=${"%.2f".format(Locale.US, it)};") }
            if (isEmpty()) {
                parsed.medicines.sortedBy { it.name.lowercase(Locale.ROOT) }.forEach {
                    append("${it.name.lowercase(Locale.ROOT)};")
                }
            }
        }
        val normFacility = parsed.facility.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
        val base = "${personId ?: 0}|${parsed.dateIso}|$normFacility|${parsed.type.name}|$valuesSignature"
        // If there are zero extracted values (e.g. handwritten photo), keep unique using timestamp suffix elsewhere
        return base
    }
}
