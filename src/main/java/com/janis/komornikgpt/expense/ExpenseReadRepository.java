package com.janis.komornikgpt.expense;

import com.janis.komornikgpt.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Repository
@RequiredArgsConstructor
class ExpenseReadRepository {
    private final NamedParameterJdbcTemplate db;

    // Aggregate independently to avoid multiplying the payer credit by the number of splits.
    List<BalanceRow> openBalances(List<Long> groupIds) {
        return db.query("""
                WITH amounts AS (
                    SELECT group_id, currency, payer_id AS person, sum(amount) AS delta
                    FROM expenses WHERE is_paid = false AND group_id IN (:groups)
                    GROUP BY group_id, currency, payer_id
                    UNION ALL
                    SELECT e.group_id, e.currency, s.user_id, -sum(s.amount_owed)
                    FROM expense_splits s JOIN expenses e ON e.id = s.expense_id
                    WHERE e.is_paid = false AND e.group_id IN (:groups)
                    GROUP BY e.group_id, e.currency, s.user_id
                )
                SELECT a.group_id, a.currency, u.id, u.name, sum(a.delta) AS balance
                FROM amounts a JOIN users u ON u.id = a.person
                GROUP BY a.group_id, a.currency, u.id
                ORDER BY a.group_id, a.currency, u.id
                """, Map.of("groups", groupIds), (rs, row) -> new BalanceRow(rs.getLong("group_id"),
                Currency.valueOf(rs.getString("currency")),
                User.builder().id(rs.getLong("id")).name(rs.getString("name")).build(),
                rs.getBigDecimal("balance")));
    }

    List<AnalyticsDto.Entry> entries(List<Long> groupIds, Long viewer) {
        return db.query("""
                SELECT e.id, e.group_id, e.description, CAST(coalesce(e.date, e.created_at) AS date) AS day,
                       coalesce(e.category, 'NO_CATEGORY_GENERAL') AS category, e.currency, e.amount,
                       e.payer_id, u.name, u.username, e.is_paid,
                       coalesce(sum(s.amount_owed) FILTER (WHERE s.user_id = :viewer), 0) AS share,
                       coalesce(array_agg(s.user_id ORDER BY s.id) FILTER (WHERE s.amount_owed > 0),
                                ARRAY[]::bigint[]) AS participants
                FROM expenses e
                JOIN users u ON u.id = e.payer_id
                LEFT JOIN expense_splits s ON s.expense_id = e.id
                WHERE e.group_id IN (:groups)
                GROUP BY e.id, u.id
                ORDER BY e.date DESC
                """, Map.of("groups", groupIds, "viewer", viewer), (rs, row) -> {
            String name = rs.getString("name");
            return new AnalyticsDto.Entry(rs.getLong("id"), rs.getLong("group_id"), rs.getString("description"),
                    rs.getObject("day", LocalDate.class),
                    ExpenseCategory.valueOf(rs.getString("category")).getSubCategory(),
                    Currency.valueOf(rs.getString("currency")), rs.getBigDecimal("amount"), rs.getLong("payer_id"),
                    name == null || name.isBlank() ? rs.getString("username") : name,
                    rs.getBigDecimal("share"), rs.getBoolean("is_paid"),
                    Arrays.asList((Long[]) rs.getArray("participants").getArray()));
        });
    }
}
