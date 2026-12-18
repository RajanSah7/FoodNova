package com.foodnova;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class FoodNovaApplication {
    public static void main(String[] args) {
        // All times are canteen wall-clock times stored as DATETIME with no conversion.
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(
                System.getenv().getOrDefault("FOODNOVA_ZONE", "Asia/Kolkata")));
        SpringApplication.run(FoodNovaApplication.class, args);
    }
}
