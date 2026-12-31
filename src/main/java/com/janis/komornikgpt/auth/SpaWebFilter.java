package com.janis.komornikgpt.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class SpaWebFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();

        // Angular validates these files byte-for-byte. In particular, Cloudflare must not
        // inject its per-request JavaScript into the index fetched by the service worker.
        if (path.equals("/index.html") || path.equals("/ngsw.json") || path.equals("/ngsw-worker.js")) {
            response.setHeader("Cache-Control", "private, no-cache, no-transform");
        }

        // Don't forward API, WebAuthn, OAuth2, Actuator, or requests for files (containing a dot)
        if (!path.startsWith("/api") &&
                !path.startsWith("/webauthn") &&
                !path.startsWith("/login/webauthn") &&
                !path.startsWith("/oauth2") &&
                !path.startsWith("/actuator") &&
                !path.startsWith("/v3/api-docs") &&
                !path.startsWith("/swagger-ui") &&
                !path.startsWith("/login/oauth2") &&
                !path.contains(".")) {
            request.getRequestDispatcher("/index.html").forward(request, response);
            return;
        }

        filterChain.doFilter(request, response);
    }
}
