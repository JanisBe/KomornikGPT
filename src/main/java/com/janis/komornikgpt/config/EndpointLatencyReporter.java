package com.janis.komornikgpt.config;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.server.observation.ServerRequestObservationContext;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Component
@Profile("prod")
@EnableScheduling
class EndpointLatencyReporter implements ObservationHandler<ServerRequestObservationContext> {
    private static final long WINDOW = Duration.ofMinutes(15).toNanos();
    private static final int LIMIT = 512;
    private static final int MAX_SERIES = 512;
    private final Map<Route, Window> routes = new HashMap<>();
    private final String image;

    EndpointLatencyReporter(@Value("${komornik.metrics.image:local}") String image) {
        this.image = image;
    }

    @Override
    public boolean supportsContext(Observation.Context context) {
        return context instanceof ServerRequestObservationContext;
    }

    @Override
    public void onStart(ServerRequestObservationContext context) {
        context.put(EndpointLatencyReporter.class, System.nanoTime());
    }

    @Override
    public void onStop(ServerRequestObservationContext context) {
        Long start = context.get(EndpointLatencyReporter.class);
        if (start == null || context.getResponse() == null) return;
        // Security callbacks do not pass through MVC and have no matching URI template.
        String uri = context.getPathPattern();
        var request = context.getCarrier();
        if (request == null) return;
        String path = request.getServletPath();
        if ("/login/oauth2/code/google".equals(path) || "/login/oauth2/code/github".equals(path)
                || "/login/webauthn".equals(path)) {
            uri = path;
        } else if (uri == null || !uri.startsWith("/api/")) {
            return;
        }
        record(new Route(request.getMethod(), uri, context.getResponse().getStatus()), System.nanoTime() - start);
    }

    synchronized void record(Route route, long nanos) {
        if (routes.size() >= MAX_SERIES && !routes.containsKey(route)) return;
        routes.computeIfAbsent(route, ignored -> new Window()).add(System.nanoTime(), nanos);
    }

    @Scheduled(fixedDelayString = "${komornik.metrics.report-interval:60s}")
    void report() {
        Map<Route, Summary> summaries = new HashMap<>();
        synchronized (this) {
            long now = System.nanoTime();
            routes.entrySet().removeIf(entry -> {
                Window window = entry.getValue();
                Summary summary = window.snapshot(now);
                if (summary != null) summaries.put(entry.getKey(), summary);
                return window.samples.isEmpty();
            });
        }
        if (!summaries.isEmpty()) log.info("process_counters image={} cumulative={}", image, ProcessCounters.read());
        summaries.forEach((route, s) -> log.info(
                "endpoint_latency image={} method={} uri={} status={} new_requests={} window_requests={} p50_ms={} p95_ms={} p99_ms={}",
                image, route.method(), route.uri(), route.status(), s.added(), s.size(),
                millis(s.p50()), millis(s.p95()), millis(s.p99())));
    }

    private static String millis(long nanos) {
        return String.format(Locale.ROOT, "%.3f", nanos / 1_000_000.0);
    }

    record Route(String method, String uri, int status) {}
    record Summary(long added, int size, long p50, long p95, long p99) {}
    private record Sample(long end, long nanos) {}

    static final class Window {
        private final ArrayDeque<Sample> samples = new ArrayDeque<>();
        private long added;

        void add(long now, long nanos) {
            if (samples.size() == LIMIT) samples.removeFirst();
            samples.addLast(new Sample(now, nanos));
            added++;
        }

        Summary snapshot(long now) {
            while (!samples.isEmpty() && now - samples.getFirst().end() >= WINDOW) samples.removeFirst();
            long count = added;
            added = 0;
            if (count == 0 || samples.isEmpty()) return null;
            long[] times = samples.stream().mapToLong(Sample::nanos).toArray();
            Arrays.sort(times);
            int n = times.length;
            return new Summary(count, n, times[(n - 1) / 2], times[(95 * n - 1) / 100], times[(99 * n - 1) / 100]);
        }
    }
}
