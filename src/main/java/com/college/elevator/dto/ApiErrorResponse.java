package com.college.elevator.dto;

import java.time.Instant;

public record ApiErrorResponse(
        String timestamp,
        int status,
        String error,
        String message
) {
    public static ApiErrorResponse of(int status, String error, String message) {
        return new ApiErrorResponse(Instant.now().toString(), status, error, message);
    }
}
