package com.janis.komornikgpt.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StaticResourcesTest {
    @Test
    void allowsBundledFontsWithoutOpeningOtherMediaOrApiPaths() {
        assertTrue(isPublicResource("/media/manrope-latin-ext-wght-normal-A3ZXZUXM.woff2"));
        assertFalse(isPublicResource("/media/receipt.pdf"));
        assertFalse(isPublicResource("/api/v1/files/example.woff2"));
    }

    private boolean isPublicResource(String path) {
        var request = new MockHttpServletRequest("GET", path);
        var builder = PathPatternRequestMatcher.withDefaults();
        return Arrays.stream(SecurityConfig.STATIC_RESOURCES)
                .anyMatch(pattern -> builder.matcher(pattern).matches(request));
    }
}
