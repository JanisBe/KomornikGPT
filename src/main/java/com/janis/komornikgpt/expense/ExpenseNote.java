package com.janis.komornikgpt.expense;

import com.janis.komornikgpt.user.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "expense_notes")
@Getter
@NoArgsConstructor
public class ExpenseNote {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long groupId;
    private Long expenseId;
    private Long removedBy;
    private Long authorId;
    private String authorName;
    private Instant postedAt;
    @Column(columnDefinition = "text")
    private String body;
    private String filename;
    private String contentType;
    private byte[] payload;

    ExpenseNote(Long groupId, Long expenseId, User user, String body, String filename, String type, byte[] payload) {
        this.groupId = groupId;
        this.expenseId = expenseId;
        authorId = user.getId();
        authorName = ActivityDto.label(user);
        postedAt = Instant.now();
        this.body = body;
        this.filename = filename;
        contentType = type;
        this.payload = payload;
    }
}
