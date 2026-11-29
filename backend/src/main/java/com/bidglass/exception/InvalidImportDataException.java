package com.bidglass.exception;

/**
 * Thrown when CSV import data is invalid.
 * // CONCEPT [P3: User-defined exceptions] — carries the line number of the invalid row
 */
public class InvalidImportDataException extends AuctionException {

    private final int lineNumber;

    public InvalidImportDataException(String message, int lineNumber) {
        super("IMPORT_INVALID", String.format("Line %d: %s", lineNumber, message));
        this.lineNumber = lineNumber;
    }

    public int getLineNumber() {
        return lineNumber;
    }
}
