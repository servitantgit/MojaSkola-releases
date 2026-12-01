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
    today: LocalDate = LocalDate.now()
): HomeworkSections {
    val past = mutableListOf<LibrusHomework>()
    val currentAndFuture = mutableListOf<LibrusHomework>()
    items.forEach { item ->
        val dueDate = runCatching { LocalDate.parse(item.date.take(10)) }.getOrNull()
        if (dueDate != null && dueDate.isBefore(today)) past += item else currentAndFuture += item
    }
    val newestFirst: (LibrusHomework) -> Pair<Boolean, String> = { it.date.isBlank() to it.date }
    val sortNewestFirst = compareBy<LibrusHomework> { newestFirst(it).first }
        .thenByDescending { newestFirst(it).second }
    return HomeworkSections(
        currentAndFuture.sortedWith(sortNewestFirst),
        past.sortedWith(sortNewestFirst)
    )
}
