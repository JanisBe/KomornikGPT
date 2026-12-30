package com.janis.komornikgpt.expense;

import com.janis.komornikgpt.exception.GroupNotFoundException;
import com.janis.komornikgpt.exception.ResourceNotFoundException;
import com.janis.komornikgpt.exception.UserNotFoundException;
import com.janis.komornikgpt.group.Group;
import com.janis.komornikgpt.group.GroupDto;
import com.janis.komornikgpt.group.GroupRepository;
import com.janis.komornikgpt.group.GroupService;
import com.janis.komornikgpt.user.User;
import com.janis.komornikgpt.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.janis.komornikgpt.config.SlowOperationTimingFilter.measure;

@Service
@RequiredArgsConstructor
public class ExpenseService {
    private static final String USER_NOT_FOUND_PREFIX = "User not found with id: ";
    private static final String EXPENSE_NOT_FOUND = "Expense not found";

    private final ExpenseRepository expenseRepository;
    private final UserRepository userRepository;
    private final GroupRepository groupRepository;
    private final GroupService groupService;
    private final NBPExchangeService nbpExchangeService;
    private final ActivityService activity;
    private final ExpenseNoteService notes;
    private final ExpenseSettlementService settlements;

    @Transactional(readOnly = true)
    public boolean similar(CreateExpenseRequest request, Principal principal) {
        if (!groupService.isUserMemberOfGroup(principal.getName(), request.groupId())) {
            throw new AccessDeniedException("Not a member");
        }
        LocalDateTime start = request.date().toLocalDate().atStartOfDay();
        return expenseRepository.countSimilar(request.groupId(), request.payerId(), request.description(),
                request.amount(), request.currency(), start, start.plusDays(1)) > 0;
    }

    @Transactional(rollbackFor = java.io.IOException.class)
    public Expense createWithNote(CreateExpenseRequest request, Principal principal, String body,
                                  org.springframework.web.multipart.MultipartFile file) throws java.io.IOException {
        Expense expense = createExpenseInTransaction(request, principal);
        notes.add(expense.getId(), principal.getName(), body, file);
        return expense;
    }

    private Group lockGroup(Long id, Principal principal) {
        if (id == null) throw new ResourceNotFoundException(EXPENSE_NOT_FOUND);
        Group group = groupRepository.lockForChanges(id)
                .orElseThrow(() -> new GroupNotFoundException("Group not found"));
        if (!groupService.isUserMemberOfGroup(principal.getName(), id)) {
            throw new AccessDeniedException("Not a member");
        }
        return group;
    }

    @Transactional
    public void settleGroup(Long groupId, Principal principal) {
        lockGroup(groupId, principal);
        User actor = activity.viewer(principal.getName());
        for (Expense expense : settlements.settleGroup(groupId)) {
            var paid = ActivityDto.expense(expense);
            activity.entry(expense, actor, Activity.Kind.SETTLED, paid.withoutPayment());
        }
    }

    @Transactional
    public Expense createExpense(CreateExpenseRequest request, Principal principal) {
        return createExpenseInTransaction(request, principal);
    }

    private Expense createExpenseInTransaction(CreateExpenseRequest request, Principal principal) {
        Group group = measure("membership", () -> lockGroup(request.groupId(), principal));

        User payer = measure("payer_lookup", () -> userRepository.findById(request.payerId()))
                .orElseThrow(
                        () -> new UserNotFoundException(USER_NOT_FOUND_PREFIX + request.payerId()));

        Expense expense = new Expense();
        expense.setDescription(request.description());
        expense.setAmount(request.amount());
        expense.setCurrency(request.currency());
        expense.setDate(request.date());
        expense.setPayer(payer);
        expense.setCategory(request.category());
        expense.setGroup(group);
        measure("split_assignment", () -> {
            assignSplits(request, expense);
            return null;
        });

        Expense saved = measure("repository_save", () -> expenseRepository.save(expense));
        activity.entry(saved, activity.viewer(principal.getName()), Activity.Kind.CREATED, null);
        return saved;
    }

    private void assignSplits(SplitContainer request, Expense expense) {
        request.splits().forEach(splitDto -> {
            ExpenseSplit split = new ExpenseSplit();
            split.setUser(userRepository.findById(splitDto.userId())
                    .orElseThrow(() -> new UserNotFoundException(USER_NOT_FOUND_PREFIX + splitDto.userId())));
            split.setAmountOwed(splitDto.amountOwed());
            split.setExpense(expense);
            expense.getSplits().add(split);
        });
    }

    @Transactional
    public long deleteExpense(Long id, Principal principal) {
        lockGroup(expenseRepository.groupForExpense(id), principal);
        Expense expense = expenseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(EXPENSE_NOT_FOUND));

        var before = ActivityDto.expense(expense);

        long event = activity.entry(expense, activity.viewer(principal.getName()), Activity.Kind.DELETED, before);
        expenseRepository.delete(expense);
        return before.paid() ? 0 : event;
    }

    public List<Expense> findAllByGroupId(Long groupId, Principal principal, String viewToken) {
        // If viewToken is provided, validate it for public access
        if (viewToken != null && !viewToken.trim().isEmpty()) {
            if (!groupService.checkViewToken(groupId, viewToken)) {
                throw new AccessDeniedException("Invalid view token");
            }
            // Valid token allows access without membership check
            return expenseRepository.findAllByGroupIdOrderByDateDesc(groupId);
        }

        // If no viewToken, check if user is member of the group
        if (principal == null || !groupService.isUserMemberOfGroup(principal.getName(), groupId)) {
            throw new AccessDeniedException("You are not a member of this group");
        }

        return expenseRepository.findAllByGroupIdOrderByDateDesc(groupId);
    }

    public List<Expense> findAllByGroupIdAndDateBetween(Long groupId, LocalDateTime startDate,
                                                        LocalDateTime endDate) {
        return expenseRepository.findAllByGroupIdAndDateBetween(groupId, startDate, endDate);
    }

    public Map<GroupDto, List<ExpenseDto>> findAllByPayerId(Long userId) {
        Map<Group, List<Expense>> expenses = expenseRepository.findAllByPayerIdOrderByDateDesc(userId).stream()
                .filter(e -> e.getGroup() != null)
                .collect(Collectors.groupingBy(Expense::getGroup));
        return expenses.entrySet().stream()
                .collect(Collectors.toMap(
                        entry -> GroupDto.fromGroup(entry.getKey()), // konwersja Group -> GroupDto
                        entry -> entry.getValue().stream()
                                .map(ExpenseDto::fromExpense)
                                .toList()
                ));
    }

    public List<Expense> findAllByPayerIdAndDateBetween(Long userId, LocalDateTime startDate,
                                                        LocalDateTime endDate) {
        return expenseRepository.findAllByPayerIdAndDateBetween(userId, startDate, endDate);
    }

    public Expense recalculateExpenses(Long id) {
        Expense expense = expenseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(EXPENSE_NOT_FOUND));
        Expense newExpense = new Expense();
        BigDecimal expenseAmount = nbpExchangeService.convertToPln(expense.getAmount(),
                expense.getCurrency());
        newExpense.setAmount(expenseAmount);
        newExpense.setCurrency(expense.getCurrency());
        newExpense.setDescription(expense.getDescription());
        newExpense.setDate(expense.getDate());
        newExpense.setPayer(expense.getPayer());
        newExpense.setCategory(expense.getCategory());
        newExpense.setGroup(expense.getGroup());
        List<ExpenseSplit> splits = new ArrayList<>();
        expense.getSplits().forEach(split -> {
            BigDecimal splitAmount = nbpExchangeService.convertToPln(split.getAmountOwed(),
                    expense.getCurrency());
            ExpenseSplit newSplit = new ExpenseSplit();
            newSplit.setUser(split.getUser());
            newSplit.setAmountOwed(splitAmount);
            splits.add(newSplit);
        });
        newExpense.setSplits(splits);
        return newExpense;
    }

    public boolean hasUnpaidExpenses(Long groupId) {
        return expenseRepository.existsByGroup_IdAndPaidFalse(groupId);
    }

    @Transactional
    public Expense updateExpense(Long id, UpdateExpenseRequest request, Principal principal) {
        lockGroup(expenseRepository.groupForExpense(id), principal);
        Expense expense = expenseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(EXPENSE_NOT_FOUND));

        var before = ActivityDto.expense(expense);

        // Update expense fields
        expense.setDescription(request.description());
        expense.setAmount(request.amount());
        expense.setCurrency(request.currency());
        expense.setDate(request.date());
        expense.setCategory(request.category());
        expense.setPayer(userRepository.findById(request.payerId())
                .orElseThrow(
                        () -> new UserNotFoundException(USER_NOT_FOUND_PREFIX + request.payerId())));

        // Update splits
        expense.getSplits().clear();
        assignSplits(request, expense);

        activity.entry(expense, activity.viewer(principal.getName()), Activity.Kind.EDITED, before);
        return expenseRepository.save(expense);
    }

    public boolean canUserBeDeletedFromGroup(Long userId, Long groupId) {
        BigDecimal sumOwed = expenseRepository.sumUnpaidAmountOwedByUserIdAndGroupId(userId, groupId);
        boolean hasUnpaidDebts = sumOwed != null && sumOwed.compareTo(BigDecimal.ZERO) > 0;
        boolean hasUnsettledExpensesAsPayer = expenseRepository.countUnpaidExpensesByPayerIdAndGroupId(userId, groupId) > 0;
        return !hasUnpaidDebts && !hasUnsettledExpensesAsPayer;
    }
}
