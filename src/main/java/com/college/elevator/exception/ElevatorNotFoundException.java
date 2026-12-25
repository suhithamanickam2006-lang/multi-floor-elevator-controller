package com.college.elevator.exception;

public class ElevatorNotFoundException extends RuntimeException {
    public ElevatorNotFoundException(String message) {
        super(message);
    }
}
