package com.janis.komornikgpt.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.server.observation.ServerRequestObservationContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class EndpointLatencyReporterTest {
    @Test
    void repeatedSnapshotsKeepValuesUntilTheyExpire() {
        var window = new EndpointLatencyReporter.Window();
        window.add(0, 4000);
        assertThat(window.snapshot(1).p50()).isEqualTo(4000);
        assertThat(window.snapshot(2)).isNull();
        long minute = Duration.ofMinutes(1).toNanos();
        window.add(4 * minute, 100);
        assertThat(window.snapshot(5 * minute)).isEqualTo(new EndpointLatencyReporter.Summary(1, 2, 100, 4000, 4000));
        window.add(15 * minute, 200);
        assertThat(window.snapshot(15 * minute)).isEqualTo(new EndpointLatencyReporter.Summary(1, 2, 100, 200, 200));
    }

    @Test
    void computesNearestRanksAndBoundsHistory() {
        var window = new EndpointLatencyReporter.Window();
        for (int i = 100; i > 0; i--) window.add(0, i);
        assertThat(window.snapshot(1)).isEqualTo(new EndpointLatencyReporter.Summary(100, 100, 50, 95, 99));
        for (int i = 0; i < 600; i++) window.add(2, 7);
        assertThat(window.snapshot(3)).isEqualTo(new EndpointLatencyReporter.Summary(600, 512, 7, 7, 7));
    }

    @Test
    void recordsSecurityCallbackWithoutQueryString(CapturedOutput output) {
        var reporter = new EndpointLatencyReporter("test");
        var request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        request.setServletPath("/login/oauth2/code/google");
        request.setQueryString("code=secret");
        var response = new MockHttpServletResponse();
        response.setStatus(302);
        var context = new ServerRequestObservationContext(request, response);
        reporter.onStart(context);
        reporter.onStop(context);
        reporter.report();
        assertThat(output.getAll()).contains("uri=/login/oauth2/code/google status=302", "window_requests=1")
                .doesNotContain("code=secret");
    }
}
