package com.bidglass.config;

import com.bidglass.concurrency.KeyedLockRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables scheduling and registers shared domain concurrency beans.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {

    @Bean
    public KeyedLockRegistry<Long> auctionLockRegistry() {
        return new KeyedLockRegistry<>();
    }
}
