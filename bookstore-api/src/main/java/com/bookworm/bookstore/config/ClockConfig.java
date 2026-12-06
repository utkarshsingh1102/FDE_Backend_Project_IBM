package com.bookworm.bookstore.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** The application {@link Clock} (zone Asia/Kolkata). Tests replace it with a {@code @Primary MutableClock}. */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock(BookwormProperties properties) {
        return Clock.system(ZoneId.of(properties.timezone()));
    }
}
