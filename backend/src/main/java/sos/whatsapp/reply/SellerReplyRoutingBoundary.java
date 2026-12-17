package sos.whatsapp.reply;

/**
 * Isolated boundary for routing parsed inbound WhatsApp replies into the SOS domain.
 */
public interface SellerReplyRoutingBoundary {

  void routeInboundReply(
      String senderPhone, ParsedSellerReply reply, String waMessageId, String replyToWamid);
}
