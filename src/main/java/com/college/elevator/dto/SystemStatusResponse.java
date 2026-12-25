package com.college.elevator.dto;

import com.college.elevator.model.ActivityLogEntry;

import java.util.List;

public record SystemStatusResponse(
        int minFloor,
        int maxFloor,
        int tickCount,
        boolean autoRun,
        long autoRunIntervalMs,
        List<ElevatorResponseDto> elevators,
        List<FloorRequestResponseDto> pendingRequests,
        int completedRequestCount,
        List<ActivityLogEntry> logs
) {
}
