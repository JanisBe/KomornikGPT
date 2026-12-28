package com.janis.komornikgpt.expense;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record AnalyticsDto(List<Entry> entries, List<Movement> movements) {
    public record Entry(Long id, Long groupId, String title, LocalDate date, String category,
                        Currency currency, BigDecimal amount, Long payerId, String payer,
                        BigDecimal myShare, boolean paid, List<Long> participants) {
    }

    public record Movement(Long groupId, Currency currency, String month, BigDecimal change) {
    }
}
