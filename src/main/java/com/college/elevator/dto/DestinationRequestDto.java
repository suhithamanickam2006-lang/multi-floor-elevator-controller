package com.college.elevator.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public class DestinationRequestDto {

    @NotNull(message = "Destination floor is required")
    @Min(value = 1, message = "Floor must be between 1 and 5")
    @Max(value = 5, message = "Floor must be between 1 and 5")
    private Integer floor;

    @Min(value = 0, message = "Passenger count cannot be negative")
    @Max(value = 20, message = "Passenger count cannot exceed 20")
    private Integer passengerCount = 0;

    public Integer getFloor() {
        return floor;
    }

    public void setFloor(Integer floor) {
        this.floor = floor;
    }

    public Integer getPassengerCount() {
        return passengerCount == null ? 0 : passengerCount;
    }

    public void setPassengerCount(Integer passengerCount) {
        this.passengerCount = passengerCount;
    }
}
