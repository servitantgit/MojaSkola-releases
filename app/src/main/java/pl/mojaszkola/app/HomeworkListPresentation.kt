package pl.mojaszkola.app

import java.time.LocalDate
import pl.mojaszkola.app.protocol.LibrusHomework

internal data class HomeworkSections(
    val currentAndFuture: List<LibrusHomework>,
    val past: List<LibrusHomework>
)

/** Keeps undated records visible, matching FSC's conservative date handling. */
internal fun splitHomeworkItems(
    items: List<LibrusHomework>,
    today: LocalDate = LocalDate.now(),
    nearestFirst: Boolean = false
): HomeworkSections {
    val past = mutableListOf<LibrusHomework>()
    val currentAndFuture = mutableListOf<LibrusHomework>()
    items.forEach { item ->
        val dueDate = runCatching { LocalDate.parse(item.date.take(10)) }.getOrNull()
        if (dueDate != null && dueDate.isBefore(today)) past += item else currentAndFuture += item
    }
    val sortByDate = compareBy<LibrusHomework> { it.date.isBlank() }
        .thenComparator { left, right ->
            if (nearestFirst) left.date.compareTo(right.date)
            else right.date.compareTo(left.date)
        }
    return HomeworkSections(
        currentAndFuture.sortedWith(sortByDate),
        past.sortedWith(sortByDate)
    )
}
