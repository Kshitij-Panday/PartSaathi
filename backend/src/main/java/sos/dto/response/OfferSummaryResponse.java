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
    OfferReplyResponse reply,
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    ReservedPart reservedPart) {
  public record ReservedPart(String number, String description, String manufacturer, String category) {}
}
