package com.bidglass.concurrency;

import com.bidglass.service.ClosingService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Background daemon thread that periodically closes expired auctions.
 * // CONCEPT [P4: Thread creation] — creates a named Thread running a Runnable loop
 * // CONCEPT [P4: Thread priorities] — sets MAX_PRIORITY (documented: OS thread priority is only a scheduler hint)
 * // CONCEPT [P4: join()] — shutdown path interrupts and calls join(timeout) to wait cleanly
 */
@Component
public class AuctionClosingScheduler implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(AuctionClosingScheduler.class);
    private static final long POLL_INTERVAL_MS = 5000L;
    private static final long SHUTDOWN_JOIN_MS = 3000L;

    private final ClosingService closingService;
    private volatile boolean running = false;
    private Thread workerThread;

    public AuctionClosingScheduler(ClosingService closingService) {
        this.closingService = closingService;
    }

    @PostConstruct
    public void start() {
        running = true;
        // CONCEPT [P4: Thread creation] — explicit named Thread instance
        workerThread = new Thread(this, "bidglass-closing-scheduler");
        workerThread.setDaemon(true);
        // CONCEPT [P4: Thread priorities] — elevated priority (note: JVM/OS treats priority strictly as a hint)
        workerThread.setPriority(Thread.MAX_PRIORITY);
        workerThread.start();
        log.info("Started {} with priority {}", workerThread.getName(), workerThread.getPriority());
    }

    @Override
    public void run() {
        while (running) {
            try {
                closingService.processDueAuctions();
                Thread.sleep(POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception ex) {
                log.error("Error in AuctionClosingScheduler cycle", ex);
                try {
                    Thread.sleep(POLL_INTERVAL_MS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    @PreDestroy
    public void stop() {
        running = false;
        if (workerThread != null && workerThread.isAlive()) {
            workerThread.interrupt();
            try {
                // CONCEPT [P4: join()] — wait up to 3 seconds for scheduler thread to terminate cleanly
                workerThread.join(SHUTDOWN_JOIN_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        log.info("Stopped AuctionClosingScheduler");
    }
}
