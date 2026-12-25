package com.college.elevator.model;

import java.time.Instant;

/**
 * Timestamped system event recorded in the live activity log.
 */
public record ActivityLogEntry(
        long id,
        String timestamp,
        String level,
        String elevatorId,
        String message
) {
    public static ActivityLogEntry of(long id, String level, String elevatorId, String message) {
        return new ActivityLogEntry(id, Instant.now().toString(), level, elevatorId, message);
    }
}
