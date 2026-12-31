package com.janis.komornikgpt.android

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class EntryToolsTest {
    @Test
    fun polishAmount() {
        val result = parseQuick("Pizza 22,50 EUR wczoraj", listOf("PLN", "EUR"), "PLN")!!
        assertEquals("Pizza", result.name)
        assertEquals("22.50", result.amount.toPlainString())
        assertEquals("EUR", result.currency)
        assertEquals(1L, result.daysAgo)
    }

    @Test
    fun invalidInput() {
        for (text in listOf("Pizza 0", "Pizza -3", "Pizza 15 EUR", "Pizza", "15"))
            assertNull(parseQuick(text, listOf("PLN"), "PLN"))
    }

    @Test
    fun normalizationAndTypos() {
        assertEquals("zolty ser", normalized(" Żółty  ser!"))
        assertTrue(near("biedronk", "biedronka"))
        assertFalse(near("kawa", "kasa"))
    }

    @Test
    fun categoryFallbackAndDistance() {
        assertEquals("FOOD_GROCERIES", guessCategory(normalized("Zakupy w Żabce")))
        assertEquals("FOOD_RESTAURANT", guessCategory(normalized("Kolacja")))
        assertTrue(near("biedronka", "biedornka"))
        assertFalse(near("biedronka", "piaskownica"))
    }

    @Test
    fun filterPanelCountsOnlyChangesFromTheCurrentScreenDefaults() {
        val mine = Filters(by = "Grupa")
        assertEquals(0, mine.copy(query = "ser").activeCount(mine))
        val draft = mine.copy(person = "Ala", currency = "EUR", by = "Dzień", order = "Kwota ↑")
        assertEquals(4, draft.activeCount(mine))
        assertEquals(1, mine.activeCount(Filters()))
        assertFalse(draft.copy(from = "2026-01-03").invalidDates)
        assertFalse(draft.copy(from = "2026-01-03", until = "2026-01-03").invalidDates)
        assertTrue(draft.copy(from = "2026-01-04", until = "2026-01-03").invalidDates)
    }

    @Test
    fun filtersAndSorting() {
        val item = Expense(
            1, "Żółty ser", "10.25".toBigDecimal(), "PLN", LocalDateTime.parse("2026-01-03T15:00"),
            "Jan", false, 1, "FOOD_OTHER", listOf(ExpenseShare(2, "Ala", "5".toBigDecimal()))
        )
        val rows = listOf(item, item.copy(id = 2, date = item.date.plusMonths(1), amount = "9.00".toBigDecimal()))
        assertEquals(listOf(item), Filters(query = "zolty", person = "Ala", until = "2026-01-03").apply(rows))
        assertEquals(2L, Filters(order = "Kwota ↑").apply(rows).first().id)
        assertEquals(2, Filters().sections(rows).size)
        assertTrue(Filters(currency = "EUR").apply(rows).isEmpty())
        val draft = Filters(query = "zolty", category = "FOOD_OTHER", person = "Ala", from = "2026-02-01")
        assertEquals(listOf(rows.last()), draft.matching(rows))
        assertEquals(draft.apply(rows).size, draft.matching(rows).size)
    }

    @Test
    fun quickEntryDefaults() {
        val home = Group(1, "Dom", "", "PLN", emptyList(), listOf("PLN"), 1, false, "")
        val trip = home.copy(id = 2, name = "Wyjazd")
        val groups = listOf(home, trip)
        val text = "biedronka 100"
        assertEquals(home, quickGroup(text, listOf(home)))
        assertEquals(trip, quickGroup(text, groups, setOf(2L)))
        assertEquals(home, quickGroup("Dom $text", groups, setOf(2L)))
        assertNull(quickGroup(text, groups))
        assertNull(quickGroup(text, groups, setOf(1L, 2L)))
        assertNull(quickGroup("#Inna $text", groups, setOf(2L)))
    }

    @Test
    fun quickSplitAndDate() {
        val group = Group(
            1, "Weekend", "", "PLN", listOf(Member(1, "Ala", "", ""), Member(2, "Jan", "", "")),
            listOf("PLN"), 1, false, ""
        )
        assertEquals(group, quickGroup("Weekend obiad 20", listOf(group)))
        assertNull(quickGroup("Weekend obiad 20", listOf(group, group.copy(id = 2))))
        val today = java.time.LocalDate.parse("2026-12-29")
        val split = parseGroupEntry("Weekend Jan zapłacił 45zł za obiad dla Alę i siebie 28.12.2026", group, 1, today)!!
        assertEquals(2L, split.payer)
        assertEquals(setOf(1L, 2L), split.people)
        assertEquals("obiad", split.entry.name)
        assertEquals(1L, split.entry.daysAgo)
        assertNull(parseGroupEntry("Obiad 20 dla Tomka", group, 1, today))
    }
}
