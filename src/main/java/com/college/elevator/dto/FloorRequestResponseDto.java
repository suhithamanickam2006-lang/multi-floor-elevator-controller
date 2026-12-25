package com.college.elevator.dto;

import com.college.elevator.model.Direction;
import com.college.elevator.model.FloorRequest;
import com.college.elevator.model.RequestStatus;

public record FloorRequestResponseDto(
        long id,
        int floor,
        Direction direction,
        int passengerCount,
        String assignedElevatorId,
        RequestStatus status,
        String createdAt,
        String updatedAt
) {
    public static FloorRequestResponseDto from(FloorRequest request) {
        return new FloorRequestResponseDto(
                request.getId(),
                request.getFloor(),
                request.getDirection(),
                request.getPassengerCount(),
                request.getAssignedElevatorId(),
                request.getStatus(),
                request.getCreatedAt().toString(),
                request.getUpdatedAt().toString()
        );
    }
}
