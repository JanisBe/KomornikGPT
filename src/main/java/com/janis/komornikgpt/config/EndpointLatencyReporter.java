package com.janis.komornikgpt.config;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.distribution.ValueAtPercentile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@Profile("prod")
@EnableScheduling
class EndpointLatencyReporter {
    private final MeterRegistry registry;
    private final String image;
    private final Map<Meter.Id, Long> counts = new HashMap<>();

    EndpointLatencyReporter(MeterRegistry registry, @Value("${komornik.metrics.image:local}") String image) {
        this.registry = registry;
        this.image = image;
    }

    @Scheduled(fixedDelayString = "${komornik.metrics.report-interval:60s}")
    void report() {
        registry.find("http.server.requests").timers().forEach(this::reportTimer);
    }

    private void reportTimer(Timer timer) {
        var id = timer.getId();
        String uri = id.getTag("uri");
        if (uri == null || !(uri.startsWith("/api/") || uri.startsWith("/login/"))) return;
        long previous = counts.getOrDefault(id, 0L);
        if (timer.count() == previous) return;

        var snapshot = timer.takeSnapshot();
        var values = snapshot.percentileValues();
        if (values.length == 0) return;
        counts.put(id, snapshot.count());
        log.info("endpoint_latency image={} method={} uri={} status={} error={} new_requests={} total_requests={} p50_ms={} p95_ms={} p99_ms={}",
                image, id.getTag("method"), uri, id.getTag("status"), id.getTag("error"),
                snapshot.count() - previous, snapshot.count(),
                millis(values, 0.50), millis(values, 0.95), millis(values, 0.99));
    }

    private static String millis(ValueAtPercentile[] values, double percentile) {
        for (var value : values) {
            if (value.percentile() == percentile) {
                return String.format(Locale.ROOT, "%.2f", value.value(TimeUnit.MILLISECONDS));
            }
        }
        return "NA";
    }
}
