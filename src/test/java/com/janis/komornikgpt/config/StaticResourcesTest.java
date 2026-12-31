package com.janis.komornikgpt.config;

import com.janis.komornikgpt.auth.SpaWebFilter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class StaticResourcesTest {
    @ParameterizedTest
    @ValueSource(strings = {"/index.html", "/ngsw.json", "/ngsw-worker.js"})
    void preservesServiceWorkerResourcesThroughProxies(String path) throws Exception {
        assertTrue(isPublicResource(path));
        var request = new MockHttpServletRequest("GET", path);
        request.setQueryString("ngsw-cache-bust=1");
        var response = new MockHttpServletResponse();
        new SpaWebFilter().doFilter(request, response, new MockFilterChain());
        assertEquals("private, no-cache, no-transform", response.getHeader("Cache-Control"));
    }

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
