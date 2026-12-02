package pl.mojaszkola.app

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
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
        val dueDate = parseHomeworkDate(item.date)
        if (dueDate != null && dueDate.isBefore(today)) past += item else currentAndFuture += item
    }

    val dateComparator = Comparator<LibrusHomework> { left, right ->
        val leftDate = parseHomeworkDate(left.date)
        val rightDate = parseHomeworkDate(right.date)
        when {
            leftDate == null && rightDate == null -> 0
            leftDate == null -> 1
            rightDate == null -> -1
            nearestFirst -> leftDate.compareTo(rightDate)
            else -> rightDate.compareTo(leftDate)
        }
    }

    return HomeworkSections(
        currentAndFuture.sortedWith(dateComparator),
        past.sortedWith(dateComparator)
    )
}

/** Librus responses normally use ISO dates; tolerate the Polish display form too. */
private fun parseHomeworkDate(raw: String): LocalDate? {
    val value = raw.trim()
    if (value.isBlank()) return null
    runCatching { LocalDate.parse(value.take(10)) }.getOrNull()?.let { return it }
    return runCatching {
        LocalDate.parse(value, DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale.ROOT))
    }.getOrNull()
}
