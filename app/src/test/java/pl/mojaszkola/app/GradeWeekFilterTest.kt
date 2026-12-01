package pl.mojaszkola.app

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.mojaszkola.app.protocol.LibrusGrade

class GradeWeekFilterTest {
    @Test fun tuesdayIncludesOnlyMondayAndTuesdayOfCurrentWeek() {
        val grades = listOf(
            grade("monday", "2026-11-30"),
            grade("tuesday", "2026-12-01"),
            grade("wednesday", "2026-12-02"),
            grade("previous-friday", "2026-11-27"),
            grade("previous-monday", "2026-11-23")
        )

        val result = filterGradesAddedInCurrentWorkWeek(grades, LocalDate.parse("2026-12-01"))

        assertEquals(listOf("monday", "tuesday"), result.map { it.id })
    }

    @Test fun saturdayIncludesGradesAddedOnSaturday() {
        val grades = listOf(
            grade("monday", "2026-12-07"),
            grade("friday", "2026-12-11"),
            grade("saturday", "2026-12-12"),
            grade("sunday", "2026-12-13"),
            grade("next-monday", "2026-12-14")
        )

        val result = filterGradesAddedInCurrentWorkWeek(grades, LocalDate.parse("2026-12-12"))

        assertEquals(listOf("monday", "friday", "saturday"), result.map { it.id })
    }

    @Test fun sundayIncludesGradesAddedOnBothWeekendDays() {
        val grades = listOf(
            grade("friday", "2026-12-11"),
            grade("saturday", "2026-12-12"),
            grade("sunday", "2026-12-13"),
            grade("next-monday", "2026-12-14")
        )

        val result = filterGradesAddedInCurrentWorkWeek(grades, LocalDate.parse("2026-12-13"))

        assertEquals(listOf("friday", "saturday", "sunday"), result.map { it.id })
    }

    @Test fun ignoresGradesWithoutAValidAddedDate() {
        val grades = listOf(grade("missing", ""), grade("invalid", "yesterday"))

        assertEquals(emptyList<LibrusGrade>(),
            filterGradesAddedInCurrentWorkWeek(grades, LocalDate.parse("2026-12-01")))
    }

    private fun grade(id: String, addedDate: String) = LibrusGrade(
        id, "5", "Math", "", "", "", "", "", addedDate = addedDate
    )
}
