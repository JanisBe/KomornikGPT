package com.janis.komornikgpt.expense;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CategoryPreferenceJsonTest {
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void acceptsPartialUpdatesFromWebAndAndroid() {
        var rule = mapper.readValue("""
                {"name":"obiad","category":"FOOD_RESTAURANT"}
                """, CategoryPreferenceRestController.Update.class);
        assertEquals(ExpenseCategory.FOOD_RESTAURANT, rule.category());
        assertNull(rule.forget());
        var settings = mapper.readValue("""
                {"automatic":false}
                """, CategoryPreferenceRestController.Update.class);
        assertEquals(Boolean.FALSE, settings.automatic());
        assertNull(settings.forget());
        var deletion = mapper.readValue("""
                {"name":"obiad","forget":true}
                """, CategoryPreferenceRestController.Update.class);
        assertEquals(Boolean.TRUE, deletion.forget());
    }
}
