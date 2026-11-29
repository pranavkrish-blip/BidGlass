package com.bidglass.util;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Statistical analysis of bid amounts for an auction.
 * // CONCEPT [P4: Wrapper classes, autoboxing/unboxing] — uses List<Double> and Integer.parseInt/valueOf
 * // CONCEPT [P5: ArrayList] — stores bid amounts for statistical computation
 */
public class BidStatistics {

    // CONCEPT [P5: ArrayList] — dynamic list of bid amounts
    private final List<Double> amounts = new ArrayList<>();

    public void addAmount(BigDecimal amount) {
        // CONCEPT [P4: Wrapper classes, autoboxing/unboxing] — BigDecimal to double, then autoboxed to Double for the list
        amounts.add(amount.doubleValue());
    }

    public double getMean() {
        if (amounts.isEmpty()) return 0.0;
        double sum = 0;
        for (Double amount : amounts) {
            // CONCEPT [P4: Wrapper classes, autoboxing/unboxing] — Double unboxed to double in arithmetic
            sum += amount;
        }
        return sum / amounts.size();
    }

    public double getMedian() {
        if (amounts.isEmpty()) return 0.0;
        List<Double> sorted = new ArrayList<>(amounts);
        Collections.sort(sorted);
        int mid = sorted.size() / 2;
        if (sorted.size() % 2 == 0) {
            return (sorted.get(mid - 1) + sorted.get(mid)) / 2.0;
        }
        return sorted.get(mid);
    }

    public double getMin() {
        return amounts.stream().mapToDouble(Double::doubleValue).min().orElse(0.0);
    }

    public double getMax() {
        return amounts.stream().mapToDouble(Double::doubleValue).max().orElse(0.0);
    }

    public int getCount() {
        return amounts.size();
    }

    /**
     * Parse a bid count from a string.
     * // CONCEPT [P4: Wrapper classes, autoboxing/unboxing] — Integer.parseInt and Integer.valueOf demonstration
     */
    public static int parseBidCount(String countStr) {
        // CONCEPT [P4: Wrapper classes] — parseInt returns primitive int
        int count = Integer.parseInt(countStr);
        // CONCEPT [P4: Wrapper classes] — valueOf returns Integer wrapper
        Integer wrapped = Integer.valueOf(count);
        // CONCEPT [P4: Wrapper classes] — intValue unboxes
        return wrapped.intValue();
    }
}
