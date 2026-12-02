package pl.mojaszkola.app

import java.time.LocalTime
import pl.mojaszkola.app.protocol.LibrusTimetableLesson

internal data class TodayLessonProgress(
    val upcoming: List<LibrusTimetableLesson>,
    val inProgress: LibrusTimetableLesson?,
    val completedCount: Int,
    val scheduledCount: Int
)

internal fun calculateTodayLessonProgress(
    lessons: List<LibrusTimetableLesson>,
    now: LocalTime
): TodayLessonProgress {
    val upcoming = mutableListOf<LibrusTimetableLesson>()
    var inProgress: LibrusTimetableLesson? = null
    var completedCount = 0
    val scheduled = lessons.filterNot { it.cancelled }

    scheduled.forEach { lesson ->
        val start = lesson.start.toLessonTime()
        val end = lesson.end.toLessonTime()
        when {
            end != null && !now.isBefore(end) -> completedCount++
            start != null && now.isBefore(start) -> upcoming += lesson
            start != null -> if (inProgress == null) inProgress = lesson
            else -> upcoming += lesson
        }
    }

    return TodayLessonProgress(
        upcoming = upcoming.sortedWith(compareBy({ it.start.toLessonTime() ?: LocalTime.MAX }, { it.number ?: Int.MAX_VALUE })),
        inProgress = inProgress,
        completedCount = completedCount,
        scheduledCount = scheduled.size
    )
}

private fun String.toLessonTime(): LocalTime? =
    takeIf { it.isNotBlank() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
