package com.bidglass.exception;

/**
 * Base exception for all auction-related business errors.
 * // CONCEPT [P3: User-defined exceptions] — base class carries an error code for consistent API error responses
 */
public class AuctionException extends RuntimeException {

    private final String code;

    public AuctionException(String code, String message) {
        super(message);
        this.code = code;
    }

    public AuctionException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
