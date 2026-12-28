package com.janis.komornikgpt.expense;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record DashboardDto(String name, List<Total> totals, List<GroupBalance> groups,
                           List<Transfer> transfers, List<Activity> activity, BigDecimal estimatedPln) {
    public record Total(Currency currency, BigDecimal incoming, BigDecimal outgoing, BigDecimal net) {
    }

    public record Balance(Currency currency, BigDecimal amount) {
    }

    public record GroupBalance(Long id, String name, List<Balance> balances) {
    }

    public record Transfer(Long groupId, Long personId, String name, Currency currency, BigDecimal amount) {
    }

    public record Activity(Long id, Long groupId, String description, String payer, BigDecimal amount,
                           Currency currency, LocalDateTime time, boolean paid) {
    }
}
