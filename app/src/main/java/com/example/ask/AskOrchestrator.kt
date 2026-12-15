package com.example.ask

import com.example.ai.ActiveReader
import com.example.ai.GemmaEngineManager
import com.example.data.DocumentType
import com.example.data.HealthRepository
import com.example.data.SettingsStore
import com.example.data.SourceCardInfo
import com.example.device.ThermalMonitor
import org.json.JSONObject
import java.util.Locale

data class AskMessage(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val toolUsed: String? = null,
    val verificationBadge: String? = null, // "Verified SQL" | "Gemma + Verified" | "Template fallback"
    val sources: List<SourceCardInfo> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis(),
)

class AskOrchestrator(
    private val repository: HealthRepository,
    private val engineManager: GemmaEngineManager,
    private val thermalMonitor: ThermalMonitor,
    private val settingsStore: SettingsStore,
) {
    private val tools = HealthTools(repository)

    private val monthLookup = mapOf(
        "january" to 1, "jan" to 1, "ஜனவரி" to 1,
        "february" to 2, "feb" to 2, "பிப்ரவரி" to 2,
        "march" to 3, "mar" to 3, "மார்ச்" to 3,
        "april" to 4, "apr" to 4, "ஏப்ரல்" to 4,
        "may" to 5, "மே" to 5,
        "june" to 6, "jun" to 6, "ஜூன்" to 6,
        "july" to 7, "jul" to 7, "ஜூலை" to 7,
        "august" to 8, "aug" to 8, "ஆகஸ்ட்" to 8,
        "september" to 9, "sep" to 9, "sept" to 9, "செப்டம்பர்" to 9,
        "october" to 10, "oct" to 10, "அக்டோபர்" to 10,
        "november" to 11, "nov" to 11, "நவம்பர்" to 11,
        "december" to 12, "dec" to 12, "டிசம்பர்" to 12,
    )

    suspend fun answerQuestion(question: String): AskMessage {
        val settings = settingsStore.getSettings()
        val canUseGemma = !settings.liteMode &&
            thermalMonitor.refresh().hasEnoughRamForGemma &&
            engineManager.state.value.modelFileExists

        // 1. Route question to a SQLite tool (Gemma JSON route if loaded, else deterministic rules)
        val routedCall = if (canUseGemma && engineManager.state.value.isLoaded) {
            tryGemmaRoute(question) ?: routeWithRules(question)
        } else {
            routeWithRules(question)
        }

        // 2. Execute SQLite read tool (NEVER answer from LLM memory)
        val toolResult = tools.execute(routedCall)

        // 3. Phrase strictly from tool facts; validate EVERY number with AnswerChecker
        val (finalText, badge) = if (canUseGemma && engineManager.state.value.isLoaded && toolResult.sources.isNotEmpty()) {
            val phrased = tryGemmaPhrase(question, toolResult)
            if (phrased != null && AnswerChecker.isGrounded(phrased, toolResult.factsCorpusForChecker)) {
                Pair(phrased, "Gemma + Verified")
            } else {
                val fallbackBadge = if (phrased != null) "Template fallback" else "Verified SQL"
                Pair(toolResult.templateAnswer, fallbackBadge)
            }
        } else {
            val readerLabel = if (engineManager.state.value.activeBackendLabel == ActiveReader.LITE.badgeLabel) {
                "Verified SQL"
            } else {
                "Verified SQL"
            }
            Pair(toolResult.templateAnswer, readerLabel)
        }

        return AskMessage(
            isUser = false,
            text = finalText,
            toolUsed = toolResult.toolName,
            verificationBadge = badge,
            sources = toolResult.sources,
        )
    }

    private suspend fun tryGemmaRoute(question: String): ToolCall? {
        val system = "You are a strict router for a local health record database. Output ONLY JSON with no commentary."
        val prompt = """Pick one tool to answer: "$question"
JSON schema:
{"tool":"get_values|get_trend|spend_summary|list_medicines|find_documents|search_text","metric":null,"mode":"latest|lowest|highest","count":3,"month":null,"category":null,"person":null,"query":""}"""
        val raw = engineManager.generateText(prompt, system, temperature = 0.0)?.first ?: return null
        return runCatching {
            val start = raw.indexOf('{')
            val end = raw.lastIndexOf('}')
            if (start < 0 || end <= start) return null
            val obj = JSONObject(raw.substring(start, end + 1))
            val tool = obj.optString("tool", "").trim()
            if (tool !in setOf("get_values", "get_trend", "spend_summary", "list_medicines", "find_documents", "search_text")) {
                return null
            }
            ToolCall(
                toolName = tool,
                metric = obj.optString("metric").takeIf { it.isNotBlank() && it != "null" },
                mode = obj.optString("mode", "latest"),
                count = obj.optInt("count", 3).coerceIn(1, 10),
                month = if (obj.has("month") && !obj.isNull("month")) obj.optInt("month").takeIf { it in 1..12 } else null,
                category = obj.optString("category").takeIf { it.isNotBlank() && it != "null" },
                personNameOrRelation = obj.optString("person").takeIf { it.isNotBlank() && it != "null" },
                searchQuery = obj.optString("query", ""),
            )
        }.getOrNull()
    }

    private suspend fun tryGemmaPhrase(question: String, result: ToolExecutionResult): String? {
        val system = "You are HealthFile's record reader. Rewrite ONLY the provided JSON facts into 1–2 concise sentences. Copy every number exactly as shown. Do NOT add medical advice, diagnoses, or any number not in the JSON."
        val prompt = "Question: $question\nVerified facts JSON: ${result.factsJson}\nWrite a plain factual reply:"
        val raw = engineManager.generateText(prompt, system, temperature = 0.1)?.first?.trim() ?: return null
        return raw.takeIf { it.isNotBlank() && it.length < 480 }
    }

    internal suspend fun routeWithRules(question: String): ToolCall {
        val lower = question.lowercase(Locale.ROOT)

        // Identify person from registered names/aliases or common family words
        val persons = repository.getAllPersons()
        var personHint: String? = null
        for (p in persons) {
            val n = p.name.lowercase(Locale.ROOT)
            if (n.length >= 2 && lower.contains(n)) {
                personHint = p.name
                break
            }
            val aliasHit = p.aliases.split(",").map { it.trim().lowercase(Locale.ROOT) }
                .firstOrNull { it.length >= 2 && lower.contains(it) }
            if (aliasHit != null) {
                personHint = p.name
                break
            }
        }
        if (personHint == null) {
            personHint = when {
                lower.contains("amma") || lower.contains("mother") || lower.contains("mom") || lower.contains("அம்மா") -> "amma"
                lower.contains("appa") || lower.contains("father") || lower.contains("dad") || lower.contains("அப்பா") -> "appa"
                Regex("""\b(my|me|mine)\b""").containsMatchIn(lower) || lower.contains("என்") -> "self"
                else -> null
            }
        }

        // Identify month
        var month: Int? = null
        for ((key, num) in monthLookup) {
            if (Regex("""\b${Regex.escape(key)}\b""").containsMatchIn(lower) || lower.contains(key)) {
                month = num
                break
            }
        }

        // Identify metric
        val metric = when {
            lower.contains("hba1c") || lower.contains("a1c") || lower.contains("glycated") -> "HbA1c"
            lower.contains("sugar") || lower.contains("glucose") || lower.contains("fbs") || lower.contains("ppbs") || lower.contains("சர்க்கரை") -> "Sugar"
            lower.contains("bp") || lower.contains("blood pressure") || lower.contains("இரத்த அழுத்தம்") -> "BP"
            lower.contains("hemoglobin") || lower.contains("haemoglobin") || Regex("""\bhb\b""").containsMatchIn(lower) -> "Hemoglobin"
            lower.contains("tsh") || lower.contains("thyroid") -> "TSH"
            lower.contains("cholesterol") -> "Total Cholesterol"
            lower.contains("creatinine") -> "Creatinine"
            lower.contains("vitamin d") -> "Vitamin D"
            lower.contains("b12") -> "Vitamin B12"
            else -> null
        }

        // Identify spend summary
        if (lower.contains("spend") || lower.contains("spent") || lower.contains("cost") || lower.contains("bill") ||
            lower.contains("expense") || lower.contains("how much") || lower.contains("total") || lower.contains("செலவு")
        ) {
            val category = when {
                lower.contains("medicine") || lower.contains("tablet") || lower.contains("pharmacy") || lower.contains("drug") || lower.contains("மருந்து") -> "MEDICINES"
                lower.contains("lab") || lower.contains("test") || lower.contains("report") -> "LAB"
                lower.contains("hospital") || lower.contains("discharge") -> "HOSPITAL"
                else -> null
            }
            return ToolCall(
                toolName = "spend_summary",
                month = month,
                category = category,
                personNameOrRelation = personHint,
            )
        }

        // Identify medicine list
        if (lower.contains("medicine") || lower.contains("tablet") || lower.contains("taking") || lower.contains("prescription") ||
            lower.contains("rx") || lower.contains("dose") || lower.contains("மருந்து")
        ) {
            return ToolCall(
                toolName = "list_medicines",
                personNameOrRelation = personHint,
            )
        }

        // Identify trend ("last three", "last 5", "history", "trend", "show ... reports")
        val count = when {
            lower.contains("last two") || lower.contains("last 2") -> 2
            lower.contains("last three") || lower.contains("last 3") -> 3
            lower.contains("last four") || lower.contains("last 4") -> 4
            lower.contains("last five") || lower.contains("last 5") -> 5
            else -> Regex("""last\s+(\d{1,2})""").find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: 3
        }
        val isTrendQuery = lower.contains("last ") || lower.contains("trend") || lower.contains("history") || lower.contains("previous")
        if (metric != null && (isTrendQuery && !(lower.contains("lowest") || lower.contains("last low") || lower.contains("highest") || lower.contains("last high")))) {
            return ToolCall(
                toolName = "get_trend",
                metric = metric,
                count = count,
                personNameOrRelation = personHint,
            )
        }

        // Identify single metric value (latest / lowest / highest)
        if (metric != null) {
            val mode = when {
                lower.contains("low") || lower.contains("min") || lower.contains("குறை") -> "lowest"
                lower.contains("high") || lower.contains("max") || lower.contains("அதிக") -> "highest"
                else -> "latest"
            }
            return ToolCall(
                toolName = "get_values",
                metric = metric,
                mode = mode,
                personNameOrRelation = personHint,
            )
        }

        // Identify find_documents
        if (lower.contains("report") || lower.contains("discharge") || lower.contains("document") || lower.contains("show")) {
            val docType = when {
                lower.contains("discharge") -> DocumentType.DISCHARGE
                lower.contains("lab") -> DocumentType.LAB_REPORT
                lower.contains("prescription") -> DocumentType.PRESCRIPTION
                lower.contains("bill") || lower.contains("invoice") -> DocumentType.BILL
                else -> null
            }
            return ToolCall(
                toolName = "find_documents",
                docType = docType,
                month = month,
                count = count,
                personNameOrRelation = personHint,
            )
        }

        // Default to safe full-text search
        val stripped = lower.replace(Regex("""\b(what|when|where|show|find|the|my|is|are|for|in|on|of)\b"""), "").trim()
        return ToolCall(
            toolName = "search_text",
            searchQuery = stripped.ifBlank { question },
            personNameOrRelation = personHint,
        )
    }
}
