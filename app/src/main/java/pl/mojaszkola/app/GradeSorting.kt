package pl.mojaszkola.app

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import pl.mojaszkola.app.protocol.LibrusGrade

/**
 * Sorts grades newest-first independently of the order returned by Librus.
 * The grade date is preferred; the addition date is only a fallback.
 * Records without either usable date are kept at the end.
 */
internal fun sortGradesNewestFirst(grades: List<LibrusGrade>): List<LibrusGrade> =
    grades.sortedWith(
        compareByDescending<LibrusGrade> { grade ->
            parseGradeDate(grade.date) ?: parseGradeDate(grade.addedDate) ?: LocalDate.MIN
        }.thenByDescending { parseGradeDate(it.addedDate) ?: LocalDate.MIN }
            .thenBy { it.id }
    )

private fun parseGradeDate(raw: String): LocalDate? {
    val value = raw.trim()
    if (value.isBlank()) return null
    runCatching { LocalDate.parse(value.take(10)) }.getOrNull()?.let { return it }
    return runCatching {
        LocalDate.parse(value, DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale.ROOT))
    }.getOrNull()
}

/**
 * Sorts grades oldest-first for the subject-row table.
 * Records without a usable grade or addition date remain at the end.
 */
internal fun sortGradesOldestFirst(grades: List<LibrusGrade>): List<LibrusGrade> =
    grades.sortedWith(
        compareBy<LibrusGrade> { grade ->
            parseGradeDate(grade.date) ?: parseGradeDate(grade.addedDate) ?: LocalDate.MAX
        }.thenBy { parseGradeDate(it.addedDate) ?: LocalDate.MAX }
            .thenBy { it.id }
    )

/**
 * Returns an integer percentage only for plain numeric grades in the 0–100 range.
 * Symbolic and descriptive Librus grades intentionally remain unclassified.
 */
internal fun gradePercentage(value: String): Int? {
    val normalized = value.trim().removeSuffix("%").trim()
    if (!normalized.matches(Regex("\\d{1,3}"))) return null
    return normalized.toIntOrNull()?.takeIf { it in 0..100 }
}
