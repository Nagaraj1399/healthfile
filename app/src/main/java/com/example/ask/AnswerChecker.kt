package com.example.ask

/**
 * Verifies that every numeric token appearing in an LLM-phrased answer
 * exists verbatim (or numerically equivalent) inside the SQLite tool facts.
 * Rejects any hallucinated number and triggers fallback to the deterministic template.
 */
object AnswerChecker {

    private val numberRegex = Regex("""\d[\d,]*(?:\.\d+)?""")

    fun isGrounded(candidateAnswer: String, factsCorpus: String): Boolean {
        if (candidateAnswer.isBlank()) return false
        val allowed = extractNormalizedNumbers(factsCorpus)
        val foundInAnswer = extractNormalizedNumbers(candidateAnswer)

        // Allow every number in the candidate ONLY if it appears in the verified facts
        return foundInAnswer.all { token -> token in allowed }
    }

    fun extractNormalizedNumbers(text: String): Set<String> {
        val set = mutableSetOf<String>()
        for (match in numberRegex.findAll(text)) {
            val cleaned = match.value.replace(",", "")
            set.add(cleaned)
            cleaned.toDoubleOrNull()?.let { d ->
                // Add integer normalized form if trailing .0 / .00
                if (d % 1.0 == 0.0) {
                    set.add(d.toLong().toString())
                } else {
                    set.add(d.toString())
                }
            }
        }
        return set
    }
}
