package sos.dto.response;

/**
 * Outgoing representation of an offer entry in the SOS status response.
 */
public record OfferSummaryResponse(
    int seller,
    String route,
    int km,
    String name,
    double credibility,
    OfferReplyResponse reply) {
}
