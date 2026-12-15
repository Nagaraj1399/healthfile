package com.example.ask

import com.example.data.DocumentType
import com.example.data.DocumentWithDetails
import com.example.data.HealthRepository
import com.example.data.PersonEntity
import com.example.data.SourceCardInfo
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class ToolCall(
    val toolName: String, // get_values, get_trend, spend_summary, list_medicines, find_documents, search_text
    val metric: String? = null, // BP, Sugar, HbA1c, Hemoglobin, etc.
    val mode: String = "latest", // latest, lowest, highest
    val count: Int = 3,
    val month: Int? = null, // 1..12
    val category: String? = null, // MEDICINES, LAB, HOSPITAL
    val docType: DocumentType? = null,
    val personNameOrRelation: String? = null,
    val searchQuery: String = "",
)

data class ToolExecutionResult(
    val toolName: String,
    val factsJson: String,
    val templateAnswer: String,
    val sources: List<SourceCardInfo>,
    val factsCorpusForChecker: String,
)

class HealthTools(private val repository: HealthRepository) {

    private val monthNames = listOf(
        "", "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    )

    suspend fun execute(call: ToolCall): ToolExecutionResult {
        val persons = repository.getAllPersons()
        val matchedPerson = resolvePerson(call.personNameOrRelation, persons)
        val personLabel = matchedPerson?.name ?: call.personNameOrRelation?.replaceFirstChar { it.uppercase() }

        return when (call.toolName) {
            "get_values" -> runGetValues(call, matchedPerson?.id, personLabel, persons)
            "get_trend" -> runGetTrend(call, matchedPerson?.id, personLabel, persons)
            "spend_summary" -> runSpendSummary(call, matchedPerson?.id, personLabel, persons)
            "list_medicines" -> runListMedicines(matchedPerson?.id, personLabel, persons)
            "find_documents" -> runFindDocuments(call, matchedPerson?.id, personLabel, persons)
            else -> runSearchText(call, matchedPerson?.id, persons)
        }
    }

    private suspend fun runGetValues(
        call: ToolCall,
        personId: Long?,
        personLabel: String?,
        persons: List<PersonEntity>,
    ): ToolExecutionResult {
        val metricFilter = call.metric?.lowercase(Locale.ROOT) ?: ""
        val allMeas = repository.getMeasurements(personId).filter { m ->
            matchesMetric(m.canonicalName, m.namePrinted, metricFilter)
        }

        if (allMeas.isEmpty()) {
            val subject = if (!personLabel.isNullOrBlank()) " for $personLabel" else ""
            val metricName = call.metric ?: "matching measurements"
            return ToolExecutionResult(
                toolName = "get_values",
                factsJson = JSONObject().put("found", false).put("metric", metricName).toString(),
                templateAnswer = "No $metricName readings found$subject in your records yet.",
                sources = emptyList(),
                factsCorpusForChecker = "",
            )
        }

        val chosen = when (call.mode.lowercase(Locale.ROOT)) {
            "lowest" -> {
                if (metricFilter == "bp") {
                    val lowPool = allMeas.filter { (it.valueNumeric ?: 999.0) < 100.0 || (it.valueSecondary ?: 999.0) < 65.0 }
                    val pool = if (lowPool.isNotEmpty()) lowPool else allMeas
                    pool.minByOrNull { it.valueNumeric ?: Double.MAX_VALUE }
                } else {
                    allMeas.minByOrNull { it.valueNumeric ?: Double.MAX_VALUE }
                }
            }
            "highest" -> allMeas.maxByOrNull { it.valueNumeric ?: Double.MIN_VALUE }
            else -> allMeas.firstOrNull() // ordered newest first
        } ?: allMeas.first()

        val doc = repository.getDocumentById(chosen.documentId)
        val sourceCards = listOfNotNull(doc?.toSourceCard(persons))
        val modeWord = when (call.mode.lowercase(Locale.ROOT)) {
            "lowest" -> "lowest"
            "highest" -> "highest"
            else -> "latest"
        }
        val dateText = chosen.dateIso.ifBlank { "undated" }
        val unitText = if (chosen.unit.isNotBlank()) " ${chosen.unit}" else ""
        val facilityText = doc?.document?.facility?.takeIf { it.isNotBlank() }?.let { " at $it" } ?: ""
        val ownerText = doc?.person?.name?.let { "$it's " } ?: ""

        val factsObj = JSONObject()
            .put("found", true)
            .put("mode", modeWord)
            .put("metric", chosen.canonicalName)
            .put("value", chosen.valueDisplay)
            .put("unit", chosen.unit)
            .put("date", dateText)
            .put("facility", doc?.document?.facility ?: "")
            .put("person", doc?.person?.name ?: "")
            .put("flag", chosen.flag)

        val template = "${ownerText}${modeWord.replaceFirstChar { it.uppercase() }} ${chosen.canonicalName} was ${chosen.valueDisplay}$unitText on $dateText$facilityText."
        return ToolExecutionResult(
            toolName = "get_values",
            factsJson = factsObj.toString(),
            templateAnswer = template,
            sources = sourceCards,
            factsCorpusForChecker = "${factsObj} ${template}",
        )
    }

    private suspend fun runGetTrend(
        call: ToolCall,
        personId: Long?,
        personLabel: String?,
        persons: List<PersonEntity>,
    ): ToolExecutionResult {
        val metricFilter = call.metric?.lowercase(Locale.ROOT) ?: ""
        val limit = call.count.coerceIn(1, 10)
        val matched = repository.getMeasurements(personId).filter { m ->
            matchesMetric(m.canonicalName, m.namePrinted, metricFilter)
        }.take(limit)

        if (matched.isEmpty()) {
            val subject = if (!personLabel.isNullOrBlank()) " for $personLabel" else ""
            val label = call.metric ?: "readings"
            return ToolExecutionResult(
                toolName = "get_trend",
                factsJson = JSONObject().put("found", false).put("metric", label).toString(),
                templateAnswer = "No $label reports found$subject in your records yet.",
                sources = emptyList(),
                factsCorpusForChecker = "",
            )
        }

        val itemsArr = JSONArray()
        val lineParts = mutableListOf<String>()
        val sourceDocs = linkedMapOf<Long, SourceCardInfo>()

        for (m in matched) {
            val doc = repository.getDocumentById(m.documentId)
            if (doc != null) sourceDocs[doc.document.id] = doc.toSourceCard(persons)
            val dateText = m.dateIso.ifBlank { "undated" }
            val unitText = if (m.unit.isNotBlank()) " ${m.unit}" else ""
            itemsArr.put(
                JSONObject()
                    .put("metric", m.canonicalName)
                    .put("value", m.valueDisplay)
                    .put("unit", m.unit)
                    .put("date", dateText)
                    .put("facility", doc?.document?.facility ?: "")
            )
            lineParts.add("${m.canonicalName} ${m.valueDisplay}$unitText ($dateText)")
        }

        val ownerText = if (!personLabel.isNullOrBlank()) "$personLabel's " else ""
        val metricLabel = call.metric ?: "readings"
        val factsObj = JSONObject()
            .put("found", true)
            .put("count", matched.size)
            .put("metric", metricLabel)
            .put("person", personLabel ?: "")
            .put("values", itemsArr)

        val template = "${ownerText}last ${matched.size} $metricLabel reading(s): ${lineParts.joinToString("; ")}."
        return ToolExecutionResult(
            toolName = "get_trend",
            factsJson = factsObj.toString(),
            templateAnswer = template,
            sources = sourceDocs.values.toList(),
            factsCorpusForChecker = "$factsObj $template",
        )
    }

    private suspend fun runSpendSummary(
        call: ToolCall,
        personId: Long?,
        personLabel: String?,
        persons: List<PersonEntity>,
    ): ToolExecutionResult {
        val bills = repository.getBills(personId).filter { bill ->
            val monthOk = call.month == null || extractMonthFromIso(bill.dateIso) == call.month
            val catOk = call.category == null || bill.category.equals(call.category, ignoreCase = true)
            monthOk && catOk
        }

        val periodLabel = call.month?.let { " in ${monthNames.getOrElse(it) { "that month" }}" } ?: ""
        val catLabel = when (call.category?.uppercase(Locale.ROOT)) {
            "MEDICINES" -> " on medicines"
            "LAB" -> " on lab tests"
            "HOSPITAL" -> " on hospital bills"
            else -> ""
        }

        if (bills.isEmpty()) {
            return ToolExecutionResult(
                toolName = "spend_summary",
                factsJson = JSONObject().put("found", false).put("total", 0).put("count", 0).toString(),
                templateAnswer = "No bills found$catLabel$periodLabel in your records yet.",
                sources = emptyList(),
                factsCorpusForChecker = "0",
            )
        }

        val total = bills.sumOf { it.totalAmount }
        val totalDisplay = formatInr(total)
        val sourceDocs = linkedMapOf<Long, SourceCardInfo>()
        val itemsArr = JSONArray()
        for (b in bills) {
            val doc = repository.getDocumentById(b.documentId)
            if (doc != null) sourceDocs[doc.document.id] = doc.toSourceCard(persons)
            itemsArr.put(
                JSONObject()
                    .put("facility", b.facility)
                    .put("amount", b.totalAmount)
                    .put("date", b.dateIso)
                    .put("category", b.category)
            )
        }

        val subject = if (!personLabel.isNullOrBlank()) "$personLabel spent" else "Total spent"
        val factsObj = JSONObject()
            .put("found", true)
            .put("total_amount", totalDisplay)
            .put("total_numeric", if (total % 1.0 == 0.0) total.toLong() else String.format(Locale.US, "%.2f", total))
            .put("bill_count", bills.size)
            .put("currency", "INR")
            .put("month", call.month?.let { monthNames.getOrElse(it) { "" } } ?: "all")
            .put("category", call.category ?: "ALL")
            .put("items", itemsArr)

        val template = "$subject$catLabel$periodLabel: $totalDisplay across ${bills.size} bill(s)."
        return ToolExecutionResult(
            toolName = "spend_summary",
            factsJson = factsObj.toString(),
            templateAnswer = template,
            sources = sourceDocs.values.toList(),
            factsCorpusForChecker = "$factsObj $template",
        )
    }

    private suspend fun runListMedicines(
        personId: Long?,
        personLabel: String?,
        persons: List<PersonEntity>,
    ): ToolExecutionResult {
        val meds = repository.getMedicines(personId)
        if (meds.isEmpty()) {
            val subject = if (!personLabel.isNullOrBlank()) " for $personLabel" else ""
            return ToolExecutionResult(
                toolName = "list_medicines",
                factsJson = JSONObject().put("found", false).put("count", 0).toString(),
                templateAnswer = "No prescribed medicines found$subject in your records yet.",
                sources = emptyList(),
                factsCorpusForChecker = "0",
            )
        }

        // Deduplicate by lowercased medicine name, keeping newest entry
        val uniqueMeds = linkedMapOf<String, com.example.data.MedicineEntity>()
        for (m in meds) {
            val key = m.name.trim().lowercase(Locale.ROOT)
            if (key !in uniqueMeds) uniqueMeds[key] = m
        }

        val list = uniqueMeds.values.take(15)
        val sourceDocs = linkedMapOf<Long, SourceCardInfo>()
        val medsArr = JSONArray()
        val lineParts = mutableListOf<String>()

        for (m in list) {
            val doc = repository.getDocumentById(m.documentId)
            if (doc != null) sourceDocs[doc.document.id] = doc.toSourceCard(persons)
            val detail = listOf(m.name, m.dose, m.frequency).filter { it.isNotBlank() }.joinToString(" ")
            lineParts.add(detail)
            medsArr.put(
                JSONObject()
                    .put("name", m.name)
                    .put("dose", m.dose)
                    .put("frequency", m.frequency)
                    .put("date", m.dateIso)
            )
        }

        val ownerText = if (!personLabel.isNullOrBlank()) "$personLabel's recorded medicines" else "Recorded medicines"
        val factsObj = JSONObject()
            .put("found", true)
            .put("count", list.size)
            .put("person", personLabel ?: "")
            .put("medicines", medsArr)

        val template = "$ownerText (${list.size}): ${lineParts.joinToString(", ")}."
        return ToolExecutionResult(
            toolName = "list_medicines",
            factsJson = factsObj.toString(),
            templateAnswer = template,
            sources = sourceDocs.values.toList(),
            factsCorpusForChecker = "$factsObj $template",
        )
    }

    private suspend fun runFindDocuments(
        call: ToolCall,
        personId: Long?,
        personLabel: String?,
        persons: List<PersonEntity>,
    ): ToolExecutionResult {
        val docs = repository.getAllDocuments().filter { d ->
            val personOk = personId == null || d.document.personId == personId
            val typeOk = call.docType == null || d.document.type == call.docType.name
            val monthOk = call.month == null || extractMonthFromIso(d.document.dateIso) == call.month
            personOk && typeOk && monthOk
        }.take(call.count.coerceIn(1, 10))

        if (docs.isEmpty()) {
            return ToolExecutionResult(
                toolName = "find_documents",
                factsJson = JSONObject().put("found", false).put("count", 0).toString(),
                templateAnswer = "No matching documents found in your vault yet.",
                sources = emptyList(),
                factsCorpusForChecker = "0",
            )
        }

        val arr = JSONArray()
        val summaries = mutableListOf<String>()
        for (d in docs) {
            val typeLabel = DocumentType.fromRaw(d.document.type).label
            val dateText = d.document.dateIso.ifBlank { "undated" }
            val fac = d.document.facility.ifBlank { "Unknown facility" }
            arr.put(
                JSONObject()
                    .put("type", typeLabel)
                    .put("facility", fac)
                    .put("date", dateText)
                    .put("summary", d.document.summaryLine)
            )
            summaries.add("$typeLabel at $fac ($dateText)")
        }

        val ownerText = if (!personLabel.isNullOrBlank()) " for $personLabel" else ""
        val factsObj = JSONObject()
            .put("found", true)
            .put("count", docs.size)
            .put("documents", arr)

        val template = "Found ${docs.size} record(s)$ownerText: ${summaries.joinToString("; ")}."
        return ToolExecutionResult(
            toolName = "find_documents",
            factsJson = factsObj.toString(),
            templateAnswer = template,
            sources = docs.map { it.toSourceCard(persons) },
            factsCorpusForChecker = "$factsObj $template",
        )
    }

    private suspend fun runSearchText(
        call: ToolCall,
        personId: Long?,
        persons: List<PersonEntity>,
    ): ToolExecutionResult {
        val cleanQuery = call.searchQuery.trim()
        val docs = if (cleanQuery.isBlank()) {
            repository.getAllDocuments().take(5)
        } else {
            repository.searchDocuments(cleanQuery, personId, limit = 8)
        }

        if (docs.isEmpty()) {
            return ToolExecutionResult(
                toolName = "search_text",
                factsJson = JSONObject().put("found", false).put("query", cleanQuery).toString(),
                templateAnswer = "No records matched \"$cleanQuery\" in your vault.",
                sources = emptyList(),
                factsCorpusForChecker = "",
            )
        }

        val summaries = docs.map { d ->
            val typeLabel = DocumentType.fromRaw(d.document.type).label
            val dateText = d.document.dateIso.ifBlank { "undated" }
            val fac = d.document.facility.ifBlank { "Document" }
            "$typeLabel from $fac ($dateText)"
        }
        val factsObj = JSONObject()
            .put("found", true)
            .put("query", cleanQuery)
            .put("count", docs.size)
        val template = "Found ${docs.size} record(s) matching \"$cleanQuery\": ${summaries.joinToString("; ")}."
        return ToolExecutionResult(
            toolName = "search_text",
            factsJson = factsObj.toString(),
            templateAnswer = template,
            sources = docs.map { it.toSourceCard(persons) },
            factsCorpusForChecker = "$factsObj $template",
        )
    }

    private fun resolvePerson(hint: String?, persons: List<PersonEntity>): PersonEntity? {
        if (hint.isNullOrBlank() || persons.isEmpty()) return null
        val h = hint.trim().lowercase(Locale.ROOT)
        return persons.firstOrNull { person ->
            val name = person.name.lowercase(Locale.ROOT)
            val relation = person.relation.lowercase(Locale.ROOT)
            val aliases = person.aliases.split(",").map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }

            val relationMatch = when (h) {
                "amma", "mom", "mother", "mum", "மம்மி", "அம்மா" -> relation == "mother" || name.contains("amma") || aliases.contains("amma")
                "appa", "dad", "father", "papa", "அப்பா" -> relation == "father" || name.contains("appa") || aliases.contains("appa")
                "me", "my", "mine", "self", "i", "என்" -> relation == "self"
                "spouse", "wife", "husband" -> relation == "spouse"
                "child", "son", "daughter", "kid" -> relation == "child"
                else -> false
            }
            relationMatch || name.contains(h) || h.contains(name) || aliases.any { it == h || h.contains(it) }
        }
    }

    private fun matchesMetric(canonical: String, printed: String, filter: String): Boolean {
        if (filter.isBlank()) return true
        val c = canonical.lowercase(Locale.ROOT)
        val p = printed.lowercase(Locale.ROOT)
        return when {
            filter == "sugar" || filter == "glucose" ->
                c.contains("sugar") || c.contains("hba1c") || p.contains("glucose") || p.contains("fbs") || p.contains("ppbs")
            filter == "bp" || filter == "blood pressure" ->
                c == "bp" || p.contains("pressure")
            filter == "hba1c" || filter == "a1c" ->
                c.contains("hba1c") || p.contains("a1c") || p.contains("glycated")
            else -> c.contains(filter) || p.contains(filter)
        }
    }

    private fun extractMonthFromIso(dateIso: String): Int? {
        if (dateIso.length < 7) return null
        return dateIso.substring(5, 7).toIntOrNull()
    }

    private fun formatInr(amount: Double): String {
        return if (amount % 1.0 == 0.0) {
            "₹%,d".format(Locale.US, amount.toLong())
        } else {
            "₹%,.2f".format(Locale.US, amount)
        }
    }

    private fun DocumentWithDetails.toSourceCard(persons: List<PersonEntity>): SourceCardInfo {
        val personName = person?.name
            ?: persons.firstOrNull { it.id == document.personId }?.name
            ?: document.patientNamePrinted.ifBlank { "Unassigned" }
        return SourceCardInfo(
            documentId = document.id,
            type = document.type,
            facility = document.facility.ifBlank { DocumentType.fromRaw(document.type).label },
            dateIso = document.dateIso.ifBlank { "Undated" },
            personName = personName,
            uri = sourceFile?.uri ?: "",
            mimeType = sourceFile?.mimeType ?: "image/*",
        )
    }
}
