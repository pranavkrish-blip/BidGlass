package com.bidglass.lab;

import com.bidglass.lab.LabModels.JvmInfo;
import com.bidglass.lab.LabModels.LabResult;
import com.bidglass.lab.LabModels.LabRow;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Benchmarks ArrayList vs LinkedList, HashSet vs TreeSet, and HashMap vs TreeMap.
 * // CONCEPT [P5: Collections benchmarking] — empirical mean/stddev comparison across Java collection types
 */
@Component
public class CollectionsLab {

    public LabResult run(int requestedN) {
        int n = Math.max(10_000, Math.min(1_000_000, requestedN));
        int runs = 5;
        int warmup = 2;

        // Random access probes capped for LinkedList so O(n^2) doesn't hang
        int getProbes = Math.min(2000, n);

        LabRow arrayListRow = LabModels.measure("ArrayList (insert + get + iterate)", warmup, runs, () -> {
            List<Integer> list = new ArrayList<>(n);
            for (int i = 0; i < n; i++) list.add(i);
            long sum = 0;
            for (int i = 0; i < getProbes; i++) sum += list.get((i * 7) % n);
            for (Integer v : list) sum += v;
            return "size=" + list.size() + ", sum=" + sum;
        });

        LabRow linkedListRow = LabModels.measure("LinkedList (insert + get + iterate)", warmup, runs, () -> {
            List<Integer> list = new LinkedList<>();
            for (int i = 0; i < n; i++) list.add(i);
            long sum = 0;
            for (int i = 0; i < getProbes; i++) sum += list.get((i * 7) % n);
            for (Integer v : list) sum += v;
            return "size=" + list.size() + ", sum=" + sum;
        });

        LabRow hashSetRow = LabModels.measure("HashSet (insert + contains)", warmup, runs, () -> {
            Set<Integer> set = new HashSet<>(n);
            for (int i = 0; i < n; i++) set.add(i);
            int hits = 0;
            for (int i = 0; i < n; i += 3) {
                if (set.contains(i)) hits++;
            }
            return "hits=" + hits;
        });

        LabRow treeSetRow = LabModels.measure("TreeSet (sorted insert + contains)", warmup, runs, () -> {
            Set<Integer> set = new TreeSet<>();
            for (int i = 0; i < n; i++) set.add(i);
            int hits = 0;
            for (int i = 0; i < n; i += 3) {
                if (set.contains(i)) hits++;
            }
            return "hits=" + hits;
        });

        LabRow hashMapRow = LabModels.measure("HashMap (put + lookup)", warmup, runs, () -> {
            Map<Integer, Integer> map = new HashMap<>(n);
            for (int i = 0; i < n; i++) map.put(i, i * 2);
            long sum = 0;
            for (int i = 0; i < n; i += 2) sum += map.get(i);
            return "sum=" + sum;
        });

        LabRow treeMapRow = LabModels.measure("TreeMap (put + floorEntry/lastEntry)", warmup, runs, () -> {
            TreeMap<Integer, Integer> map = new TreeMap<>();
            for (int i = 0; i < n; i++) map.put(i, i * 2);
            long sum = 0;
            for (int i = 0; i < n; i += 2) {
                Map.Entry<Integer, Integer> e = map.floorEntry(i);
                if (e != null) sum += e.getValue();
            }
            Map.Entry<Integer, Integer> last = map.lastEntry();
            return "last=" + (last != null ? last.getKey() : 0) + ", sum=" + sum;
        });

        return new LabResult(
                "collections",
                n,
                runs,
                List.of(arrayListRow, linkedListRow, hashSetRow, treeSetRow, hashMapRow, treeMapRow),
                JvmInfo.current()
        );
    }
}
