package pl.mojaszkola.app

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.mojaszkola.app.protocol.LibrusHomework

class HomeworkListPresentationTest {
    @Test fun hidesPastItemsFromDefaultListAndKeepsTodayAndFuture() {
        val sections = splitHomeworkItems(
            listOf(
                LibrusHomework("old", "Math", "Old task", "2026-11-30", ""),
                LibrusHomework("today", "Math", "Today task", "2026-12-01", ""),
                LibrusHomework("future", "Math", "Future task", "2026-12-05", "")
            ),
            LocalDate.parse("2026-12-01")
        )
        assertEquals(listOf("future", "today"), sections.currentAndFuture.map { it.id })
        assertEquals(listOf("old"), sections.past.map { it.id })
    }

    @Test fun undatedItemsRemainVisibleAndSortAfterDatedItems() {
        val sections = splitHomeworkItems(
            listOf(
                LibrusHomework("undated", "Math", "No date", "", ""),
                LibrusHomework("later", "Math", "Later", "2026-12-10", ""),
                LibrusHomework("earlier", "Math", "Earlier", "2026-12-03", "")
            ),
            LocalDate.parse("2026-12-01")
        )
        assertEquals(listOf("later", "earlier", "undated"), sections.currentAndFuture.map { it.id })
        assertEquals(emptyList<String>(), sections.past.map { it.id })
    }

    @Test fun malformedDatesAreNotSilentlyHidden() {
        val sections = splitHomeworkItems(
            listOf(LibrusHomework("invalid", "Math", "Invalid date", "not-a-date", "")),
            LocalDate.parse("2026-12-01")
        )
        assertEquals(listOf("invalid"), sections.currentAndFuture.map { it.id })
        assertEquals(emptyList<String>(), sections.past)
    }
}
