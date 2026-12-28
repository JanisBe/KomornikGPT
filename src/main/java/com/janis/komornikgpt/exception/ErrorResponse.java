package com.janis.komornikgpt.exception;

import java.time.LocalDateTime;
import java.time.ZoneId;

public record ErrorResponse(
    LocalDateTime timestamp,
    int status,
    String error,
    String message,
    String path
) {
    public static ErrorResponse of(int status, String error, String message, String path) {
        return new ErrorResponse(
                LocalDateTime.now(ZoneId.systemDefault()),
            status,
            error,
            message,
            path
        );
    }
} 