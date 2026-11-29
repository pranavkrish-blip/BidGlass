package com.bidglass.exception;

public class AuctionNotFoundException extends AuctionException {
    public AuctionNotFoundException(String message) {
        super("NOT_FOUND", message);
    }
}
