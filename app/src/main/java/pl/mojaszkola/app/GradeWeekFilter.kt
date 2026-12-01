package pl.mojaszkola.app

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import pl.mojaszkola.app.protocol.LibrusGrade

internal data class WorkWeekRange(val start: LocalDate, val end: LocalDate)

internal fun currentWorkWeekRange(today: LocalDate): WorkWeekRange {
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return WorkWeekRange(monday, minOf(today, monday.plusDays(4)))
}

internal fun filterGradesAddedInCurrentWorkWeek(
    grades: List<LibrusGrade>,
    today: LocalDate
): List<LibrusGrade> {
    val range = currentWorkWeekRange(today)
    return grades.filter { grade ->
        val addedDate = runCatching { LocalDate.parse(grade.addedDate) }.getOrNull()
        addedDate != null && !addedDate.isBefore(range.start) && !addedDate.isAfter(range.end)
    }
}
