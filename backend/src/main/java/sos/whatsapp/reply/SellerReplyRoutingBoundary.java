package sos.whatsapp.reply;

/**
 * Isolated W1 boundary for forwarding parsed WhatsApp replies to the SOS domain in a future phase
 * once a verified seller-to-phone mapping and SOS correlation exist.
 */
public interface SellerReplyRoutingBoundary {

  void routeInboundReply(String senderPhone, ParsedSellerReply reply, String waMessageId);
}
