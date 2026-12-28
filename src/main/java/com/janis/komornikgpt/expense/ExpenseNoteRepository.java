package com.janis.komornikgpt.expense;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ExpenseNoteRepository extends JpaRepository<ExpenseNote, Long> {
    @Query("""
            select new com.janis.komornikgpt.expense.ExpenseNoteDto(n.id, n.authorName, n.postedAt, n.body,
                n.filename, case when n.authorId = :user then true else false end)
            from ExpenseNote n where n.expenseId = :expense order by n.id desc
            """)
    List<ExpenseNoteDto> list(Long expense, Long user);

    Optional<ExpenseNote> findByIdAndExpenseId(Long id, Long expenseId);

    long countByExpenseIdAndFilenameIsNotNull(Long expenseId);

    @Modifying
    @Query("update ExpenseNote n set n.expenseId = null, n.removedBy = :event where n.expenseId = :expense")
    void detach(Long expense, Long event);

    @Modifying
    @Query("update ExpenseNote n set n.expenseId = :expense, n.removedBy = null where n.removedBy = :event")
    void restore(Long event, Long expense);

    @Modifying
    @Query("delete from ExpenseNote n where n.groupId = :groupId and n.removedBy is not null")
    void purgeRemoved(Long groupId);
}
