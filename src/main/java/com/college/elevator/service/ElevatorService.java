package com.college.elevator.service;

import com.college.elevator.dto.ActionResultResponse;
import com.college.elevator.dto.ElevatorResponseDto;
import com.college.elevator.dto.FloorRequestResponseDto;
import com.college.elevator.dto.SystemStatusResponse;
import com.college.elevator.exception.CapacityExceededException;
import com.college.elevator.exception.ElevatorNotFoundException;
import com.college.elevator.exception.InvalidRequestException;
import com.college.elevator.model.ActivityLogEntry;
import com.college.elevator.model.Direction;
import com.college.elevator.model.DoorStatus;
import com.college.elevator.model.Elevator;
import com.college.elevator.model.FloorRequest;
import com.college.elevator.model.OperationalStatus;
import com.college.elevator.model.RequestStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class ElevatorService {

    private final int minFloor;
    private final int maxFloor;
    private final int maxCapacity;
    private final int maxLogs;

    private final Map<String, Elevator> elevators = new LinkedHashMap<>();
    private final List<FloorRequest> requests = new ArrayList<>();
    private final Deque<ActivityLogEntry> activityLogs = new ArrayDeque<>();

    private final AtomicLong requestIdGenerator = new AtomicLong(1);
    private final AtomicLong logIdGenerator = new AtomicLong(1);

    private int tickCount = 0;
    private boolean autoRun = false;
    private long autoRunIntervalMs = 1300L;
    private long lastAutoStepTime = 0L;

    public ElevatorService(
            @Value("${elevator.min-floor:1}") int minFloor,
            @Value("${elevator.max-floor:5}") int maxFloor,
            @Value("${elevator.max-capacity:8}") int maxCapacity,
            @Value("${elevator.max-logs:150}") int maxLogs
    ) {
        this.minFloor = minFloor;
        this.maxFloor = maxFloor;
        this.maxCapacity = maxCapacity;
        this.maxLogs = maxLogs;
        initializeState();
    }

    private void initializeState() {
        elevators.clear();
        requests.clear();
        activityLogs.clear();
        requestIdGenerator.set(1);
        logIdGenerator.set(1);
        tickCount = 0;
        lastAutoStepTime = System.currentTimeMillis();

        // Start Elevator A at Floor 1 (ground/lobby) and Elevator B at Floor 5 (top floor) for balanced coverage.
        elevators.put("A", new Elevator("A", "Elevator A", minFloor, maxCapacity));
        elevators.put("B", new Elevator("B", "Elevator B", maxFloor, maxCapacity));

        logEvent("INFO", null, "System initialized: 5 floors, Elevator A (Floor 1) and Elevator B (Floor 5) ready.");
    }

    public synchronized SystemStatusResponse getSystemStatus() {
        List<ElevatorResponseDto> elevatorDtos = elevators.values().stream()
                .map(ElevatorResponseDto::from)
                .toList();

        List<FloorRequestResponseDto> pendingDtos = requests.stream()
                .filter(r -> r.getStatus() != RequestStatus.COMPLETED)
                .map(FloorRequestResponseDto::from)
                .toList();

        int completedCount = (int) requests.stream()
                .filter(r -> r.getStatus() == RequestStatus.COMPLETED)
                .count();

        return new SystemStatusResponse(
                minFloor,
                maxFloor,
                tickCount,
                autoRun,
                autoRunIntervalMs,
                elevatorDtos,
                pendingDtos,
                completedCount,
                new ArrayList<>(activityLogs)
        );
    }

    public synchronized List<ElevatorResponseDto> getAllElevators() {
        return elevators.values().stream()
                .map(ElevatorResponseDto::from)
                .toList();
    }

    public synchronized ElevatorResponseDto getElevatorById(String id) {
        return ElevatorResponseDto.from(findElevator(id));
    }

    public synchronized List<FloorRequestResponseDto> getRequests(String statusFilter) {
        if (statusFilter == null || statusFilter.isBlank() || statusFilter.equalsIgnoreCase("ACTIVE")) {
            return requests.stream()
                    .filter(r -> r.getStatus() != RequestStatus.COMPLETED)
                    .map(FloorRequestResponseDto::from)
                    .toList();
        }
        if (statusFilter.equalsIgnoreCase("ALL")) {
            return requests.stream()
                    .map(FloorRequestResponseDto::from)
                    .toList();
        }
        try {
            RequestStatus target = RequestStatus.valueOf(statusFilter.toUpperCase(Locale.ROOT));
            return requests.stream()
                    .filter(r -> r.getStatus() == target)
                    .map(FloorRequestResponseDto::from)
                    .toList();
        } catch (IllegalArgumentException ex) {
            throw new InvalidRequestException("Invalid status filter. Use ACTIVE, PENDING, ASSIGNED, COMPLETED, or ALL.");
        }
    }

    public synchronized List<ActivityLogEntry> getLogs(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, maxLogs));
        List<ActivityLogEntry> result = new ArrayList<>();
        int count = 0;
        for (ActivityLogEntry entry : activityLogs) {
            if (count++ >= safeLimit) {
                break;
            }
            result.add(entry);
        }
        return result;
    }

    public synchronized ActionResultResponse requestElevator(int floor, Direction direction, int passengerCount) {
        validateFloor(floor);
        if (direction == null || direction == Direction.IDLE) {
            throw new InvalidRequestException("Request direction must be UP or DOWN.");
        }
        if (floor == minFloor && direction == Direction.DOWN) {
            throw new InvalidRequestException("Floor " + minFloor + " only supports UP requests.");
        }
        if (floor == maxFloor && direction == Direction.UP) {
            throw new InvalidRequestException("Floor " + maxFloor + " only supports DOWN requests.");
        }
        if (passengerCount < 1) {
            throw new InvalidRequestException("Passenger count must be at least 1.");
        }

        // Avoid duplicate stops for an already active identical hall call.
        Optional<FloorRequest> existing = requests.stream()
                .filter(r -> r.getStatus() != RequestStatus.COMPLETED)
                .filter(r -> r.getFloor() == floor && r.getDirection() == direction)
                .findFirst();

        if (existing.isPresent()) {
            FloorRequest duplicateReq = existing.get();
            String assigned = duplicateReq.getAssignedElevatorId();
            String msg = assigned != null
                    ? "Duplicate request ignored: Floor " + floor + " (" + direction + ") is already assigned to Elevator " + assigned + "."
                    : "Duplicate request ignored: Floor " + floor + " (" + direction + ") is already queued.";
            logEvent("INFO", assigned, msg);
            return new ActionResultResponse(
                    true,
                    true,
                    msg,
                    assigned,
                    FloorRequestResponseDto.from(duplicateReq),
                    getSystemStatus()
            );
        }

        FloorRequest request = new FloorRequest(requestIdGenerator.getAndIncrement(), floor, direction, passengerCount);
        requests.add(request);

        Optional<Elevator> selectedOpt = selectBestElevator(floor, direction);
        if (selectedOpt.isPresent()) {
            Elevator selected = selectedOpt.get();
            assignRequestToElevator(request, selected);
            String msg = "Floor " + floor + " requested " + direction + " — Elevator " + selected.getId() + " assigned.";
            return new ActionResultResponse(
                    true,
                    false,
                    msg,
                    selected.getId(),
                    FloorRequestResponseDto.from(request),
                    getSystemStatus()
            );
        } else {
            boolean allFull = elevators.values().stream()
                    .anyMatch(e -> e.getOperationalStatus() == OperationalStatus.FULL);
            String reason = allFull
                    ? "All available elevators are currently full. Request from Floor " + floor + " (" + direction + ") added to pending queue."
                    : "No operational elevators available right now. Request from Floor " + floor + " (" + direction + ") queued.";
            logEvent("WARN", null, reason);
            return new ActionResultResponse(
                    true,
                    false,
                    reason,
                    null,
                    FloorRequestResponseDto.from(request),
                    getSystemStatus()
            );
        }
    }

    public synchronized ActionResultResponse addDestination(String elevatorId, int floor, int passengersEntering) {
        Elevator elevator = findElevator(elevatorId);
        validateFloor(floor);

        if (elevator.getOperationalStatus() == OperationalStatus.MAINTENANCE) {
            throw new InvalidRequestException(elevator.getName() + " is under maintenance and cannot accept destinations.");
        }
        if (passengersEntering < 0) {
            throw new InvalidRequestException("Passenger count cannot be negative.");
        }
        if (passengersEntering > 0) {
            if (elevator.isFull()) {
                String msg = elevator.getName() + " is full (" + elevator.getPassengerCount() + "/" + elevator.getMaxCapacity() + "). No more passengers can enter.";
                logEvent("WARN", elevator.getId(), msg);
                throw new CapacityExceededException(msg);
            }
            if (elevator.getPassengerCount() + passengersEntering > elevator.getMaxCapacity()) {
                int remaining = elevator.getRemainingCapacity();
                String msg = elevator.getName() + " cannot fit " + passengersEntering + " passenger(s). Only "
                        + remaining + " spot(s) remaining (" + elevator.getPassengerCount() + "/" + elevator.getMaxCapacity() + ").";
                logEvent("WARN", elevator.getId(), msg);
                throw new CapacityExceededException(msg);
            }
            elevator.setPassengerCount(elevator.getPassengerCount() + passengersEntering);
            logEvent("INFO", elevator.getId(),
                    passengersEntering + " passenger(s) boarded " + elevator.getName() + " (" + elevator.getPassengerCount() + "/" + elevator.getMaxCapacity() + ").");
            if (elevator.isFull()) {
                logEvent("WARN", elevator.getId(), elevator.getName() + " reached maximum capacity (" + elevator.getMaxCapacity() + "/" + elevator.getMaxCapacity() + ").");
            }
        }

        if (elevator.getCurrentFloor() == floor && elevator.getDoorStatus() == DoorStatus.OPEN) {
            String msg = elevator.getName() + " is already at Floor " + floor + " with doors OPEN.";
            logEvent("INFO", elevator.getId(), msg);
            return new ActionResultResponse(true, true, msg, elevator.getId(), null, getSystemStatus());
        }

        boolean added = elevator.addDestination(floor);
        if (!added) {
            String msg = "Duplicate stop avoided: Floor " + floor + " is already in " + elevator.getName() + "'s destination list.";
            logEvent("INFO", elevator.getId(), msg);
            return new ActionResultResponse(true, true, msg, elevator.getId(), null, getSystemStatus());
        }

        updateDirectionIfIdle(elevator);
        String msg = "Added Floor " + floor + " to " + elevator.getName() + " destinations.";
        logEvent("INFO", elevator.getId(), msg);
        return new ActionResultResponse(true, false, msg, elevator.getId(), null, getSystemStatus());
    }

    public synchronized ActionResultResponse updatePassengers(String elevatorId, String action, int count) {
        Elevator elevator = findElevator(elevatorId);
        if (count < 1) {
            throw new InvalidRequestException("Passenger count must be at least 1.");
        }
        String normalizedAction = action == null ? "" : action.trim().toUpperCase(Locale.ROOT);
        if (normalizedAction.equals("ENTER")) {
            if (elevator.getOperationalStatus() == OperationalStatus.MAINTENANCE) {
                throw new InvalidRequestException(elevator.getName() + " is under maintenance.");
            }
            if (elevator.isFull()) {
                String msg = elevator.getName() + " is full (" + elevator.getPassengerCount() + "/" + elevator.getMaxCapacity() + "). Cannot add more passengers.";
                logEvent("WARN", elevator.getId(), msg);
                throw new CapacityExceededException(msg);
            }
            if (elevator.getPassengerCount() + count > elevator.getMaxCapacity()) {
                String msg = elevator.getName() + " only has " + elevator.getRemainingCapacity()
                        + " remaining spot(s) (" + elevator.getPassengerCount() + "/" + elevator.getMaxCapacity() + ").";
                logEvent("WARN", elevator.getId(), msg);
                throw new CapacityExceededException(msg);
            }
            elevator.setPassengerCount(elevator.getPassengerCount() + count);
            String msg = count + " passenger(s) entered " + elevator.getName() + " (" + elevator.getPassengerCount() + "/" + elevator.getMaxCapacity() + ").";
            logEvent("INFO", elevator.getId(), msg);
            if (elevator.isFull()) {
                logEvent("WARN", elevator.getId(), elevator.getName() + " is full (" + elevator.getMaxCapacity() + "/" + elevator.getMaxCapacity() + ").");
            }
            return new ActionResultResponse(true, false, msg, elevator.getId(), null, getSystemStatus());
        } else if (normalizedAction.equals("EXIT")) {
            if (elevator.getPassengerCount() == 0) {
                String msg = elevator.getName() + " has no passengers to exit.";
                return new ActionResultResponse(true, false, msg, elevator.getId(), null, getSystemStatus());
            }
            int exited = Math.min(count, elevator.getPassengerCount());
            elevator.setPassengerCount(elevator.getPassengerCount() - exited);
            String msg = exited + " passenger(s) exited " + elevator.getName() + " (" + elevator.getPassengerCount() + "/" + elevator.getMaxCapacity() + ").";
            logEvent("INFO", elevator.getId(), msg);
            assignPendingRequests();
            return new ActionResultResponse(true, false, msg, elevator.getId(), null, getSystemStatus());
        } else {
            throw new InvalidRequestException("Invalid passenger action. Use ENTER or EXIT.");
        }
    }

    public synchronized ActionResultResponse controlDoors(String elevatorId, String action) {
        Elevator elevator = findElevator(elevatorId);
        if (elevator.getOperationalStatus() == OperationalStatus.MAINTENANCE) {
            throw new InvalidRequestException(elevator.getName() + " is under maintenance.");
        }
        String normalizedAction = action == null ? "" : action.trim().toUpperCase(Locale.ROOT);
        if (normalizedAction.equals("OPEN")) {
            if (elevator.getDirection() != Direction.IDLE && elevator.hasDestinations()
                    && !elevator.hasDestination(elevator.getCurrentFloor())) {
                // Allow opening doors safely when paused between steps; log clearly.
                elevator.setDoorStatus(DoorStatus.OPEN);
            } else {
                elevator.setDoorStatus(DoorStatus.OPEN);
            }
            String msg = elevator.getName() + " doors opened at Floor " + elevator.getCurrentFloor() + ".";
            logEvent("INFO", elevator.getId(), msg);
            return new ActionResultResponse(true, false, msg, elevator.getId(), null, getSystemStatus());
        } else if (normalizedAction.equals("CLOSE")) {
            elevator.setDoorStatus(DoorStatus.CLOSED);
            recalculateDirection(elevator);
            String msg = elevator.getName() + " doors closed at Floor " + elevator.getCurrentFloor() + ".";
            logEvent("INFO", elevator.getId(), msg);
            return new ActionResultResponse(true, false, msg, elevator.getId(), null, getSystemStatus());
        } else {
            throw new InvalidRequestException("Invalid door action. Use OPEN or CLOSE.");
        }
    }

    public synchronized ActionResultResponse setMaintenance(String elevatorId, boolean maintenance) {
        Elevator elevator = findElevator(elevatorId);
        if (maintenance) {
            elevator.setOperationalStatus(OperationalStatus.MAINTENANCE);
            elevator.setDirection(Direction.IDLE);
            elevator.setDoorStatus(DoorStatus.CLOSED);
            logEvent("WARN", elevator.getId(), elevator.getName() + " placed into MAINTENANCE mode.");

            // Re-queue assigned requests from this elevator so the other elevator can serve them.
            for (FloorRequest request : requests) {
                if (request.getStatus() == RequestStatus.ASSIGNED
                        && elevator.getId().equals(request.getAssignedElevatorId())) {
                    request.setAssignedElevatorId(null);
                    request.setStatus(RequestStatus.PENDING);
                    elevator.removeDestination(request.getFloor());
                }
            }
            assignPendingRequests();
            return new ActionResultResponse(true, false,
                    elevator.getName() + " is now in MAINTENANCE mode.",
                    elevator.getId(), null, getSystemStatus());
        } else {
            elevator.setOperationalStatus(OperationalStatus.OPERATIONAL);
            elevator.refreshOperationalStatus();
            recalculateDirection(elevator);
            logEvent("INFO", elevator.getId(), elevator.getName() + " returned to OPERATIONAL status.");
            assignPendingRequests();
            return new ActionResultResponse(true, false,
                    elevator.getName() + " is now OPERATIONAL.",
                    elevator.getId(), null, getSystemStatus());
        }
    }

    public synchronized SystemStatusResponse stepSimulation() {
        tickCount++;
        for (Elevator elevator : elevators.values()) {
            stepElevator(elevator);
        }
        assignPendingRequests();
        return getSystemStatus();
    }

    public synchronized SystemStatusResponse startAutoRun(long intervalMs) {
        this.autoRunIntervalMs = Math.max(300L, Math.min(intervalMs, 5000L));
        this.autoRun = true;
        this.lastAutoStepTime = System.currentTimeMillis();
        logEvent("INFO", null, "Auto-simulation started (" + this.autoRunIntervalMs + "ms interval).");
        return getSystemStatus();
    }

    public synchronized SystemStatusResponse stopAutoRun() {
        if (this.autoRun) {
            this.autoRun = false;
            logEvent("INFO", null, "Auto-simulation paused.");
        }
        return getSystemStatus();
    }

    public synchronized SystemStatusResponse resetSimulation() {
        this.autoRun = false;
        initializeState();
        return getSystemStatus();
    }

    @Scheduled(fixedDelay = 100)
    public void scheduledSimulationLoop() {
        synchronized (this) {
            if (!autoRun) {
                return;
            }
            long now = System.currentTimeMillis();
            if (now - lastAutoStepTime < autoRunIntervalMs) {
                return;
            }
            boolean hasWork = elevators.values().stream()
                    .anyMatch(e -> e.getOperationalStatus() != OperationalStatus.MAINTENANCE
                            && (e.hasDestinations() || e.getDoorStatus() == DoorStatus.OPEN))
                    || requests.stream().anyMatch(r -> r.getStatus() == RequestStatus.PENDING);

            if (hasWork) {
                lastAutoStepTime = now;
                stepSimulation();
            } else {
                lastAutoStepTime = now;
            }
        }
    }

    private void stepElevator(Elevator elevator) {
        if (elevator.getOperationalStatus() == OperationalStatus.MAINTENANCE) {
            return;
        }

        // If doors are open, close them before continuing to the next floor.
        if (elevator.getDoorStatus() == DoorStatus.OPEN) {
            elevator.setDoorStatus(DoorStatus.CLOSED);
            logEvent("INFO", elevator.getId(), elevator.getName() + " doors closed at Floor " + elevator.getCurrentFloor() + ".");
            recalculateDirection(elevator);
            return;
        }

        // If the elevator is already at a requested floor with closed doors, stop and open doors.
        if (elevator.hasDestination(elevator.getCurrentFloor())) {
            handleArrival(elevator);
            return;
        }

        if (!elevator.hasDestinations()) {
            elevator.setDirection(Direction.IDLE);
            return;
        }

        recalculateDirection(elevator);

        int previousFloor = elevator.getCurrentFloor();
        if (elevator.getDirection() == Direction.UP && previousFloor < maxFloor) {
            elevator.setCurrentFloor(previousFloor + 1);
            elevator.incrementFloorsTraveled();
            logEvent("INFO", elevator.getId(),
                    elevator.getName() + " moving UP (Floor " + previousFloor + " → Floor " + elevator.getCurrentFloor() + ").");
        } else if (elevator.getDirection() == Direction.DOWN && previousFloor > minFloor) {
            elevator.setCurrentFloor(previousFloor - 1);
            elevator.incrementFloorsTraveled();
            logEvent("INFO", elevator.getId(),
                    elevator.getName() + " moving DOWN (Floor " + previousFloor + " → Floor " + elevator.getCurrentFloor() + ").");
        }

        if (elevator.hasDestination(elevator.getCurrentFloor())) {
            handleArrival(elevator);
        }
    }

    private void handleArrival(Elevator elevator) {
        int currentFloor = elevator.getCurrentFloor();
        elevator.removeDestination(currentFloor);
        elevator.setDoorStatus(DoorStatus.OPEN);
        elevator.incrementStopsServed();
        logEvent("SUCCESS", elevator.getId(),
                elevator.getName() + " reached Floor " + currentFloor + ".");
        logEvent("INFO", elevator.getId(),
                elevator.getName() + " doors opened at Floor " + currentFloor + ".");

        // Process hall requests assigned to this elevator at this floor.
        List<FloorRequest> matchingRequests = requests.stream()
                .filter(r -> r.getStatus() == RequestStatus.ASSIGNED)
                .filter(r -> elevator.getId().equals(r.getAssignedElevatorId()))
                .filter(r -> r.getFloor() == currentFloor)
                .toList();

        for (FloorRequest req : matchingRequests) {
            int waiting = req.getPassengerCount();
            int remaining = elevator.getRemainingCapacity();

            if (remaining <= 0) {
                req.setAssignedElevatorId(null);
                req.setStatus(RequestStatus.PENDING);
                logEvent("WARN", elevator.getId(),
                        elevator.getName() + " is full (" + elevator.getPassengerCount() + "/" + elevator.getMaxCapacity()
                                + "). " + waiting + " passenger(s) at Floor " + currentFloor + " re-queued.");
            } else if (waiting <= remaining) {
                elevator.setPassengerCount(elevator.getPassengerCount() + waiting);
                req.setStatus(RequestStatus.COMPLETED);
                logEvent("INFO", elevator.getId(),
                        waiting + " passenger(s) boarded " + elevator.getName() + " at Floor " + currentFloor
                                + " (" + elevator.getPassengerCount() + "/" + elevator.getMaxCapacity() + ").");
                if (elevator.isFull()) {
                    logEvent("WARN", elevator.getId(),
                            elevator.getName() + " is full (" + elevator.getMaxCapacity() + "/" + elevator.getMaxCapacity() + ").");
                }
            } else {
                elevator.setPassengerCount(elevator.getMaxCapacity());
                int leftBehind = waiting - remaining;
                req.setPassengerCount(leftBehind);
                req.setAssignedElevatorId(null);
                req.setStatus(RequestStatus.PENDING);
                logEvent("WARN", elevator.getId(),
                        remaining + " passenger(s) boarded " + elevator.getName() + " — elevator is now FULL ("
                                + elevator.getMaxCapacity() + "/" + elevator.getMaxCapacity() + "). "
                                + leftBehind + " passenger(s) re-queued at Floor " + currentFloor + ".");
            }
        }
    }

    private void assignPendingRequests() {
        List<FloorRequest> unassigned = requests.stream()
                .filter(r -> r.getStatus() == RequestStatus.PENDING)
                .sorted(Comparator.comparingLong(FloorRequest::getId))
                .toList();

        for (FloorRequest req : unassigned) {
            Optional<Elevator> best = selectBestElevator(req.getFloor(), req.getDirection());
            best.ifPresent(elevator -> assignRequestToElevator(req, elevator));
        }
    }

    private void assignRequestToElevator(FloorRequest request, Elevator elevator) {
        request.setAssignedElevatorId(elevator.getId());
        request.setStatus(RequestStatus.ASSIGNED);
        elevator.addDestination(request.getFloor());
        updateDirectionIfIdle(elevator);
        logEvent("INFO", elevator.getId(),
                "Floor " + request.getFloor() + " requested " + request.getDirection()
                        + " (" + request.getPassengerCount() + " passenger"
                        + (request.getPassengerCount() > 1 ? "s" : "") + ") — assigned to " + elevator.getName() + ".");
    }

    /**
     * Selects the best available elevator using a score balancing:
     * 1. Already at the requested floor (IDLE or matching direction)
     * 2. Already moving toward the requested floor in the same direction
     * 3. Nearest IDLE elevator
     * 4. Moving opposite or away (estimated turnaround travel)
     */
    private Optional<Elevator> selectBestElevator(int targetFloor, Direction reqDirection) {
        return elevators.values().stream()
                .filter(Elevator::isAvailableForPickup)
                .min(Comparator
                        .comparingDouble((Elevator e) -> computeDispatchScore(e, targetFloor, reqDirection))
                        .thenComparingInt(e -> e.getDestinationFloors().size())
                        .thenComparingInt(Elevator::getPassengerCount)
                        .thenComparing(Elevator::getId));
    }

    private double computeDispatchScore(Elevator elevator, int targetFloor, Direction reqDirection) {
        int current = elevator.getCurrentFloor();
        int distance = Math.abs(current - targetFloor);
        int stops = elevator.getDestinationFloors().size();
        Direction dir = elevator.getDirection();

        // Already at the requested floor
        if (current == targetFloor) {
            if (dir == Direction.IDLE) {
                return 0.0;
            }
            if (dir == reqDirection) {
                return 0.25;
            }
        }

        // Idle elevator: straightforward distance score
        if (dir == Direction.IDLE) {
            return distance + (stops * 0.2);
        }

        // Moving UP toward a floor above in the same UP direction
        if (dir == Direction.UP && reqDirection == Direction.UP && targetFloor > current) {
            return Math.max(0.3, distance - 1.2) + (stops * 0.25);
        }

        // Moving DOWN toward a floor below in the same DOWN direction
        if (dir == Direction.DOWN && reqDirection == Direction.DOWN && targetFloor < current) {
            return Math.max(0.3, distance - 1.2) + (stops * 0.25);
        }

        // Moving toward target floor or away in opposite direction: estimate turnaround cost
        if (dir == Direction.UP) {
            int farthestUp = elevator.getDestinationFloors().stream()
                    .mapToInt(Integer::intValue)
                    .max()
                    .orElse(current);
            int turnaround = Math.abs(farthestUp - current) + Math.abs(farthestUp - targetFloor);
            return turnaround + 2.5 + (stops * 0.3);
        } else {
            int farthestDown = elevator.getDestinationFloors().stream()
                    .mapToInt(Integer::intValue)
                    .min()
                    .orElse(current);
            int turnaround = Math.abs(current - farthestDown) + Math.abs(targetFloor - farthestDown);
            return turnaround + 2.5 + (stops * 0.3);
        }
    }

    private void updateDirectionIfIdle(Elevator elevator) {
        if (elevator.getDirection() == Direction.IDLE && elevator.hasDestinations()) {
            recalculateDirection(elevator);
        }
    }

    private void recalculateDirection(Elevator elevator) {
        if (!elevator.hasDestinations()) {
            elevator.setDirection(Direction.IDLE);
            return;
        }
        int current = elevator.getCurrentFloor();
        boolean hasAbove = elevator.getDestinationFloors().stream().anyMatch(f -> f > current);
        boolean hasBelow = elevator.getDestinationFloors().stream().anyMatch(f -> f < current);

        if (elevator.getDirection() == Direction.UP) {
            if (hasAbove) {
                elevator.setDirection(Direction.UP);
            } else if (hasBelow) {
                elevator.setDirection(Direction.DOWN);
            } else {
                elevator.setDirection(Direction.IDLE);
            }
        } else if (elevator.getDirection() == Direction.DOWN) {
            if (hasBelow) {
                elevator.setDirection(Direction.DOWN);
            } else if (hasAbove) {
                elevator.setDirection(Direction.UP);
            } else {
                elevator.setDirection(Direction.IDLE);
            }
        } else {
            // Was IDLE: move toward nearest destination (prefer UP on tie).
            int nearest = elevator.getDestinationFloors().stream()
                    .min(Comparator.comparingInt((Integer f) -> Math.abs(f - current))
                            .thenComparing(Comparator.reverseOrder()))
                    .orElse(current);
            if (nearest > current) {
                elevator.setDirection(Direction.UP);
            } else if (nearest < current) {
                elevator.setDirection(Direction.DOWN);
            } else {
                elevator.setDirection(Direction.IDLE);
            }
        }
    }

    private Elevator findElevator(String id) {
        if (id == null) {
            throw new ElevatorNotFoundException("Elevator ID is required.");
        }
        Elevator elevator = elevators.get(id.trim().toUpperCase(Locale.ROOT));
        if (elevator == null) {
            throw new ElevatorNotFoundException("Elevator '" + id + "' not found. Valid IDs are A and B.");
        }
        return elevator;
    }

    private void validateFloor(int floor) {
        if (floor < minFloor || floor > maxFloor) {
            throw new InvalidRequestException("Floor must be between " + minFloor + " and " + maxFloor + ".");
        }
    }

    private void logEvent(String level, String elevatorId, String message) {
        activityLogs.addFirst(ActivityLogEntry.of(logIdGenerator.getAndIncrement(), level, elevatorId, message));
        while (activityLogs.size() > maxLogs) {
            activityLogs.removeLast();
        }
    }
}
