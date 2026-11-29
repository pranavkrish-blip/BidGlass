package com.bidglass.constants;

/**
 * Application-wide constants for auction rules.
 * // CONCEPT [P1: static & final] — static final constants centralise magic numbers
 */
public final class AuctionConstants {

    private AuctionConstants() {
        // utility class — no instances
    }

    /** Anti-sniping window: a bid within this many seconds of end time triggers an extension. */
    public static final int SNIPE_WINDOW_SECONDS = 60;

    /** Anti-sniping extension: how many minutes to add when a snipe-window bid occurs. */
    public static final int SNIPE_EXTENSION_MINUTES = 2;

    /** Default page size for paginated queries. */
    public static final int DEFAULT_PAGE_SIZE = 20;

    /** Maximum page size allowed. */
    public static final int MAX_PAGE_SIZE = 100;

    /** JWT cookie name. */
    public static final String COOKIE_NAME = "bg_session";

    /** Maximum CSV import file size in bytes (2 MB). */
    public static final long MAX_IMPORT_SIZE = 2 * 1024 * 1024;

    /** Minimum password length. */
    public static final int MIN_PASSWORD_LENGTH = 8;

    /** Money scale (decimal places). */
    public static final int MONEY_SCALE = 2;
}
