package com.college.elevator;

import com.college.elevator.service.ElevatorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ElevatorControllerApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ElevatorService elevatorService;

    @BeforeEach
    void reset() {
        elevatorService.resetSimulation();
    }

    @Test
    @DisplayName("GET /api/status returns both elevators and initial floors")
    void getStatus() throws Exception {
        mockMvc.perform(get("/api/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minFloor").value(1))
                .andExpect(jsonPath("$.maxFloor").value(5))
                .andExpect(jsonPath("$.elevators.length()").value(2))
                .andExpect(jsonPath("$.elevators[0].id").value("A"))
                .andExpect(jsonPath("$.elevators[0].currentFloor").value(1))
                .andExpect(jsonPath("$.elevators[1].id").value("B"))
                .andExpect(jsonPath("$.elevators[1].currentFloor").value(5));
    }

    @Test
    @DisplayName("POST /api/elevators/request validates bad floor and accepts valid call")
    void requestElevatorEndpoint() throws Exception {
        mockMvc.perform(post("/api/elevators/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"floor\":1,\"direction\":\"DOWN\",\"passengerCount\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Floor 1 only supports UP requests."));

        mockMvc.perform(post("/api/elevators/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"floor\":3,\"direction\":\"UP\",\"passengerCount\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedElevatorId").value("A"))
                .andExpect(jsonPath("$.duplicate").value(false));
    }

    @Test
    @DisplayName("POST /api/elevators/{id}/passengers returns 409 when capacity reached")
    void capacityConflictResponse() throws Exception {
        mockMvc.perform(post("/api/elevators/A/passengers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"ENTER\",\"count\":8}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/elevators/A/passengers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"ENTER\",\"count\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Capacity Exceeded"));
    }

    @Test
    @DisplayName("GET /api/elevators/Z returns 404 Not Found")
    void unknownElevatorReturns404() throws Exception {
        mockMvc.perform(get("/api/elevators/Z"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("POST /api/simulation/step advances elevator toward destination")
    void stepSimulationMovesElevator() throws Exception {
        mockMvc.perform(post("/api/elevators/A/destination")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"floor\":3,\"passengerCount\":1}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/simulation/step"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tickCount").value(1))
                .andExpect(jsonPath("$.elevators[0].currentFloor").value(2));
    }
}
