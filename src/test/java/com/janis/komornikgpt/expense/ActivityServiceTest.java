package com.janis.komornikgpt.expense;

import com.janis.komornikgpt.group.Group;
import com.janis.komornikgpt.group.GroupRepository;
import com.janis.komornikgpt.user.User;
import com.janis.komornikgpt.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ActivityServiceTest {
    private final ActivityRepository events = mock(ActivityRepository.class);
    private final GroupRepository groups = mock(GroupRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ExpenseRepository expenses = mock(ExpenseRepository.class);
    private final ActivityService service = new ActivityService(events, mock(ExpenseNoteRepository.class), groups, users, expenses);
    private final User author = User.builder().id(1L).name("Anna").build();
    private final User other = User.builder().id(2L).name("Adam").build();
    private final Group group = new Group();
    private final Expense expense = new Expense();

    @BeforeEach
    void setup() {
        group.setId(8L);
        group.setUsers(List.of(author, other));
        expense.setId(5L);
        expense.setDate(LocalDateTime.of(2026, 1, 1, 12, 0));
        expense.setGroup(group);
        expense.setAmount(new BigDecimal("10.55"));
        expense.setDescription("Obiad");
        expense.setPayer(author);
        ExpenseSplit share = new ExpenseSplit();
        share.setUser(other);
        share.setAmountOwed(expense.getAmount());
        expense.getSplits().add(share);
        when(users.findByUsername("anna")).thenReturn(Optional.of(author));
        when(users.findByUsername("adam")).thenReturn(Optional.of(other));
        when(groups.findByUsers_Id(1L)).thenReturn(List.of(group));
        when(groups.lockForChanges(8L)).thenReturn(Optional.of(group));
        when(events.latestIds(List.of(8L))).thenReturn(List.of(3L));
        when(events.save(any())).thenAnswer(call -> {
            Activity event = call.getArgument(0);
            ReflectionTestUtils.setField(event, "id", 3L);
            when(events.findById(3L)).thenReturn(Optional.of(event));
            when(events.recent(List.of(8L), Long.MAX_VALUE, PageRequest.of(0, 30))).thenReturn(List.of(event));
            return event;
        });
    }

    @Test
    void undoRequiresAuthorAndLatestEvent() {
        service.entry(expense, author, Activity.Kind.DELETED, ActivityDto.expense(expense));
        assertThrows(ResponseStatusException.class, () -> service.undo("adam", 3L));
        when(events.latestIds(List.of(8L))).thenReturn(List.of(4L));
        assertThrows(ResponseStatusException.class, () -> service.undo("anna", 3L));
        verifyNoInteractions(expenses);
    }

    @Test
    void restoresSharesAndKeepsAnAuditTrail() {
        service.entry(expense, author, Activity.Kind.DELETED, ActivityDto.expense(expense));
        assertTrue(service.history("anna", 8L, Long.MAX_VALUE).getFirst().undoable());
        assertTrue(service.history("anna", 9L, Long.MAX_VALUE).isEmpty());
        when(expenses.save(any())).thenAnswer(call -> call.getArgument(0));
        service.undo("anna", 3L);
        var event = service.history("anna", null, Long.MAX_VALUE).getFirst();
        assertEquals(Activity.Kind.UNDONE, event.kind());
        assertEquals(expense.getDate(), event.after().date());
        assertEquals(expense.getAmount(), event.after().people().getFirst().share());
        assertFalse(event.undoable());
    }

    @Test
    void settlementIsNotReversible() {
        var before = ActivityDto.expense(expense);
        expense.setPaid(true);
        service.entry(expense, author, Activity.Kind.SETTLED, before);
        assertThrows(ResponseStatusException.class, () -> service.undo("anna", 3L));
        verifyNoInteractions(expenses);
    }
}
