package com.example.moviereview.exception;

import java.time.LocalDateTime;

/** Uniform error body returned by GlobalExceptionHandler for every endpoint. */
public record ErrorResponse(int status, String message, LocalDateTime timestamp) {

    public static ErrorResponse of(int status, String message) {
        return new ErrorResponse(status, message, LocalDateTime.now());
    }
}
