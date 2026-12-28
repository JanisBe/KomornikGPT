package com.janis.komornikgpt.expense;

import com.janis.komornikgpt.expense.CategoryPreferenceRepository.Example;
import com.janis.komornikgpt.expense.CategoryPreferenceRepository.Preference;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static com.janis.komornikgpt.expense.ExpenseCategory.FOOD_GROCERIES;
import static com.janis.komornikgpt.expense.ExpenseCategory.FOOD_OTHER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CategoryPreferenceServiceTest {
    private final Instant now = Instant.parse("2026-12-01T10:00:00Z");
    private final Example groceries = new Example("ŻABKA 28.12", FOOD_GROCERIES, now, false);
    private final Example other = new Example("zabka", FOOD_OTHER, now, false);

    @Test
    void combinesNormalizedNamesAndCountsChoices() {
        var entry = CategoryPreferenceService.rank(List.of(groceries, groceries, groceries, groceries, other),
                List.of(), now).getFirst();
        assertEquals("zabka", entry.name());
        assertEquals(4, entry.count());
        assertEquals(new CategoryPreferenceService.Choice(FOOD_GROCERIES, 80), entry.choices().getFirst());
    }

    @Test
    void givesMoreWeightToNewChoicesAndDoesNotCountLegacyPayersAsAuthors() {
        var old = new Example("Żabka", FOOD_OTHER, now.minus(365, ChronoUnit.DAYS), false);
        var legacy = new Example("Żabka", FOOD_GROCERIES, now, true);
        var entry = CategoryPreferenceService.rank(List.of(old, old, groceries, legacy), List.of(), now).getFirst();
        assertEquals(FOOD_GROCERIES, entry.choices().getFirst().category());
        assertEquals(1, entry.count());
    }

    @Test
    void rulesOverrideHistoryAndForgettingStillAllowsNewChoices() {
        var rule = new Preference("zabka", FOOD_OTHER, null);
        var entry = CategoryPreferenceService.rank(List.of(groceries), List.of(rule), now).getFirst();
        assertTrue(entry.rule());
        assertEquals(FOOD_OTHER, entry.choices().getFirst().category());
        var cutoff = new Preference("zabka", null, now);
        assertTrue(CategoryPreferenceService.rank(List.of(groceries), List.of(cutoff), now).isEmpty());
        var next = new Example("Żabka", FOOD_OTHER, now.plusSeconds(5), false);
        var fresh = CategoryPreferenceService.rank(List.of(groceries, next), List.of(cutoff), now.plusSeconds(10));
        assertEquals(1, fresh.getFirst().count());
        assertEquals(100, fresh.getFirst().choices().getFirst().percent());
    }
}
