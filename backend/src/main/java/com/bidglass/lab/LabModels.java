package com.bidglass.lab;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Shared DTO and statistical timing harness (warm-up + timed runs) for all Benchmark Lab experiments.
 */
public final class LabModels {

    private LabModels() {}

    public record LabRow(
            String variant,
            double meanMs,
            double stdDevMs,
            double minMs,
            double maxMs,
            String extra
    ) {}

    public record JvmInfo(String version, long heapMaxMb) {
        public static JvmInfo current() {
            long maxMb = Runtime.getRuntime().maxMemory() / (1024 * 1024);
            return new JvmInfo(System.getProperty("java.version"), maxMb);
        }
    }

    public record LabResult(
            String experiment,
            int n,
            int runs,
            List<LabRow> rows,
            JvmInfo jvm
    ) {}

    public static LabRow measure(String variant, int warmupRuns, int timedRuns, Supplier<String> action) {
        for (int i = 0; i < warmupRuns; i++) {
            action.get();
        }

        List<Double> samples = new ArrayList<>(timedRuns);
        String lastExtra = "";
        for (int i = 0; i < timedRuns; i++) {
            long start = System.nanoTime();
            lastExtra = action.get();
            long elapsedNs = System.nanoTime() - start;
            samples.add(elapsedNs / 1_000_000.0);
        }

        double sum = 0;
        double min = Double.MAX_VALUE;
        double max = 0;
        for (double s : samples) {
            sum += s;
            if (s < min) min = s;
            if (s > max) max = s;
        }
        double mean = sum / timedRuns;
        double variance = 0;
        for (double s : samples) {
            variance += (s - mean) * (s - mean);
        }
        double stdDev = Math.sqrt(variance / timedRuns);

        return new LabRow(
                variant,
                round3(mean),
                round3(stdDev),
                round3(min),
                round3(max),
                lastExtra
        );
    }

    private static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}
