package sos.dto.request;

/**
 * Incoming payload for a seller reply via POST /sos/{id}/reply.
 */
public record SellerReplyRequest(int seller, Boolean yes, double price) {
  public SellerReplyRequest {
    if (yes == null) {
      throw new IllegalArgumentException("yes is required");
    }
  }
}
