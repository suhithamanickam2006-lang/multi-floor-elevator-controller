package com.college.elevator.model;

import java.time.Instant;

/**
 * Represents a hall call request from a specific floor.
 */
public class FloorRequest {

    private final long id;
    private final int floor;
    private final Direction direction;
    private int passengerCount;
    private String assignedElevatorId;
    private RequestStatus status;
    private final Instant createdAt;
    private Instant updatedAt;

    public FloorRequest(long id, int floor, Direction direction, int passengerCount) {
        this.id = id;
        this.floor = floor;
        this.direction = direction;
        this.passengerCount = passengerCount;
        this.status = RequestStatus.PENDING;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public long getId() {
        return id;
    }

    public int getFloor() {
        return floor;
    }

    public Direction getDirection() {
        return direction;
    }

    public int getPassengerCount() {
        return passengerCount;
    }

    public void setPassengerCount(int passengerCount) {
        this.passengerCount = passengerCount;
        this.updatedAt = Instant.now();
    }

    public String getAssignedElevatorId() {
        return assignedElevatorId;
    }

    public void setAssignedElevatorId(String assignedElevatorId) {
        this.assignedElevatorId = assignedElevatorId;
        this.updatedAt = Instant.now();
    }

    public RequestStatus getStatus() {
        return status;
    }

    public void setStatus(RequestStatus status) {
        this.status = status;
        this.updatedAt = Instant.now();
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
