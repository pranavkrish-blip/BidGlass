package com.bidglass.exception;

public class UnauthorizedActionException extends AuctionException {
    public UnauthorizedActionException(String message) {
        super("FORBIDDEN", message);
    }
}
