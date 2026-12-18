package com.foodnova.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** All wall-clock reads go through this Clock so tests can pin time (e.g. 12:34). */
@Configuration
public class TimeConfig {
    @Bean
    public Clock clock(@Value("${foodnova.zone:Asia/Kolkata}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
