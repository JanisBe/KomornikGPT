package com.janis.komornikgpt.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Component
@Order(-110)
@Slf4j
public class SlowOperationTimingFilter extends OncePerRequestFilter {
    private static final ThreadLocal<Map<String, Long>> STAGES = new ThreadLocal<>();

    @Value("${komornik.timing.oauth-slow-ms:1000}")
    private long oauthThreshold;

    @Value("${komornik.timing.expense-slow-ms:750}")
    private long expenseThreshold;

    static long startJdbcTiming() {
        return STAGES.get() == null ? 0 : System.nanoTime();
    }

    static void finishJdbcTiming(String stage, long started) {
        Map<String, Long> stages = STAGES.get();
        if (stages != null && started != 0) {
            stages.merge(stage, System.nanoTime() - started, Long::sum);
        }
    }

    public static <T> T measure(String stage, Supplier<T> action) {
        Map<String, Long> stages = STAGES.get();
        if (stages == null) return action.get();
        long start = System.nanoTime();
        try {
            return action.get();
        } finally {
            stages.merge(stage, System.nanoTime() - start, Long::sum);
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        boolean oauth = path.startsWith("/login/oauth2/code/");
        boolean expense = "POST".equals(request.getMethod()) && "/api/expenses".equals(path);
        if (!oauth && !expense) {
            chain.doFilter(request, response);
            return;
        }

        ProcessCounters before = ProcessCounters.read();
        Map<String, Long> stages = new LinkedHashMap<>();
        long started = System.nanoTime();
        STAGES.set(stages);
        try {
            chain.doFilter(request, response);
        } finally {
            STAGES.remove();
            long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            if (elapsed >= (oauth ? oauthThreshold : expenseThreshold)) {
                String requestId = UUID.randomUUID().toString();
                request.setAttribute("slowOperationRequestId", requestId);
                stages.replaceAll((stage, nanos) -> TimeUnit.NANOSECONDS.toMillis(nanos));
                log.warn("Slow operation={} requestId={} elapsedMs={} stagesMs={} processDelta={}",
                        oauth ? "oauth_callback" : "create_expense", requestId, elapsed, stages,
                        ProcessCounters.read().since(before));
            }
        }
    }
}
