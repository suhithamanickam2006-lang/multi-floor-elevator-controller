package com.college.elevator.dto;

import com.college.elevator.model.Direction;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public class ElevatorRequestDto {

    @NotNull(message = "Floor is required")
    @Min(value = 1, message = "Floor must be between 1 and 5")
    @Max(value = 5, message = "Floor must be between 1 and 5")
    private Integer floor;

    @NotNull(message = "Direction is required (UP or DOWN)")
    private Direction direction;

    @Min(value = 1, message = "Passenger count must be at least 1")
    @Max(value = 20, message = "Passenger count cannot exceed 20 in a single request")
    private Integer passengerCount = 1;

    public Integer getFloor() {
        return floor;
    }

    public void setFloor(Integer floor) {
        this.floor = floor;
    }

    public Direction getDirection() {
        return direction;
    }

    public void setDirection(Direction direction) {
        this.direction = direction;
    }

    public Integer getPassengerCount() {
        return passengerCount == null ? 1 : passengerCount;
    }

    public void setPassengerCount(Integer passengerCount) {
        this.passengerCount = passengerCount;
    }
}
