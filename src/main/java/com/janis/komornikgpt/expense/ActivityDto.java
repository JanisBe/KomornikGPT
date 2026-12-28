package com.janis.komornikgpt.expense;

import com.janis.komornikgpt.group.Group;
import com.janis.komornikgpt.user.User;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

public record ActivityDto(Long id, Long groupId, String actor, Instant time, Activity.Kind kind,
                          State before, State after, boolean undoable) {
    static String label(User u) {
        return u.getName() == null || u.getName().isBlank() ? u.getUsername() : u.getName();
    }

    public static State group(Group g) {
        return new State(g.getName(), null, g.getDefaultCurrency(), null, null, null, null, false,
                g.getUsers().stream().map(u -> new Participant(u.getId(), label(u), null)).toList(),
                g.getDescription(), g.isPublic(), List.copyOf(g.getCurrencies()));
    }

    static State expense(Expense e) {
        return new State(e.getDescription(), e.getAmount(), e.getCurrency(), e.getDate(),
                e.getPayer().getId(), label(e.getPayer()), e.getCategory(), Boolean.TRUE.equals(e.getPaid()),
                e.getSplits().stream().map(s -> new Participant(s.getUser().getId(), label(s.getUser()), s.getAmountOwed())).toList(),
                null, null, null);
    }

    public record Participant(Long id, String name, BigDecimal share) {
    }

    public record State(String title, BigDecimal amount, Currency currency, LocalDateTime date,
                        Long payerId, String payer, ExpenseCategory category, boolean paid,
                        List<Participant> people, String description, Boolean visible, List<Currency> currencies) {
        State withoutPayment() {
            return new State(title, amount, currency, date, payerId, payer, category, false, people, null, null, null);
        }
    }
}
