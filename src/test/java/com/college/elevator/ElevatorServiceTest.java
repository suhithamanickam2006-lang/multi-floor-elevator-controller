package com.college.elevator;

import com.college.elevator.dto.ActionResultResponse;
import com.college.elevator.dto.ElevatorResponseDto;
import com.college.elevator.dto.SystemStatusResponse;
import com.college.elevator.exception.CapacityExceededException;
import com.college.elevator.exception.InvalidRequestException;
import com.college.elevator.model.Direction;
import com.college.elevator.model.DoorStatus;
import com.college.elevator.model.OperationalStatus;
import com.college.elevator.service.ElevatorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ElevatorServiceTest {

    private ElevatorService service;

    @BeforeEach
    void setUp() {
        service = new ElevatorService(1, 5, 8, 150);
    }

    @Test
    @DisplayName("Scenario 1: Request elevator from Floor 3")
    void scenario1_requestFromFloor3() {
        ActionResultResponse res = service.requestElevator(3, Direction.UP, 1);

        assertTrue(res.success());
        assertFalse(res.duplicate());
        assertNotNull(res.assignedElevatorId());
        assertEquals("A", res.assignedElevatorId(), "Equidistant tie should assign Elevator A");

        // Advance two ticks: 1->2, 2->3 (doors open on arrival)
        service.stepSimulation();
        service.stepSimulation();

        ElevatorResponseDto elevA = service.getElevatorById("A");
        assertEquals(3, elevA.currentFloor());
        assertEquals(DoorStatus.OPEN, elevA.doorStatus());
        assertEquals(1, elevA.passengerCount());
    }

    @Test
    @DisplayName("Scenario 2: Request Floor 5 from Floor 1")
    void scenario2_requestFloor5FromFloor1() {
        ActionResultResponse req = service.requestElevator(1, Direction.UP, 1);
        assertEquals("A", req.assignedElevatorId());

        // Pick up passenger on Floor 1
        service.stepSimulation();
        assertEquals(DoorStatus.OPEN, service.getElevatorById("A").doorStatus());
        assertEquals(1, service.getElevatorById("A").passengerCount());

        // Select destination Floor 5
        service.addDestination("A", 5, 0);

        // Close doors (tick 2), then move 1->2->3->4->5 (ticks 3..6)
        for (int i = 0; i < 5; i++) {
            service.stepSimulation();
        }

        ElevatorResponseDto elevA = service.getElevatorById("A");
        assertEquals(5, elevA.currentFloor());
        assertEquals(DoorStatus.OPEN, elevA.doorStatus());
        assertTrue(elevA.destinationFloors().isEmpty());
    }

    @Test
    @DisplayName("Scenario 3: Multiple floors request elevators simultaneously without losing requests")
    void scenario3_simultaneousRequests() {
        service.requestElevator(2, Direction.UP, 1);
        service.requestElevator(4, Direction.DOWN, 1);
        service.requestElevator(3, Direction.UP, 1);
        service.requestElevator(5, Direction.DOWN, 1);

        SystemStatusResponse status = service.getSystemStatus();
        assertEquals(4, status.pendingRequests().size());

        // Step until all requests are completed
        for (int i = 0; i < 20; i++) {
            status = service.stepSimulation();
            if (status.pendingRequests().isEmpty()) {
                break;
            }
        }

        assertTrue(status.pendingRequests().isEmpty(), "All queued requests should be served");
        assertEquals(4, status.completedRequestCount());
    }

    @Test
    @DisplayName("Scenario 4: Both elevators receive different requests and move independently")
    void scenario4_independentOperation() {
        ActionResultResponse r1 = service.requestElevator(2, Direction.UP, 1);
        ActionResultResponse r2 = service.requestElevator(4, Direction.DOWN, 1);

        assertEquals("A", r1.assignedElevatorId());
        assertEquals("B", r2.assignedElevatorId());

        service.stepSimulation();

        ElevatorResponseDto elevA = service.getElevatorById("A");
        ElevatorResponseDto elevB = service.getElevatorById("B");

        assertEquals(2, elevA.currentFloor());
        assertEquals(DoorStatus.OPEN, elevA.doorStatus());
        assertEquals(4, elevB.currentFloor());
        assertEquals(DoorStatus.OPEN, elevB.doorStatus());
    }

    @Test
    @DisplayName("Scenario 5: Elevator already moving UP receives another UP request along its path")
    void scenario5_movingUpReceivesRequest() {
        service.addDestination("A", 5, 1);
        service.stepSimulation(); // A moves to Floor 2 (direction UP)

        assertEquals(2, service.getElevatorById("A").currentFloor());
        assertEquals(Direction.UP, service.getElevatorById("A").direction());

        ActionResultResponse res = service.requestElevator(3, Direction.UP, 1);
        assertEquals("A", res.assignedElevatorId(), "Elevator A already heading UP toward Floor 3 should be preferred");

        service.stepSimulation(); // A moves to Floor 3 and opens doors
        ElevatorResponseDto elevA = service.getElevatorById("A");
        assertEquals(3, elevA.currentFloor());
        assertEquals(DoorStatus.OPEN, elevA.doorStatus());
        assertTrue(elevA.destinationFloors().contains(5), "Destination 5 should remain queued");
    }

    @Test
    @DisplayName("Scenario 6: Elevator reaches maximum capacity and prevents extra passengers")
    void scenario6_maxCapacityEnforcement() {
        service.updatePassengers("A", "ENTER", 8);
        ElevatorResponseDto elevA = service.getElevatorById("A");
        assertTrue(elevA.full());
        assertEquals(8, elevA.passengerCount());
        assertEquals(OperationalStatus.FULL, elevA.operationalStatus());

        assertThrows(CapacityExceededException.class,
                () -> service.updatePassengers("A", "ENTER", 1));

        assertThrows(CapacityExceededException.class,
                () -> service.addDestination("A", 4, 1));

        // New hall call should NOT be assigned to full Elevator A
        ActionResultResponse res = service.requestElevator(2, Direction.UP, 1);
        assertEquals("B", res.assignedElevatorId(), "Full elevator A must be skipped in favor of Elevator B");

        // When both are full, request stays PENDING in queue
        service.updatePassengers("B", "ENTER", 8);
        ActionResultResponse queued = service.requestElevator(3, Direction.DOWN, 1);
        assertNull(queued.assignedElevatorId());
        assertTrue(queued.systemStatus().logs().stream()
                .anyMatch(l -> l.message().toLowerCase().contains("full")));

        // Exiting a passenger frees Elevator A and auto-assigns pending request
        service.updatePassengers("A", "EXIT", 1);
        assertFalse(service.getElevatorById("A").full());
        assertTrue(service.getSystemStatus().pendingRequests().stream()
                .anyMatch(r -> r.floor() == 3 && "A".equals(r.assignedElevatorId())));
    }

    @Test
    @DisplayName("Scenario 7: Elevator reaches destination, opens doors, then closes before continuing")
    void scenario7_doorOpenAndCloseCycle() {
        service.addDestination("A", 2, 1);
        service.addDestination("A", 4, 0);

        // Tick 1: moves 1->2, opens doors
        service.stepSimulation();
        assertEquals(2, service.getElevatorById("A").currentFloor());
        assertEquals(DoorStatus.OPEN, service.getElevatorById("A").doorStatus());

        // Tick 2: closes doors before moving on
        service.stepSimulation();
        assertEquals(2, service.getElevatorById("A").currentFloor());
        assertEquals(DoorStatus.CLOSED, service.getElevatorById("A").doorStatus());

        // Tick 3: moves 2->3
        service.stepSimulation();
        assertEquals(3, service.getElevatorById("A").currentFloor());
        assertEquals(DoorStatus.CLOSED, service.getElevatorById("A").doorStatus());

        // Tick 4: moves 3->4, opens doors
        service.stepSimulation();
        assertEquals(4, service.getElevatorById("A").currentFloor());
        assertEquals(DoorStatus.OPEN, service.getElevatorById("A").doorStatus());
    }

    @Test
    @DisplayName("Scenario 8: Both elevators idle and receive requests — nearest chosen")
    void scenario8_bothIdleNearestChosen() {
        assertEquals(Direction.IDLE, service.getElevatorById("A").direction());
        assertEquals(Direction.IDLE, service.getElevatorById("B").direction());

        ActionResultResponse nearA = service.requestElevator(2, Direction.UP, 1);
        assertEquals("A", nearA.assignedElevatorId());

        service.resetSimulation();
        ActionResultResponse nearB = service.requestElevator(4, Direction.DOWN, 1);
        assertEquals("B", nearB.assignedElevatorId());
    }

    @Test
    @DisplayName("Validation & Duplicate Stop Prevention")
    void validationAndDuplicates() {
        assertThrows(InvalidRequestException.class, () -> service.requestElevator(1, Direction.DOWN, 1));
        assertThrows(InvalidRequestException.class, () -> service.requestElevator(5, Direction.UP, 1));
        assertThrows(InvalidRequestException.class, () -> service.requestElevator(0, Direction.UP, 1));
        assertThrows(InvalidRequestException.class, () -> service.requestElevator(6, Direction.DOWN, 1));

        ActionResultResponse first = service.requestElevator(3, Direction.UP, 1);
        ActionResultResponse duplicate = service.requestElevator(3, Direction.UP, 1);

        assertFalse(first.duplicate());
        assertTrue(duplicate.duplicate());
        assertEquals(1, service.getSystemStatus().pendingRequests().size());
    }
}
