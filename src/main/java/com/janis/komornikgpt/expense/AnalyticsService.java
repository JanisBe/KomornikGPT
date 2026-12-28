package com.janis.komornikgpt.expense;

import com.janis.komornikgpt.group.Group;
import com.janis.komornikgpt.group.GroupRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AnalyticsService {
    private final GroupRepository groups;
    private final ExpenseRepository expenses;
    private final ActivityRepository events;
    private final ActivityService activity;

    @Transactional(readOnly = true)
    public AnalyticsDto load(String username) {
        Long userId = activity.viewer(username).getId();
        var ids = groups.findByUsers_Id(userId).stream().map(Group::getId).toList();
        if (ids.isEmpty()) return new AnalyticsDto(List.of(), List.of());

        var entries = expenses.forAnalytics(ids).stream().map(e -> {
            var shares = e.getSplits().stream().filter(s -> userId.equals(s.getUser().getId()))
                    .map(ExpenseSplit::getAmountOwed).reduce(BigDecimal.ZERO, BigDecimal::add);
            var category = e.getCategory() == null ? ExpenseCategory.NO_CATEGORY_GENERAL : e.getCategory();
            return new AnalyticsDto.Entry(e.getId(), e.getGroup().getId(), e.getDescription(),
                    (e.getDate() == null ? e.getCreatedAt() : e.getDate()).toLocalDate(), category.getSubCategory(),
                    e.getCurrency(), e.getAmount(), e.getPayer().getId(), ActivityDto.label(e.getPayer()), shares,
                    Boolean.TRUE.equals(e.getPaid()), e.getSplits().stream()
                    .filter(s -> s.getAmountOwed().signum() > 0).map(s -> s.getUser().getId()).toList());
        }).toList();

        Map<Period, BigDecimal> changes = new HashMap<>();
        for (Activity event : events.findByGroupIdInAndExpenseIdIsNotNull(ids)) {
            String month = YearMonth.from(event.getOccurredAt().atZone(ZoneId.systemDefault())).toString();
            addChange(changes, event.getGroupId(), month, userId, activity.read(event.getBeforeState()), -1);
            addChange(changes, event.getGroupId(), month, userId, activity.read(event.getAfterState()), 1);
        }
        var movements = new ArrayList<AnalyticsDto.Movement>();
        changes.forEach((key, delta) -> movements.add(new AnalyticsDto.Movement(key.groupId(), key.currency(), key.month(), delta)));
        return new AnalyticsDto(entries, movements);
    }

    private void addChange(Map<Period, BigDecimal> changes, Long group, String month, Long user,
                           ActivityDto.State state, int sign) {
        if (state == null || state.paid()) return;
        BigDecimal net = user.equals(state.payerId()) ? state.amount() : BigDecimal.ZERO;
        for (var participant : state.people()) {
            if (user.equals(participant.id())) net = net.subtract(participant.share());
        }
        changes.merge(new Period(group, state.currency(), month), sign < 0 ? net.negate() : net, BigDecimal::add);
    }

    private record Period(Long groupId, Currency currency, String month) {
    }
}
