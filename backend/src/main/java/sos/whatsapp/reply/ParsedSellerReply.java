package sos.whatsapp.reply;

/**
 * Structured representation of a parsed inbound seller WhatsApp reply.
 */
public record ParsedSellerReply(
    InboundReplyDecision decision,
    Double price,
    String publicRef,
    String reason) {

  public static ParsedSellerReply yes(Double price, String publicRef) {
    return new ParsedSellerReply(InboundReplyDecision.YES, price, publicRef, null);
  }

  public static ParsedSellerReply no(String publicRef) {
    return new ParsedSellerReply(InboundReplyDecision.NO, null, publicRef, null);
  }

  public static ParsedSellerReply unrecognized(String reason) {
    return new ParsedSellerReply(InboundReplyDecision.UNRECOGNIZED, null, null, reason);
  }
}
