package com.rachitratnammudaliar.target.domain

/**
 * Builds a grading table from the text of a Moodle "Evaluation System" block, for example
 * "As1 Operators, Expressions (5%) 3 week" and "Exam (40%)". The week is ignored. Nothing is saved
 * until the list has been confirmed.
 */
object PasteImport {
    data class Row(val name: String, val details: String, val weight: Int, val isExam: Boolean)

    data class Result(val items: List<Row>, val skipped: List<String>) {
        val total: Int get() = items.sumOf { it.weight }
        val totalOk: Boolean get() = total == Grades.FULL
    }

    private val inParens = Regex("""\(\s*(\d+(?:[.,]\d+)?)\s*%\s*\)""")
    private val bare = Regex("""(\d+(?:[.,]\d+)?)\s*%""")
    /** A short code like As1, LW1, PD2, T3. */
    private val code = Regex("""^[A-Za-z]{1,4}\d{1,2}$""")
    private val exam = Regex("""^(final\s+)?(exam|examination|egzaminas)$""", RegexOption.IGNORE_CASE)
    private val total = Regex("""^(total|iš viso|viso)\b""", RegexOption.IGNORE_CASE)

    fun parse(text: String): Result {
        val rows = mutableListOf<Row>()
        val skipped = mutableListOf<String>()
        text.lines().map { it.replace('\t', ' ').replace(Regex("""\s+"""), " ").trim() }.filter { it.isNotEmpty() }.forEach { line ->
            val match = inParens.find(line) ?: bare.find(line)
            val weight = match?.let { Grades.parseWeight(it.groupValues[1]) }
            val label = match?.let { line.substring(0, it.range.first).trim().trimEnd('(', '-', '–', ':').trim() }.orEmpty()
            if (match == null || weight == null || label.isEmpty()) {
                skipped += line
                return@forEach
            }
            if (total.containsMatchIn(label)) return@forEach
            val first = label.substringBefore(' ')
            val (name, details) = if (code.matches(first)) first to label.substringAfter(' ', "").trim() else label to ""
            rows += Row(name.take(60), details.take(120), weight, exam.matches(label))
        }
        return Result(rows, skipped)
    }
}
