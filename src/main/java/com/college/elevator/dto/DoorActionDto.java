package com.college.elevator.dto;

import jakarta.validation.constraints.NotBlank;

public class DoorActionDto {

    @NotBlank(message = "Action is required (OPEN or CLOSE)")
    private String action;

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }
}
