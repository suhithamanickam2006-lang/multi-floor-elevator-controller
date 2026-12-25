package com.college.elevator.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Represents a single elevator car inside the 5-floor college building.
 */
public class Elevator {

    private final String id;
    private final String name;
    private int currentFloor;
    private Direction direction;
    private DoorStatus doorStatus;
    private int passengerCount;
    private final int maxCapacity;
    private final Set<Integer> destinationFloors;
    private OperationalStatus operationalStatus;
    private int totalFloorsTraveled;
    private int totalStopsServed;

    public Elevator(String id, String name, int initialFloor, int maxCapacity) {
        this.id = id;
        this.name = name;
        this.currentFloor = initialFloor;
        this.direction = Direction.IDLE;
        this.doorStatus = DoorStatus.CLOSED;
        this.passengerCount = 0;
        this.maxCapacity = maxCapacity;
        this.destinationFloors = new LinkedHashSet<>();
        this.operationalStatus = OperationalStatus.OPERATIONAL;
        this.totalFloorsTraveled = 0;
        this.totalStopsServed = 0;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getCurrentFloor() {
        return currentFloor;
    }

    public void setCurrentFloor(int currentFloor) {
        this.currentFloor = currentFloor;
    }

    public Direction getDirection() {
        return direction;
    }

    public void setDirection(Direction direction) {
        this.direction = direction;
    }

    public DoorStatus getDoorStatus() {
        return doorStatus;
    }

    public void setDoorStatus(DoorStatus doorStatus) {
        this.doorStatus = doorStatus;
    }

    public int getPassengerCount() {
        return passengerCount;
    }

    public void setPassengerCount(int passengerCount) {
        this.passengerCount = Math.max(0, Math.min(maxCapacity, passengerCount));
        refreshOperationalStatus();
    }

    public int getMaxCapacity() {
        return maxCapacity;
    }

    public boolean isFull() {
        return passengerCount >= maxCapacity;
    }

    public boolean isAvailableForPickup() {
        return operationalStatus != OperationalStatus.MAINTENANCE && !isFull();
    }

    public int getRemainingCapacity() {
        return Math.max(0, maxCapacity - passengerCount);
    }

    public OperationalStatus getOperationalStatus() {
        return operationalStatus;
    }

    public void setOperationalStatus(OperationalStatus operationalStatus) {
        this.operationalStatus = operationalStatus;
    }

    public void refreshOperationalStatus() {
        if (this.operationalStatus == OperationalStatus.MAINTENANCE) {
            return;
        }
        this.operationalStatus = isFull() ? OperationalStatus.FULL : OperationalStatus.OPERATIONAL;
    }

    public boolean addDestination(int floor) {
        return destinationFloors.add(floor);
    }

    public boolean removeDestination(int floor) {
        return destinationFloors.remove(floor);
    }

    public boolean hasDestination(int floor) {
        return destinationFloors.contains(floor);
    }

    public boolean hasDestinations() {
        return !destinationFloors.isEmpty();
    }

    public void clearDestinations() {
        destinationFloors.clear();
    }

    public List<Integer> getDestinationFloors() {
        List<Integer> list = new ArrayList<>(destinationFloors);
        if (direction == Direction.DOWN) {
            list.sort(Collections.reverseOrder());
        } else {
            Collections.sort(list);
        }
        return list;
    }

    public int getTotalFloorsTraveled() {
        return totalFloorsTraveled;
    }

    public void incrementFloorsTraveled() {
        this.totalFloorsTraveled++;
    }

    public int getTotalStopsServed() {
        return totalStopsServed;
    }

    public void incrementStopsServed() {
        this.totalStopsServed++;
    }
}
