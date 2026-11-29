package com.bidglass.concurrency;

import com.bidglass.lab.LabModels.JvmInfo;
import com.bidglass.lab.LabModels.LabResult;
import com.bidglass.lab.LabModels.LabRow;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Demonstrates lost updates with an unsynchronized counter vs a synchronized counter.
 * // CONCEPT [P4: Thread synchronization] — contrasts race condition (lost updates) against synchronized correctness
 */
@Component
public class RaceConditionDemo {

    private int unsafeCounter = 0;
    private int safeCounter = 0;

    private synchronized void incrementSafe() {
        safeCounter++;
    }

    public LabResult run(int threadsCount, int incrementsPerThread) throws InterruptedException {
        int threads = Math.max(2, Math.min(64, threadsCount));
        int perThread = Math.max(1000, Math.min(50_000, incrementsPerThread));
        int expected = threads * perThread;

        unsafeCounter = 0;
        long t0 = System.nanoTime();
        runWorkers(threads, () -> {
            for (int i = 0; i < perThread; i++) {
                unsafeCounter++;
            }
        });
        double unsafeMs = (System.nanoTime() - t0) / 1_000_000.0;

        safeCounter = 0;
        long t1 = System.nanoTime();
        runWorkers(threads, () -> {
            for (int i = 0; i < perThread; i++) {
                incrementSafe();
            }
        });
        double safeMs = (System.nanoTime() - t1) / 1_000_000.0;

        int lostUpdates = expected - unsafeCounter;

        LabRow unsafeRow = new LabRow(
                "Unsafe counter (unsynchronized)",
                round3(unsafeMs), 0, round3(unsafeMs), round3(unsafeMs),
                String.format("expected=%d, actual=%d, lost=%d", expected, unsafeCounter, lostUpdates)
        );
        LabRow safeRow = new LabRow(
                "Synchronized counter",
                round3(safeMs), 0, round3(safeMs), round3(safeMs),
                String.format("expected=%d, actual=%d, lost=%d", expected, safeCounter, expected - safeCounter)
        );

        return new LabResult("race", expected, 1, List.of(unsafeRow, safeRow), JvmInfo.current());
    }

    private void runWorkers(int count, Runnable task) throws InterruptedException {
        List<Thread> workers = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            Thread t = new Thread(task, "race-worker-" + i);
            workers.add(t);
            t.start();
        }
        for (Thread t : workers) {
            t.join();
        }
    }

    private double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}
