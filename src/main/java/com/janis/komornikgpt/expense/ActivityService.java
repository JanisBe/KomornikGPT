package com.janis.komornikgpt.expense;

import com.janis.komornikgpt.expense.Activity.Kind;
import com.janis.komornikgpt.expense.ActivityDto.State;
import com.janis.komornikgpt.group.Group;
import com.janis.komornikgpt.group.GroupRepository;
import com.janis.komornikgpt.user.User;
import com.janis.komornikgpt.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ActivityService {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final ActivityRepository events;
    private final ExpenseNoteRepository notes;
    private final GroupRepository groups;
    private final UserRepository users;
    private final ExpenseRepository expenses;

    User viewer(String username) {
        return users.findByUsername(username).orElseThrow(() -> new AccessDeniedException("Unknown account"));
    }

    public void groupChanged(Group group, User actor, State before) {
        save(group.getId(), actor, before == null ? Kind.GROUP_CREATED : Kind.GROUP_EDITED,
                null, before, ActivityDto.group(group));
    }

    long entry(Expense expense, User actor, Kind kind, State before) {
        long event = save(expense.getGroup().getId(), actor, kind, expense.getId(), before,
                kind == Kind.DELETED ? null : ActivityDto.expense(expense));
        if (kind == Kind.DELETED && !before.paid()) notes.detach(expense.getId(), event);
        return event;
    }

    private long save(Long groupId, User actor, Kind kind, Long expenseId, State before, State after) {
        // A later group operation closes the undo window for a deleted expense.
        notes.purgeRemoved(groupId);
        return events.save(new Activity(groupId, actor.getId(), ActivityDto.label(actor), kind, expenseId,
                before == null ? null : JSON.writeValueAsString(before),
                after == null ? null : JSON.writeValueAsString(after))).getId();
    }

    State read(String json) {
        return json == null ? null : JSON.readValue(json, State.class);
    }

    @Transactional(readOnly = true)
    public List<ActivityDto> history(String username, Long groupId, long cursor) {
        User user = viewer(username);
        var ids = groups.findByUsers_Id(user.getId()).stream().map(Group::getId)
                .filter(id -> groupId == null || groupId.equals(id)).toList();
        if (ids.isEmpty()) return List.of();
        var latest = Set.copyOf(events.latestIds(ids));
        return events.recent(ids, cursor, PageRequest.of(0, 30)).stream().map(a -> {
            State before = read(a.getBeforeState());
            State after = read(a.getAfterState());
            return new ActivityDto(a.getId(), a.getGroupId(), a.getActorName(), a.getOccurredAt(), a.getKind(),
                    before, after, latest.contains(a.getId()) && canUndo(a, user, before, after));
        }).toList();
    }

    private boolean canUndo(Activity a, User user, State before, State after) {
        return a.getActorId().equals(user.getId()) && switch (a.getKind()) {
            case CREATED, EDITED -> !after.paid();
            case DELETED -> !before.paid();
            default -> false;
        };
    }

    private ResponseStatusException conflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Nie można już cofnąć tej zmiany.");
    }

    @Transactional
    public void undo(String username, long id) {
        User actor = viewer(username);
        Activity a = events.findById(id).orElseThrow(this::conflict);
        Group group = groups.lockForChanges(a.getGroupId()).orElseThrow(this::conflict);
        State before = read(a.getBeforeState());
        State after = read(a.getAfterState());
        if (group.getUsers().stream().noneMatch(u -> actor.getId().equals(u.getId())) || !canUndo(a, actor, before, after)
                || !events.latestIds(List.of(group.getId())).contains(id)) throw conflict();

        Expense e = new Expense();
        if (a.getKind() != Kind.DELETED) {
            e = expenses.findById(a.getExpenseId()).orElseThrow(this::conflict);
            if (!Objects.equals(e.getGroup().getId(), group.getId()) || Boolean.TRUE.equals(e.getPaid()))
                throw conflict();
        }
        if (a.getKind() == Kind.CREATED) {
            expenses.delete(e);
            save(group.getId(), actor, Kind.UNDONE, e.getId(), after, null);
            return;
        }
        e.setGroup(group);
        e.setDescription(before.title());
        e.setAmount(before.amount());
        e.setDate(before.date());
        e.setCurrency(before.currency());
        e.setCategory(before.category());
        e.setPayer(member(group, before.payerId()));
        e.getSplits().clear();
        for (var person : before.people()) {
            var split = new ExpenseSplit();
            split.setExpense(e);
            split.setUser(member(group, person.id()));
            split.setAmountOwed(person.share());
            e.getSplits().add(split);
        }
        Expense restored = expenses.save(e);
        if (a.getKind() == Kind.DELETED) notes.restore(a.getId(), restored.getId());
        entry(restored, actor, Kind.UNDONE, after);
    }

    private User member(Group group, Long id) {
        return group.getUsers().stream().filter(u -> u.getId().equals(id)).findFirst().orElseThrow(this::conflict);
    }
}
