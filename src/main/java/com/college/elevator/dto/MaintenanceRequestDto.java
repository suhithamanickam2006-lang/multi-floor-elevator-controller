package com.college.elevator.dto;

import jakarta.validation.constraints.NotNull;

public class MaintenanceRequestDto {

    @NotNull(message = "Maintenance flag is required")
    private Boolean maintenance;

    public Boolean getMaintenance() {
        return maintenance;
    }

    public void setMaintenance(Boolean maintenance) {
        this.maintenance = maintenance;
    }
}
