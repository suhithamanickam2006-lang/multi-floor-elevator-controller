package com.college.elevator.controller;

import com.college.elevator.dto.ActionResultResponse;
import com.college.elevator.dto.DestinationRequestDto;
import com.college.elevator.dto.DoorActionDto;
import com.college.elevator.dto.ElevatorRequestDto;
import com.college.elevator.dto.ElevatorResponseDto;
import com.college.elevator.dto.FloorRequestResponseDto;
import com.college.elevator.dto.MaintenanceRequestDto;
import com.college.elevator.dto.PassengerActionDto;
import com.college.elevator.dto.SimulationStartDto;
import com.college.elevator.dto.SystemStatusResponse;
import com.college.elevator.model.ActivityLogEntry;
import com.college.elevator.service.ElevatorService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class ElevatorController {

    private final ElevatorService elevatorService;

    public ElevatorController(ElevatorService elevatorService) {
        this.elevatorService = elevatorService;
    }

    @GetMapping("/status")
    public ResponseEntity<SystemStatusResponse> getSystemStatus() {
        return ResponseEntity.ok(elevatorService.getSystemStatus());
    }

    @GetMapping("/elevators")
    public ResponseEntity<List<ElevatorResponseDto>> getAllElevators() {
        return ResponseEntity.ok(elevatorService.getAllElevators());
    }

    @GetMapping("/elevators/{id}")
    public ResponseEntity<ElevatorResponseDto> getElevator(@PathVariable String id) {
        return ResponseEntity.ok(elevatorService.getElevatorById(id));
    }

    @PostMapping("/elevators/request")
    public ResponseEntity<ActionResultResponse> requestElevator(@Valid @RequestBody ElevatorRequestDto dto) {
        return ResponseEntity.ok(
                elevatorService.requestElevator(dto.getFloor(), dto.getDirection(), dto.getPassengerCount())
        );
    }

    @PostMapping("/elevators/{id}/destination")
    public ResponseEntity<ActionResultResponse> addDestination(
            @PathVariable String id,
            @Valid @RequestBody DestinationRequestDto dto
    ) {
        return ResponseEntity.ok(
                elevatorService.addDestination(id, dto.getFloor(), dto.getPassengerCount())
        );
    }

    @PostMapping("/elevators/{id}/passengers")
    public ResponseEntity<ActionResultResponse> updatePassengers(
            @PathVariable String id,
            @Valid @RequestBody PassengerActionDto dto
    ) {
        return ResponseEntity.ok(
                elevatorService.updatePassengers(id, dto.getAction(), dto.getCount())
        );
    }

    @PostMapping("/elevators/{id}/doors")
    public ResponseEntity<ActionResultResponse> controlDoors(
            @PathVariable String id,
            @Valid @RequestBody DoorActionDto dto
    ) {
        return ResponseEntity.ok(
                elevatorService.controlDoors(id, dto.getAction())
        );
    }

    @PostMapping("/elevators/{id}/maintenance")
    public ResponseEntity<ActionResultResponse> toggleMaintenance(
            @PathVariable String id,
            @Valid @RequestBody MaintenanceRequestDto dto
    ) {
        return ResponseEntity.ok(
                elevatorService.setMaintenance(id, dto.getMaintenance())
        );
    }

    @GetMapping("/requests")
    public ResponseEntity<List<FloorRequestResponseDto>> getRequests(
            @RequestParam(defaultValue = "ACTIVE") String status
    ) {
        return ResponseEntity.ok(elevatorService.getRequests(status));
    }

    @GetMapping("/logs")
    public ResponseEntity<List<ActivityLogEntry>> getLogs(
            @RequestParam(defaultValue = "50") int limit
    ) {
        return ResponseEntity.ok(elevatorService.getLogs(limit));
    }

    @PostMapping("/simulation/step")
    public ResponseEntity<SystemStatusResponse> stepSimulation() {
        return ResponseEntity.ok(elevatorService.stepSimulation());
    }

    @PostMapping("/simulation/start")
    public ResponseEntity<SystemStatusResponse> startAutoSimulation(
            @RequestBody(required = false) SimulationStartDto dto
    ) {
        long interval = dto != null ? dto.getIntervalMs() : 1300L;
        return ResponseEntity.ok(elevatorService.startAutoRun(interval));
    }

    @PostMapping("/simulation/stop")
    public ResponseEntity<SystemStatusResponse> stopAutoSimulation() {
        return ResponseEntity.ok(elevatorService.stopAutoRun());
    }

    @PostMapping("/simulation/reset")
    public ResponseEntity<SystemStatusResponse> resetSimulation() {
        return ResponseEntity.ok(elevatorService.resetSimulation());
    }
}
