package com.bidglass.util;

/**
 * Simple application metrics counter.
 * // CONCEPT [P1: static & final] — static counter with static synchronized increment
 * // CONCEPT [P4: Thread synchronization] — static synchronized ensures thread-safe counter updates
 */
public final class Metrics {

    // CONCEPT [P1: static & final] — static fields shared across all callers
    private static long totalBids = 0;
    private static long totalLogins = 0;
    private static long totalRegistrations = 0;

    private Metrics() {}

    /**
     * Thread-safe bid counter increment.
     * // CONCEPT [P4: Thread synchronization] — static synchronized method prevents race conditions on the counter
     */
    public static synchronized void incrementBids() {
        totalBids++;
    }

    public static synchronized void incrementLogins() {
        totalLogins++;
    }

    public static synchronized void incrementRegistrations() {
        totalRegistrations++;
    }

    public static synchronized long getTotalBids() {
        return totalBids;
    }

    public static synchronized long getTotalLogins() {
        return totalLogins;
    }

    public static synchronized long getTotalRegistrations() {
        return totalRegistrations;
    }

    public static synchronized void reset() {
        totalBids = 0;
        totalLogins = 0;
        totalRegistrations = 0;
    }
}
