# Multi-Floor Elevator Controller

A complete full-stack Java Spring Boot + HTML/CSS/JavaScript elevator management and simulation system for a **5-floor college building** with **2 independent elevators (Elevator A & Elevator B)**.

## Overview

- **Floors:** 5 (Floor 1: Main Lobby to Floor 5: Research Labs)
- **Elevators:** Elevator A (starts at Floor 1) and Elevator B (starts at Floor 5)
- **Capacity:** 8 passengers per elevator
- **Storage:** In-memory (no external database required)
- **Dispatch Algorithm:** Smart scoring preferring:
  1. Available elevator already at the requested floor (`IDLE` or moving same direction)
  2. Elevator already moving toward the requested floor in the same direction
  3. Nearest `IDLE` elevator
  4. Elevator with the lowest turnaround travel distance
- **Movement:** LOOK-style one-floor-per-tick movement with explicit `OPEN` → `CLOSE` → `MOVE` door cycles and duplicate-stop prevention.

## Project Structure

```text
multi-floor-elevator-controller/
├── pom.xml
├── README.md
└── src/
    ├── main/
    │   ├── java/com/college/elevator/
    │   │   ├── ElevatorControllerApplication.java
    │   │   ├── controller/
    │   │   │   └── ElevatorController.java
    │   │   ├── dto/
    │   │   │   ├── ActionResultResponse.java
    │   │   │   ├── ApiErrorResponse.java
    │   │   │   ├── DestinationRequestDto.java
    │   │   │   ├── DoorActionDto.java
    │   │   │   ├── ElevatorRequestDto.java
    │   │   │   ├── ElevatorResponseDto.java
    │   │   │   ├── FloorRequestResponseDto.java
    │   │   │   ├── MaintenanceRequestDto.java
    │   │   │   ├── PassengerActionDto.java
    │   │   │   ├── SimulationStartDto.java
    │   │   │   └── SystemStatusResponse.java
    │   │   ├── exception/
    │   │   │   ├── CapacityExceededException.java
    │   │   │   ├── ElevatorNotFoundException.java
    │   │   │   ├── GlobalExceptionHandler.java
    │   │   │   └── InvalidRequestException.java
    │   │   ├── model/
    │   │   │   ├── ActivityLogEntry.java
    │   │   │   ├── Direction.java
    │   │   │   ├── DoorStatus.java
    │   │   │   ├── Elevator.java
    │   │   │   ├── FloorRequest.java
    │   │   │   ├── OperationalStatus.java
    │   │   │   └── RequestStatus.java
    │   │   └── service/
    │   │       └── ElevatorService.java
    │   └── resources/
    │       ├── application.properties
    │       └── static/
    │           ├── index.html
    │           ├── style.css
    │           └── script.js
    └── test/
        └── java/com/college/elevator/
            ├── ElevatorControllerApiTest.java
            └── ElevatorServiceTest.java
```

## How to Run

### Prerequisites
- Java 21+ (`java -version` to verify)
- Maven is **optional** — the project includes the Maven Wrapper (`mvnw` / `mvnw.cmd`).

### Run Tests
```bash
cd multi-floor-elevator-controller
# Windows (PowerShell / CMD)
.\mvnw.cmd test

# macOS / Linux
./mvnw test
```

### Start the Application
```bash
cd multi-floor-elevator-controller
# Windows (PowerShell / CMD)
.\mvnw.cmd spring-boot:run

# macOS / Linux
./mvnw spring-boot:run
```

Then open **http://localhost:8080** in your browser.

### Package Executable JAR (optional)
```bash
# Windows
.\mvnw.cmd clean package
java -jar target/multi-floor-elevator-controller-1.0.0.jar

# macOS / Linux
./mvnw clean package
java -jar target/multi-floor-elevator-controller-1.0.0.jar
```

## REST API Documentation

Base URL: `/api`

| Method | Endpoint | Description | Example Request Body |
| --- | --- | --- | --- |
| `GET` | `/api/status` | Full snapshot (elevators, pending queue, logs, tick count, auto-run flag) | — |
| `GET` | `/api/elevators` | Current status of both elevators | — |
| `GET` | `/api/elevators/{id}` | Status of a single elevator (`A` or `B`) | — |
| `POST` | `/api/elevators/request` | Request an elevator from a floor (`UP`/`DOWN`) | `{"floor": 3, "direction": "UP", "passengerCount": 1}` |
| `POST` | `/api/elevators/{id}/destination` | Add destination floor inside an elevator (optional boarding count) | `{"floor": 5, "passengerCount": 1}` |
| `POST` | `/api/elevators/{id}/passengers` | Board (`ENTER`) or exit (`EXIT`) passengers | `{"action": "ENTER", "count": 2}` |
| `POST` | `/api/elevators/{id}/doors` | Manually `OPEN` or `CLOSE` elevator doors | `{"action": "OPEN"}` |
| `POST` | `/api/elevators/{id}/maintenance` | Toggle elevator maintenance mode | `{"maintenance": true}` |
| `GET` | `/api/requests?status=ACTIVE` | List requests (`ACTIVE`, `PENDING`, `ASSIGNED`, `COMPLETED`, `ALL`) | — |
| `GET` | `/api/logs?limit=50` | Fetch latest activity log entries | — |
| `POST` | `/api/simulation/step` | Advance simulation by 1 tick | — |
| `POST` | `/api/simulation/start` | Start backend auto-simulation | `{"intervalMs": 1200}` |
| `POST` | `/api/simulation/stop` | Pause backend auto-simulation | — |
| `POST` | `/api/simulation/reset` | Reset elevators, queues, and logs to initial state | — |

### Error Status Codes
- `400 Bad Request` — Invalid floor, invalid direction (e.g. `DOWN` from Floor 1 or `UP` from Floor 5), or elevator under maintenance.
- `404 Not Found` — Unknown elevator ID.
- `409 Conflict` — Elevator is at maximum capacity (`8/8`) or cannot fit the requested number of passengers.

## Verified Test Scenarios

1. Person requests an elevator from Floor 3 (equidistant tie assigns Elevator A, arrives in 2 ticks, opens doors).
2. Person requests Floor 5 from Floor 1 (Elevator A boards passenger, travels 1→2→3→4→5, opens doors at Floor 5).
3. Multiple floors request elevators simultaneously (all 4 requests preserved in queue and served).
4. Both elevators receive different requests (Floor 2 UP → A, Floor 4 DOWN → B; both operate independently on the same tick).
5. Elevator already moving UP receives another UP request along its path (Elevator A preferred over idle B; keeps Floor 5 queued).
6. Elevator reaches maximum capacity (rejects extra boarding with HTTP 409, skips full elevator for new hall calls, re-queues when both full, auto-assigns when space frees up).
7. Elevator reaches destination and opens doors, then closes doors on the next tick before continuing.
8. Both elevators idle and receive requests (nearest available elevator chosen for each request).
9. Validation & duplicate-stop prevention.
