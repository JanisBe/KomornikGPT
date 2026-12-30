package com.janis.komornikgpt.expense;

import com.janis.komornikgpt.user.User;

import java.math.BigDecimal;

public record BalanceRow(Long groupId, Currency currency, User user, BigDecimal amount) {
}
