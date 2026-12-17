package sos.whatsapp.reply;

/**
 * Structured representation of a parsed inbound seller WhatsApp reply.
 */
public record ParsedSellerReply(
    InboundReplyDecision decision,
    Double price,
    String publicRef,
    Integer sosId,
    String reason) {

  public static ParsedSellerReply yes(Double price, String publicRef, Integer sosId) {
    return new ParsedSellerReply(InboundReplyDecision.YES, price, publicRef, sosId, null);
  }

  public static ParsedSellerReply no(String publicRef, Integer sosId) {
    return new ParsedSellerReply(InboundReplyDecision.NO, null, publicRef, sosId, null);
  }

  public static ParsedSellerReply unrecognized(String reason) {
    return new ParsedSellerReply(InboundReplyDecision.UNRECOGNIZED, null, null, null, reason);
  }
}
