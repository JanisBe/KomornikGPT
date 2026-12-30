package com.janis.komornikgpt.expense;

import com.janis.komornikgpt.exception.ExchangeRateUnavailableException;
import com.janis.komornikgpt.exception.UserNotFoundException;
import com.janis.komornikgpt.expense.DashboardDto.Balance;
import com.janis.komornikgpt.expense.DashboardDto.GroupBalance;
import com.janis.komornikgpt.expense.DashboardDto.Total;
import com.janis.komornikgpt.expense.DashboardDto.Transfer;
import com.janis.komornikgpt.group.Group;
import com.janis.komornikgpt.group.GroupRepository;
import com.janis.komornikgpt.user.User;
import com.janis.komornikgpt.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.stream.Collectors;

import static java.math.BigDecimal.ZERO;

@Service
@RequiredArgsConstructor
public class DashboardService {
    private final UserRepository users;
    private final GroupRepository groups;
    private final ExpenseReadRepository reads;
    private final ExpenseRepository expenses;
    private final ExpenseSettlementService settlements;
    private final NBPExchangeService rates;

    public DashboardDto load(String username, boolean pln) {
        User viewer = users.findByUsername(username).orElseThrow(() -> new UserNotFoundException("User not found"));
        var memberships = groups.findByUsers_Id(viewer.getId());
        var ids = memberships.stream().map(Group::getId).toList();
        if (ids.isEmpty()) {
            return new DashboardDto(viewer.getName(), List.of(), List.of(), List.of(), List.of(), null);
        }

        var open = reads.openBalances(ids).stream()
                .collect(Collectors.groupingBy(BalanceRow::groupId));
        var activity = expenses.findRecentForDashboard(ids, PageRequest.of(0, 8)).stream()
                .map(this::activity).toList();
        var transfers = new ArrayList<Transfer>();
        var byGroup = new ArrayList<GroupBalance>();
        var totals = new EnumMap<Currency, Total>(Currency.class);
        for (Group group : memberships) {
            var balances = new EnumMap<Currency, BigDecimal>(Currency.class);
            var unpaid = open.getOrDefault(group.getId(), List.of());
            for (Settlement payment : settlements.calculateSettlements(unpaid, false)) {
                boolean incoming = viewer.getId().equals(payment.to().getId());
                if (!incoming && !viewer.getId().equals(payment.from().getId())) continue;

                User other = incoming ? payment.from() : payment.to();
                Currency currency = payment.currency();
                BigDecimal amount = incoming ? payment.amount() : payment.amount().negate();
                transfers.add(new Transfer(group.getId(), other.getId(), other.getName(), currency, amount));
                balances.merge(currency, amount, BigDecimal::add);
                Total previous = totals.getOrDefault(currency, new Total(currency, ZERO, ZERO, ZERO));
                totals.put(currency, new Total(currency, previous.incoming().add(amount.max(ZERO)),
                        previous.outgoing().add(amount.min(ZERO).abs()), previous.net().add(amount)));
            }
            byGroup.add(new GroupBalance(group.getId(), group.getName(), balances.entrySet().stream()
                    .map(e -> new Balance(e.getKey(), e.getValue())).toList()));
        }
        var summary = List.copyOf(totals.values());
        return new DashboardDto(viewer.getName(), summary, byGroup, transfers, activity, pln ? estimate(summary) : null);
    }

    private DashboardDto.Activity activity(Expense e) {
        var time = e.getUpdatedAt() != null ? e.getUpdatedAt() : e.getCreatedAt();
        return new DashboardDto.Activity(e.getId(), e.getGroup().getId(), e.getDescription(), e.getPayer().getName(),
                e.getAmount(), e.getCurrency(), time != null ? time : e.getDate(), Boolean.TRUE.equals(e.getPaid()));
    }

    private BigDecimal estimate(List<Total> totals) {
        try {
            return totals.stream().filter(t -> t.net().signum() != 0)
                    .map(t -> rates.convertToPln(t.net(), t.currency())).reduce(ZERO, BigDecimal::add);
        } catch (ExchangeRateUnavailableException | RestClientException _) {
            // Never report a partially converted total.
            return null;
        }
    }
}
