package com.college.elevator.dto;

public record ActionResultResponse(
        boolean success,
        boolean duplicate,
        String message,
        String assignedElevatorId,
        FloorRequestResponseDto request,
        SystemStatusResponse systemStatus
) {
}
