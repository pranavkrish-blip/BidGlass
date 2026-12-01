package com.bidglass.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Shared managed executors for SSE heartbeat timing and bounded heartbeat delivery.
 * // CONCEPT [P4: Thread creation] — daemon thread factories name timer and delivery workers
 */
@Configuration(proxyBeanMethods = false)
public class SseHeartbeatConfiguration {

    static final int SCHEDULER_THREADS = 2;
    static final int DELIVERY_THREADS = 8;
    static final int DELIVERY_QUEUE_CAPACITY = 256;

    @Bean(destroyMethod = "shutdownNow")
    public ScheduledExecutorService sseHeartbeatScheduler() {
        return Executors.newScheduledThreadPool(SCHEDULER_THREADS, daemonThreadFactory("bidglass-sse-heartbeat-"));
    }

    @Bean(destroyMethod = "shutdownNow")
    public ExecutorService sseHeartbeatExecutor() {
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                DELIVERY_THREADS,
                DELIVERY_THREADS,
                60L,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(DELIVERY_QUEUE_CAPACITY),
                daemonThreadFactory("bidglass-sse-delivery-"),
                new ThreadPoolExecutor.AbortPolicy()
        );
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    private ThreadFactory daemonThreadFactory(String namePrefix) {
        AtomicInteger threadNumber = new AtomicInteger();
        return task -> {
            Thread thread = new Thread(task, namePrefix + threadNumber.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
    }
}
