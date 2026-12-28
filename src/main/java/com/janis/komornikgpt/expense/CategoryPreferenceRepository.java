package com.janis.komornikgpt.expense;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
@RequiredArgsConstructor
class CategoryPreferenceRepository {
    private final JdbcTemplate db;

    // One vote per current expense. Settlements and edits to amounts alone never change authorship.
    List<Example> examples(long user) {
        return db.query("""
                SELECT e.description, e.category, src.actor_id IS NULL AS legacy,
                       COALESCE(src.occurred_at, e.created_at AT TIME ZONE 'UTC', TIMESTAMPTZ 'epoch') AS chosen
                FROM expenses e
                JOIN group_users gu ON gu.group_id = e.group_id AND gu.user_id = ?
                LEFT JOIN LATERAL (
                    SELECT a.actor_id, a.occurred_at FROM group_activity a
                    WHERE a.expense_id = e.id AND a.kind IN ('CREATED', 'EDITED', 'UNDONE')
                      AND (a.kind = 'CREATED'
                           OR a.before_state::jsonb ->> 'category' IS DISTINCT FROM a.after_state::jsonb ->> 'category'
                           OR a.before_state::jsonb ->> 'title' IS DISTINCT FROM a.after_state::jsonb ->> 'title')
                    ORDER BY a.id DESC LIMIT 1
                ) src ON true
                WHERE COALESCE(src.actor_id, e.payer_id) = ? AND e.category <> 'NO_CATEGORY_GENERAL'
                ORDER BY chosen DESC, e.id DESC
                """, (rs, i) -> new Example(rs.getString(1), ExpenseCategory.valueOf(rs.getString(2)),
                rs.getTimestamp(4).toInstant(), rs.getBoolean(3)), user, user);
    }

    List<Preference> preferences(long user) {
        return db.query("SELECT name, category, forgotten_at FROM category_preferences WHERE user_id = ?",
                (rs, i) -> new Preference(rs.getString(1),
                        rs.getString(2) == null ? null : ExpenseCategory.valueOf(rs.getString(2)),
                        rs.getTimestamp(3) == null ? null : rs.getTimestamp(3).toInstant()), user);
    }

    boolean automatic(long user) {
        return Boolean.TRUE.equals(db.queryForObject("""
                SELECT COALESCE((SELECT automatic FROM category_settings WHERE user_id = ?), true)
                """, Boolean.class, user));
    }

    void setAutomatic(long user, boolean automatic) {
        db.update("""
                INSERT INTO category_settings(user_id, automatic) VALUES (?, ?)
                ON CONFLICT (user_id) DO UPDATE SET automatic = excluded.automatic
                """, user, automatic);
    }

    void setRule(long user, String name, ExpenseCategory category) {
        db.update("""
                INSERT INTO category_preferences(user_id, name, category) VALUES (?, ?, ?)
                ON CONFLICT (user_id, name) DO UPDATE SET category = excluded.category
                """, user, name, category.name());
    }

    void forget(long user, String name) {
        db.update("""
                INSERT INTO category_preferences(user_id, name, forgotten_at) VALUES (?, ?, now())
                ON CONFLICT (user_id, name) DO UPDATE SET category = NULL, forgotten_at = now()
                """, user, name);
    }

    record Example(String name, ExpenseCategory category, Instant time, boolean legacy) {
    }

    record Preference(String name, ExpenseCategory category, Instant forgottenAt) {
    }
}
