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

    @Transactional
    public Expense createExpense(CreateExpenseRequest request, Principal principal) {
        // Check if user is member of the group
        boolean member = Boolean.TRUE.equals(measure("membership",
                () -> groupService.isUserMemberOfGroup(principal.getName(), request.groupId())));
        if (!member) {
            throw new AccessDeniedException("You are not a member of this group");
        }

        User payer = measure("payer_lookup", () -> userRepository.findById(request.payerId()))
                .orElseThrow(
                        () -> new UserNotFoundException(USER_NOT_FOUND_PREFIX + request.payerId()));
        Group group = measure("group_lookup", () -> groupRepository.findById(request.groupId()))
                .orElseThrow(
                        () -> new GroupNotFoundException("Group not found with id: " + request.groupId()));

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

        return measure("repository_save", () -> expenseRepository.save(expense));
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
    public void deleteExpense(Long id, Principal principal) {
        Expense expense = expenseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(EXPENSE_NOT_FOUND));

        // Check if user is member of the group
        if (!groupService.isUserMemberOfGroup(principal.getName(), expense.getGroup().getId())) {
            throw new AccessDeniedException("You are not a member of this group");
        }

        expenseRepository.delete(expense);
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
        return !expenseRepository.findAllByGroup_IdAndPaidFalse(groupId).isEmpty();
    }

    @Transactional
    public Expense updateExpense(Long id, UpdateExpenseRequest request, Principal principal) {
        Expense expense = expenseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(EXPENSE_NOT_FOUND));

        // Check if user is member of the group
        if (!groupService.isUserMemberOfGroup(principal.getName(), expense.getGroup().getId())) {
            throw new AccessDeniedException("You are not a member of this group");
        }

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

        return expenseRepository.save(expense);
    }

    public boolean canUserBeDeletedFromGroup(Long userId, Long groupId) {
        BigDecimal sumOwed = expenseRepository.sumUnpaidAmountOwedByUserIdAndGroupId(userId, groupId);
        boolean hasUnpaidDebts = sumOwed != null && sumOwed.compareTo(BigDecimal.ZERO) > 0;
        boolean hasUnsettledExpensesAsPayer = expenseRepository.countUnpaidExpensesByPayerIdAndGroupId(userId, groupId) > 0;
        return !hasUnpaidDebts && !hasUnsettledExpensesAsPayer;
    }
}
