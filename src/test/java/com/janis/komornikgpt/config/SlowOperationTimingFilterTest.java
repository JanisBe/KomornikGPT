package com.janis.komornikgpt.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class SlowOperationTimingFilterTest {

    @Test
    void logsOnlySlowTrackedRequestsAndKeepsQueryParametersOut(CapturedOutput output) throws Exception {
        var filter = new SlowOperationTimingFilter();
        ReflectionTestUtils.setField(filter, "oauthThreshold", 0L);
        ReflectionTestUtils.setField(filter, "expenseThreshold", Long.MAX_VALUE);
        var callback = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        callback.setQueryString("code=private-code&state=private-state");

        filter.doFilter(callback, new MockHttpServletResponse(), (request, response) -> {
            SlowOperationTimingFilter.measure("provider_token_exchange", () -> "private-token");
            var jdbc = new JdbcTimingListener();
            SlowOperationTimingFilter.measure("account_lookup", () -> {
                jdbc.jdbcConnectionAcquisitionStart();
                jdbc.jdbcConnectionAcquisitionEnd();
                jdbc.jdbcExecuteStatementStart();
                jdbc.jdbcExecuteStatementEnd();
                return null;
            });
        });
        var expense = new MockHttpServletRequest("POST", "/api/expenses");
        filter.doFilter(expense, new MockHttpServletResponse(), (request, response) ->
                SlowOperationTimingFilter.measure("membership", () -> true));

        assertThat(callback.getAttribute("slowOperationRequestId")).isInstanceOf(String.class);
        assertThat(expense.getAttribute("slowOperationRequestId")).isNull();
        assertThat(output.getAll())
                .contains("operation=oauth_callback requestId=" + callback.getAttribute("slowOperationRequestId"),
                        "provider_token_exchange=", "account_lookup=", "jdbc_connection_acquisition=",
                        "jdbc_statement_execution=")
                .doesNotContain("private-code", "private-state", "private-token", "operation=create_expense");
    }
}
