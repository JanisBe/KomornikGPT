package com.janis.komornikgpt.expense;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    @Query("""
            select distinct e from Expense e join fetch e.payer
            left join fetch e.splits s left join fetch s.user
            where e.paid = false and e.group.id in :groupIds
            """)
    List<Expense> findOpenForDashboard(@Param("groupIds") List<Long> groupIds);

    @Query("""
            select e from Expense e join fetch e.payer
            where e.group.id in :groupIds
            order by coalesce(e.updatedAt, e.createdAt, e.date) desc, e.id desc
            """)
    List<Expense> findRecentForDashboard(@Param("groupIds") List<Long> groupIds, Pageable page);

    @Query("SELECT e FROM Expense e WHERE e.group.id = :groupId AND e.date BETWEEN :startDate AND :endDate")
    List<Expense> findAllByGroupIdAndDateBetween(
        @Param("groupId") Long groupId,
        @Param("startDate") LocalDateTime startDate,
        @Param("endDate") LocalDateTime endDate
    );

    @Query("SELECT DISTINCT e FROM Expense e JOIN FETCH e.payer LEFT JOIN FETCH e.splits s LEFT JOIN FETCH s.user WHERE e.payer.id = :userId ORDER BY e.date DESC")
    List<Expense> findAllByPayerIdOrderByDateDesc(@Param("userId") Long userId);
    
    @Query("SELECT e FROM Expense e WHERE e.payer.id = :userId AND e.date BETWEEN :startDate AND :endDate")
    List<Expense> findAllByPayerIdAndDateBetween(
        @Param("userId") Long userId,
        @Param("startDate") LocalDateTime startDate,
        @Param("endDate") LocalDateTime endDate
    );

    @Query("SELECT DISTINCT e FROM Expense e JOIN FETCH e.payer LEFT JOIN FETCH e.splits s LEFT JOIN FETCH s.user WHERE e.group.id = :groupId ORDER BY e.date DESC")
    List<Expense> findAllByGroupIdOrderByDateDesc(@Param("groupId") Long groupId);

    @Query("SELECT DISTINCT e FROM Expense e JOIN FETCH e.payer LEFT JOIN FETCH e.splits s LEFT JOIN FETCH s.user WHERE e.group.id = :groupId AND e.paid = false")
    List<Expense> findAllByGroup_IdAndPaidFalse(@Param("groupId") Long groupId);

    @Query("""
            select count(e) from Expense e where e.group.id = :groupId and e.payer.id = :payerId
            and lower(trim(e.description)) = lower(trim(:description)) and e.amount = :amount
            and e.currency = :currency and e.date >= :start and e.date < :end
            """)
    long countSimilar(Long groupId, Long payerId, String description, BigDecimal amount, Currency currency,
                      LocalDateTime start, LocalDateTime end);

    @Query("select e.group.id from Expense e where e.id = :id")
    Long groupForExpense(@Param("id") Long id);

    @Query("""
            select distinct e from Expense e join fetch e.payer left join fetch e.splits s left join fetch s.user
            where e.group.id in :ids order by e.date desc
            """)
    List<Expense> forAnalytics(@Param("ids") List<Long> ids);

    @Query("SELECT SUM(es.amountOwed) FROM ExpenseSplit es WHERE es.user.id = :userId AND es.expense.group.id = :groupId AND es.expense.paid = false")
    BigDecimal sumUnpaidAmountOwedByUserIdAndGroupId(@Param("userId") Long userId, @Param("groupId") Long groupId);

    @Query("SELECT COUNT(e) FROM Expense e WHERE e.payer.id = :userId AND e.group.id = :groupId AND e.paid = false")
    long countUnpaidExpensesByPayerIdAndGroupId(@Param("userId") Long userId, @Param("groupId") Long groupId);
}
