package pl.mojaszkola.app

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pl.mojaszkola.app.protocol.LibrusTimetableLesson

class LessonDayProgressTest {
    @Test fun marksAllLessonsCompletedAfterTheSchoolDay() {
        val progress = calculateTodayLessonProgress(
            listOf(
                lesson(1, "08:00", "08:45"),
                lesson(2, "09:00", "09:45"),
                lesson(3, "10:00", "10:45")
            ),
            LocalTime.of(20, 0)
        )

        assertEquals(0, progress.upcoming.size)
        assertNull(progress.inProgress)
        assertEquals(3, progress.completedCount)
        assertEquals(3, progress.scheduledCount)
    }

    @Test fun keepsAllLessonsUpcomingBeforeTheFirstLesson() {
        val progress = calculateTodayLessonProgress(
            listOf(lesson(1, "08:00", "08:45"), lesson(2, "09:00", "09:45")),
            LocalTime.of(7, 30)
        )

        assertEquals(listOf(1, 2), progress.upcoming.map { it.number })
        assertNull(progress.inProgress)
        assertEquals(0, progress.completedCount)
    }

    @Test fun separatesCompletedCurrentAndUpcomingLessons() {
        val progress = calculateTodayLessonProgress(
            listOf(
                lesson(1, "08:00", "08:45"),
                lesson(2, "09:00", "09:45"),
                lesson(3, "10:00", "10:45")
            ),
            LocalTime.of(9, 15)
        )

        assertEquals(listOf(3), progress.upcoming.map { it.number })
        assertEquals(2, progress.inProgress?.number)
        assertEquals(1, progress.completedCount)
    }

    @Test fun excludesCancelledLessonsFromDailyProgress() {
        val progress = calculateTodayLessonProgress(
            listOf(lesson(1, "08:00", "08:45"), lesson(2, "09:00", "09:45", cancelled = true)),
            LocalTime.of(20, 0)
        )

        assertEquals(1, progress.completedCount)
        assertEquals(1, progress.scheduledCount)
        assertEquals(0, progress.upcoming.size)
    }

    @Test fun keepsLessonsWithMissingTimesVisibleInsteadOfAssumingTheyEnded() {
        val progress = calculateTodayLessonProgress(
            listOf(lesson(1, "", ""), lesson(2, "09:00", "")),
            LocalTime.of(20, 0)
        )

        assertEquals(listOf(1), progress.upcoming.map { it.number })
        assertEquals(2, progress.inProgress?.number)
        assertEquals(0, progress.completedCount)
    }

    private fun lesson(
        number: Int,
        start: String,
        end: String,
        cancelled: Boolean = false
    ) = LibrusTimetableLesson(
        date = "2026-12-02",
        number = number,
        subject = "Subject $number",
        teacher = "Teacher",
        room = "101",
        start = start,
        end = end,
        cancelled = cancelled,
        substitution = false,
        originalSubject = null,
        originalTeacher = null,
        originalRoom = null
    )
}
