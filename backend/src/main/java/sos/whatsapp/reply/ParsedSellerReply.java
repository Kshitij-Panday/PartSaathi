package sos.whatsapp.reply;

/**
 * Structured representation of a parsed inbound seller WhatsApp reply.
 */
public record ParsedSellerReply(
    InboundReplyDecision decision, Double price, Integer sosId, String reason) {

  public static ParsedSellerReply yes(Double price, Integer sosId) {
    return new ParsedSellerReply(InboundReplyDecision.YES, price, sosId, null);
  }

  public static ParsedSellerReply no(Integer sosId) {
    return new ParsedSellerReply(InboundReplyDecision.NO, null, sosId, null);
  }

  public static ParsedSellerReply unrecognized(String reason) {
    return new ParsedSellerReply(InboundReplyDecision.UNRECOGNIZED, null, null, reason);
  }
}
