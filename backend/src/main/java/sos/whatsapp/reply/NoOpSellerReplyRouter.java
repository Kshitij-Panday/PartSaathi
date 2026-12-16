package sos.whatsapp.reply;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * W1 no-op router: intentionally does not guess seller IDs or mutate SOS offers
 * until verified seller-to-phone correlation is implemented in W2.
 */
@Component
public class NoOpSellerReplyRouter implements SellerReplyRoutingBoundary {

  private static final Logger log = LoggerFactory.getLogger(NoOpSellerReplyRouter.class);

  @Override
  public void routeInboundReply(String senderPhone, ParsedSellerReply reply, String waMessageId) {
    log.info(
        "WhatsApp reply deferred in W1 (messageId={}, decision={}, hasPrice={}, hasSosId={}).",
        waMessageId,
        reply.decision(),
        reply.price() != null,
        reply.sosId() != null);
  }
}
