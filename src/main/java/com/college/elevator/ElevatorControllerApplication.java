package com.college.elevator;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ElevatorControllerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ElevatorControllerApplication.class, args);
    }
}
