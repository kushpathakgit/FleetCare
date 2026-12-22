package com.fleetcare;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class FleetCareApplication {

    public static void main(String[] args) {
        SpringApplication.run(FleetCareApplication.class, args);
    }
}
