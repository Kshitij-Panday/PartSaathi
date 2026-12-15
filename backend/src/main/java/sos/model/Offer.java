package sos.model;

/**
 * Seller's yes/no and price response for a specific SOS request.
 */
public record Offer(int requestId, int sellerId, boolean yes, double price) {
}
