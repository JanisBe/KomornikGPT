package com.janis.komornikgpt.expense;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "group_activity")
@Getter
@NoArgsConstructor
public class Activity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long groupId;
    private Long actorId;
    private String actorName;
    private Instant occurredAt;
    @Enumerated(EnumType.STRING)
    private Kind kind;
    private Long expenseId;
    @Column(columnDefinition = "text")
    private String beforeState;
    @Column(columnDefinition = "text")
    private String afterState;

    Activity(Long groupId, Long actorId, String actorName, Kind kind, Long expenseId, String before, String after) {
        this.groupId = groupId;
        this.actorId = actorId;
        this.actorName = actorName;
        this.kind = kind;
        this.expenseId = expenseId;
        this.beforeState = before;
        this.afterState = after;
        this.occurredAt = Instant.now();
    }

    public enum Kind {GROUP_CREATED, GROUP_EDITED, CREATED, EDITED, DELETED, SETTLED, UNDONE}
}
