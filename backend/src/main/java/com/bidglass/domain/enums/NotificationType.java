package com.bidglass.domain.enums;

/**
 * Types of notifications sent to users.
 * // CONCEPT [P4: Enums] — enum with fields, constructor, and method for templated messages
 */
public enum NotificationType {
    OUTBID("You were outbid on %s. Current price: ₹%s"),
    WON("Congratulations! You won %s for ₹%s"),
    LOST("%s sold to another bidder for ₹%s"),
    ENDING_SOON("%s ends in less than 5 minutes"),
    NEW_ITEM("New item listed: %s"),
    AUCTION_CLOSED("%s has closed");

    private final String template;

    NotificationType(String template) {
        this.template = template;
    }

    /**
     * Generate a notification message from this type's template.
     * // CONCEPT [P4: Enums] — enum method that uses the instance's template field
     */
    public String template() {
        return template;
    }

    public String format(Object... args) {
        return String.format(template, args);
    }
}
