package com.college.elevator.dto;

import com.college.elevator.model.Direction;
import com.college.elevator.model.DoorStatus;
import com.college.elevator.model.Elevator;
import com.college.elevator.model.OperationalStatus;

import java.util.List;

public record ElevatorResponseDto(
        String id,
        String name,
        int currentFloor,
        Direction direction,
        DoorStatus doorStatus,
        int passengerCount,
        int maxCapacity,
        int remainingCapacity,
        boolean full,
        boolean availableForPickup,
        OperationalStatus operationalStatus,
        String availabilityLabel,
        List<Integer> destinationFloors,
        int totalFloorsTraveled,
        int totalStopsServed
) {
    public static ElevatorResponseDto from(Elevator elevator) {
        String availability;
        if (elevator.getOperationalStatus() == OperationalStatus.MAINTENANCE) {
            availability = "MAINTENANCE";
        } else if (elevator.isFull()) {
            availability = "FULL";
        } else if (elevator.getDirection() == Direction.IDLE && elevator.getDoorStatus() == DoorStatus.CLOSED) {
            availability = "AVAILABLE";
        } else if (elevator.getDoorStatus() == DoorStatus.OPEN) {
            availability = "BOARDING";
        } else {
            availability = "IN_SERVICE";
        }

        return new ElevatorResponseDto(
                elevator.getId(),
                elevator.getName(),
                elevator.getCurrentFloor(),
                elevator.getDirection(),
                elevator.getDoorStatus(),
                elevator.getPassengerCount(),
                elevator.getMaxCapacity(),
                elevator.getRemainingCapacity(),
                elevator.isFull(),
                elevator.isAvailableForPickup(),
                elevator.getOperationalStatus(),
                availability,
                elevator.getDestinationFloors(),
                elevator.getTotalFloorsTraveled(),
                elevator.getTotalStopsServed()
        );
    }
}
