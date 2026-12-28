package com.janis.komornikgpt.config;

import org.hibernate.SessionEventListener;

public class JdbcTimingListener implements SessionEventListener {
    private long connectionStart;
    private long statementStart;

    @Override
    public void jdbcConnectionAcquisitionStart() {
        connectionStart = SlowOperationTimingFilter.startJdbcTiming();
    }

    @Override
    public void jdbcConnectionAcquisitionEnd() {
        SlowOperationTimingFilter.finishJdbcTiming("jdbc_connection_acquisition", connectionStart);
    }

    @Override
    public void jdbcExecuteStatementStart() {
        statementStart = SlowOperationTimingFilter.startJdbcTiming();
    }

    @Override
    public void jdbcExecuteStatementEnd() {
        SlowOperationTimingFilter.finishJdbcTiming("jdbc_statement_execution", statementStart);
    }
}
