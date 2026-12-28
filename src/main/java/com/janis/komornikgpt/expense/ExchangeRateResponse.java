package com.janis.komornikgpt.expense;

import java.util.List;

public record ExchangeRateResponse(
        String table,
        String currency,
        String code,
        List<Rate> rates
) {
}
