package com.bidglass.lab;

import com.bidglass.lab.LabModels.JvmInfo;
import com.bidglass.lab.LabModels.LabResult;
import com.bidglass.lab.LabModels.LabRow;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Benchmarks primitive int[] vs boxed Integer[] heap footprint and summation speed.
 * // CONCEPT [P1: Primitive arrays vs object overhead] — compares int[] vs Integer[] heap MB & access time
 * // CONCEPT [P4: Wrapper classes, autoboxing/unboxing] — contrasts unboxed int summation vs boxed Integer
 */
@Component
public class MemoryLab {

    public LabResult run(int requestedN) {
        int n = Math.max(10_000, Math.min(2_000_000, requestedN));
        int runs = 5;
        int warmup = 2;

        LabRow primitiveRow = LabModels.measure("int[] (primitive array)", warmup, runs, () -> {
            long before = usedHeapBytes();
            int[] arr = new int[n];
            long sum = 0;
            for (int i = 0; i < n; i++) {
                arr[i] = i;
                sum += arr[i];
            }
            long deltaKb = Math.max(0, (usedHeapBytes() - before) / 1024);
            return String.format("~%.2f MB delta, sum=%d", deltaKb / 1024.0, sum);
        });

        LabRow boxedRow = LabModels.measure("Integer[] (object array)", warmup, runs, () -> {
            long before = usedHeapBytes();
            Integer[] arr = new Integer[n];
            long sum = 0;
            for (int i = 0; i < n; i++) {
                // CONCEPT [P4: Wrapper classes, autoboxing/unboxing] — autoboxing int -> Integer + object header overhead
                arr[i] = Integer.valueOf(i);
                sum += arr[i];
            }
            long deltaKb = Math.max(0, (usedHeapBytes() - before) / 1024);
            return String.format("~%.2f MB delta, sum=%d", deltaKb / 1024.0, sum);
        });

        return new LabResult("memory", n, runs, List.of(primitiveRow, boxedRow), JvmInfo.current());
    }

    private long usedHeapBytes() {
        Runtime rt = Runtime.getRuntime();
        return rt.totalMemory() - rt.freeMemory();
    }
}
