package com.bidglass.domain.enums;

/**
 * Auction types supported by BidGlass.
 * // CONCEPT [P4: Enums] — enum with fields to distinguish auction behaviour at the type level
 */
public enum AuctionType {
    ENGLISH("English (open ascending)"),
    SEALED_BID("Sealed bid (hidden until close)");

    private final String displayName;

    AuctionType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
