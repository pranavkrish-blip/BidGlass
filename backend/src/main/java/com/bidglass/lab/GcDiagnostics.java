package com.bidglass.lab;

import org.springframework.stereotype.Component;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Inspects JVM heap memory, GarbageCollectorMXBean metrics, and live thread counts.
 * // CONCEPT [P1: JVM GC behaviour] — queries Runtime memory and GarbageCollectorMXBean stats
 */
@Component
public class GcDiagnostics {

    public Map<String, Object> snapshot(boolean triggerGc) {
        if (triggerGc) {
            // CONCEPT [P1: JVM GC behaviour] — System.gc() is strictly a hint to the JVM, never guaranteed
            System.gc();
        }

        Runtime rt = Runtime.getRuntime();
        long totalMb = rt.totalMemory() / (1024 * 1024);
        long freeMb = rt.freeMemory() / (1024 * 1024);
        long maxMb = rt.maxMemory() / (1024 * 1024);
        long usedMb = totalMb - freeMb;

        List<Map<String, Object>> gcBeans = new ArrayList<>();
        for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            gcBeans.add(Map.of(
                    "name", bean.getName(),
                    "collectionCount", bean.getCollectionCount(),
                    "collectionTimeMs", bean.getCollectionTime()
            ));
        }

        ThreadMXBean threadBean = ManagementFactory.getThreadMXBean();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("javaVersion", System.getProperty("java.version"));
        result.put("availableProcessors", rt.availableProcessors());
        result.put("heapUsedMb", usedMb);
        result.put("heapTotalMb", totalMb);
        result.put("heapFreeMb", freeMb);
        result.put("heapMaxMb", maxMb);
        result.put("activeThreads", threadBean.getThreadCount());
        result.put("daemonThreads", threadBean.getDaemonThreadCount());
        result.put("gcRequested", triggerGc);
        result.put("gcNote", "System.gc() is only a hint to the JVM; actual collection timing is decided by the GC.");
        result.put("collectors", gcBeans);
        return result;
    }
}
