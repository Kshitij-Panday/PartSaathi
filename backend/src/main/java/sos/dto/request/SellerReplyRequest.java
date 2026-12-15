package sos.dto.request;

/**
 * Incoming payload for a seller reply via POST /sos/{id}/reply.
 */
public record SellerReplyRequest(int seller, boolean yes, double price) {
}
