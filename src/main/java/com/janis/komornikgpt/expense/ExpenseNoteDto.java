package com.janis.komornikgpt.expense;

import java.time.Instant;

public record ExpenseNoteDto(Long id, String author, Instant postedAt, String body, String filename, boolean mine) {
}
