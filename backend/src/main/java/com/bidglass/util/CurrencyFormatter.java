package com.bidglass.util;

import com.bidglass.constants.AuctionConstants;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Deterministic Indian numbering-system (en-IN) formatter for currency values in API and notification messages.
 */
public final class CurrencyFormatter {

    private CurrencyFormatter() {
        // utility class — no instances
    }

    /**
     * Format a monetary amount using Indian digit grouping (e.g. {@code 5000 -> "5,000.00"}, {@code 100000 -> "1,00,000.00"}).
     */
    public static String formatIndianNumber(BigDecimal amount) {
        if (amount == null) {
            return "0.00";
        }
        BigDecimal scaled = amount.setScale(AuctionConstants.MONEY_SCALE, RoundingMode.HALF_UP);
        boolean negative = scaled.signum() < 0;
        String plain = scaled.abs().toPlainString();
        int dotIndex = plain.indexOf('.');
        String intPart = dotIndex >= 0 ? plain.substring(0, dotIndex) : plain;
        String fracPart = dotIndex >= 0 ? plain.substring(dotIndex + 1) : "00";

        String groupedInt;
        if (intPart.length() <= 3) {
            groupedInt = intPart;
        } else {
            int split = intPart.length() - 3;
            String head = intPart.substring(0, split);
            String tail = intPart.substring(split);
            StringBuilder sb = new StringBuilder(intPart.length() + head.length() / 2 + 4);
            int firstGroupLen = head.length() % 2;
            int idx = 0;
            if (firstGroupLen > 0) {
                sb.append(head, 0, firstGroupLen);
                idx = firstGroupLen;
            }
            while (idx < head.length()) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(head, idx, idx + 2);
                idx += 2;
            }
            sb.append(',').append(tail);
            groupedInt = sb.toString();
        }

        return (negative ? "-" : "") + groupedInt + '.' + fracPart;
    }

    /**
     * Format a monetary amount prefixed with the rupee symbol (e.g. {@code "₹5,000.00"}).
     */
    public static String formatInr(BigDecimal amount) {
        return "₹" + formatIndianNumber(amount);
    }
}
