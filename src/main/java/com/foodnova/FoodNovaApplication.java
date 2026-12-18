package com.foodnova;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class FoodNovaApplication {
    public static void main(String[] args) {
        SpringApplication.run(FoodNovaApplication.class, args);
    }
}
