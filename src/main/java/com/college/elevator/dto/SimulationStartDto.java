package com.college.elevator.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public class SimulationStartDto {

    @Min(value = 300, message = "Interval must be at least 300ms")
    @Max(value = 5000, message = "Interval cannot exceed 5000ms")
    private Long intervalMs = 1300L;

    public Long getIntervalMs() {
        return intervalMs == null ? 1300L : intervalMs;
    }

    public void setIntervalMs(Long intervalMs) {
        this.intervalMs = intervalMs;
    }
}
