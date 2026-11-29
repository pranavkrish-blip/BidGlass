package com.bidglass.exception;

public class InvalidBidException extends AuctionException {
    public InvalidBidException(String message) {
        super("INVALID_BID", message);
    }
}
