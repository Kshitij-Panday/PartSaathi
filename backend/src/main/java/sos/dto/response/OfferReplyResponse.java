package sos.dto.response;

/**
 * Outgoing representation of a seller's reply inside an offer summary.
 */
public record OfferReplyResponse(boolean yes, double price) {
}
