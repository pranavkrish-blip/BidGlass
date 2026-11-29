package com.bidglass.util;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Formats structured audit log lines for bid and admin actions.
 * // CONCEPT [P3: StringBuilder] — builds audit log lines efficiently with StringBuilder
 */
public final class AuditLogFormatter {

    private AuditLogFormatter() {}

    /**
     * Build a bid audit log entry.
     * // CONCEPT [P3: StringBuilder] — StringBuilder avoids creating intermediate String objects in a loop
     */
    public static String formatBidEvent(Long auctionId, Long bidderId, BigDecimal amount, String result) {
        StringBuilder sb = new StringBuilder(128);
        sb.append("[BID] ")
          .append(Instant.now())
          .append(" auction=").append(auctionId)
          .append(" bidder=").append(bidderId)
          .append(" amount=").append(amount.toPlainString())
          .append(" result=").append(result);
        return sb.toString();
    }

    public static String formatAdminAction(String action, Long adminId, String details) {
        StringBuilder sb = new StringBuilder(128);
        sb.append("[ADMIN] ")
          .append(Instant.now())
          .append(" admin=").append(adminId)
          .append(" action=").append(action)
          .append(" ").append(details);
        return sb.toString();
    }

    public static String formatAuthEvent(String type, String email, String result) {
        StringBuilder sb = new StringBuilder(128);
        sb.append("[AUTH] ")
          .append(Instant.now())
          .append(" type=").append(type)
          .append(" email=").append(email)
          .append(" result=").append(result);
        return sb.toString();
    }
}
