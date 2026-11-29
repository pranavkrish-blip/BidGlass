package com.bidglass.exception;

public class AuctionClosedException extends AuctionException {
    public AuctionClosedException(String message) {
        super("AUCTION_CLOSED", message);
    }
}
