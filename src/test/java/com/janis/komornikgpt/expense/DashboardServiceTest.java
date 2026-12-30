package com.janis.komornikgpt.expense;

import com.janis.komornikgpt.exception.ExchangeRateUnavailableException;
import com.janis.komornikgpt.group.Group;
import com.janis.komornikgpt.group.GroupRepository;
import com.janis.komornikgpt.user.User;
import com.janis.komornikgpt.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DashboardServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final GroupRepository groups = mock(GroupRepository.class);
    private final ExpenseReadRepository reads = mock(ExpenseReadRepository.class);
    private final ExpenseRepository expenses = mock(ExpenseRepository.class);
    private final NBPExchangeService rates = mock(NBPExchangeService.class);
    private final DashboardService service = new DashboardService(users, groups, reads, expenses,
            new ExpenseSettlementService(reads, expenses, rates), rates);
    private final User me = User.builder().id(1L).name("Ala").build();
    private final User other = User.builder().id(2L).name("Ala").build();

    @BeforeEach
    void setup() {
        when(users.findByUsername("ala")).thenReturn(Optional.of(me));
    }

    @Test
    void emptyMembershipDoesNotQueryExpenses() {
        assertTrue(service.load("ala", false).groups().isEmpty());
        verifyNoInteractions(reads, expenses, rates);
    }

    @Test
    void keepsOppositeDebtsInDifferentGroupsAndCurrenciesSeparate() {
        var a = group(10L);
        var b = group(20L);
        var ids = List.of(10L, 20L);
        when(groups.findByUsers_Id(1L)).thenReturn(List.of(a, b));
        when(reads.openBalances(ids)).thenReturn(List.of(
                new BalanceRow(10L, Currency.PLN, me, new BigDecimal("80.05")),
                new BalanceRow(10L, Currency.PLN, other, new BigDecimal("-80.05")),
                new BalanceRow(20L, Currency.PLN, other, new BigDecimal("20.10")),
                new BalanceRow(20L, Currency.PLN, me, new BigDecimal("-20.10")),
                new BalanceRow(20L, Currency.EUR, other, new BigDecimal("10.00")),
                new BalanceRow(20L, Currency.EUR, me, new BigDecimal("-10.00"))));
        Expense paid = expense(a, me, other, "100.00", Currency.PLN);
        paid.setPaid(true);
        when(expenses.findRecentForDashboard(ids, PageRequest.of(0, 8))).thenReturn(List.of(paid));

        var data = service.load("ala", false);
        assertEquals(2, data.totals().size());
        assertTrue(data.totals().contains(new DashboardDto.Total(Currency.PLN,
                new BigDecimal("80.05"), new BigDecimal("20.10"), new BigDecimal("59.95"))));
        assertEquals(3, data.transfers().size());
        assertTrue(data.transfers().stream().allMatch(t -> t.personId().equals(2L)));
        assertTrue(data.activity().getFirst().paid());
        verifyNoInteractions(rates);

        when(rates.convertToPln(new BigDecimal("59.95"), Currency.PLN)).thenReturn(new BigDecimal("59.95"));
        when(rates.convertToPln(new BigDecimal("-10.00"), Currency.EUR))
                .thenReturn(new BigDecimal("-43.00")).thenThrow(new ExchangeRateUnavailableException("offline"));
        assertEquals(new BigDecimal("16.95"), service.load("ala", true).estimatedPln());
        assertNull(service.load("ala", true).estimatedPln());
    }

    private Group group(Long id) {
        Group g = new Group();
        g.setId(id);
        return g;
    }

    private Expense expense(Group g, User payer, User debtor, String amount, Currency currency) {
        Expense e = new Expense();
        e.setGroup(g);
        e.setPayer(payer);
        e.setAmount(new BigDecimal(amount));
        e.setCurrency(currency);
        ExpenseSplit split = new ExpenseSplit();
        split.setUser(debtor);
        split.setAmountOwed(e.getAmount());
        e.getSplits().add(split);
        return e;
    }
}
