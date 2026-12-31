package com.janis.komornikgpt.group;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GroupPreferenceDtoTest {
    @Test
    void acceptsSupportedIconsAndPreservesPreferences() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var preference = new GroupPreference(1L, 2L);
            for (String icon : ("groups home flight restaurant directions_car pets sports_soccer celebration work favorite "
                    + "family baby school shopping coffee beer music movie games fitness "
                    + "bike mountains camping beach sailing train hotel garden renovation savings").split(" ")) {
                var dto = new GroupPreferenceDto(2L, true, false, icon, "violet");
                assertTrue(validator.validate(dto).isEmpty(), icon);
                preference.update(dto);
                assertEquals(dto, GroupPreferenceDto.from(preference));
            }
            assertFalse(validator.validate(new GroupPreferenceDto(2L, false, false, "unknown", "blue")).isEmpty());
            assertFalse(validator.validate(new GroupPreferenceDto(2L, false, false, "bike", "unknown")).isEmpty());
        }
    }
}
