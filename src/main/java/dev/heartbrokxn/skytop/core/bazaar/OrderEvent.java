package dev.heartbrokxn.skytop.core.bazaar;

/** A Bazaar order event recognised from a chat line by a verified pattern. */
public record OrderEvent(Kind kind, String itemName, long amount, double coins) {
    public enum Kind { ORDER_PLACED, ORDER_FILLED, ORDER_CANCELLED, INSTANT_TRADE }
}
