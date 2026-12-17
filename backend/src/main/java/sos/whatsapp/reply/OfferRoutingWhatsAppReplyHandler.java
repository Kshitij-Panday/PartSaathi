package sos.whatsapp.reply;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sos.auth.VerifiedWhatsAppSuppliers;
import sos.model.SosRequest;
import sos.repository.RequestSellerRepository;
import sos.repository.SosRequestRepository;
import sos.service.MatchingService;
import sos.service.OfferService;
import sos.whatsapp.config.WhatsAppProperties;
import sos.whatsapp.model.WhatsAppNotificationRecord;
import sos.whatsapp.repository.WhatsAppInboundMessageRepository;
import sos.whatsapp.repository.WhatsAppNotificationRepository;

@Service
public class OfferRoutingWhatsAppReplyHandler implements SellerReplyRoutingBoundary {
  private final WhatsAppInboundMessageRepository inbound;
  private final WhatsAppNotificationRepository notifications;
  private final VerifiedWhatsAppSuppliers suppliers;
  private final SosRequestRepository requests;
  private final OfferService offers;
  private final WhatsAppProperties properties;
  private final MatchingService matching;
  private final RequestSellerRepository assignments;

  public OfferRoutingWhatsAppReplyHandler(WhatsAppInboundMessageRepository inbound,
      WhatsAppNotificationRepository notifications, VerifiedWhatsAppSuppliers suppliers,
      SosRequestRepository requests, OfferService offers, WhatsAppProperties properties,
      MatchingService matching, RequestSellerRepository assignments) {
    this.inbound = inbound;
    this.notifications = notifications;
    this.suppliers = suppliers;
    this.requests = requests;
    this.offers = offers;
    this.properties = properties;
    this.matching = matching;
    this.assignments = assignments;
  }

  // PostgreSQL commits the claim, offer and terminal state together. A crash rolls all three back.
  @Override
  @Transactional
  public void routeInboundReply(String sender, ParsedSellerReply reply, String messageId, String context) {
    if (!inbound.tryClaimInbound(messageId)) return;
    try {
      Integer seller = suppliers.sellerFor(sender).orElse(null);
      if (seller == null || reply == null || reply.decision() == InboundReplyDecision.UNRECOGNIZED) {
        inbound.markIgnored(messageId, "Unknown supplier or invalid reply.");
        return;
      }
      boolean yes = reply.decision() == InboundReplyDecision.YES;
      if (yes && (reply.price() == null || !Double.isFinite(reply.price()) || reply.price() <= 0)) {
        inbound.markIgnored(messageId, "A positive quote is required.");
        return;
      }
      SosRequest request = resolve(seller, reply.publicRef(), context);
      if (request == null) {
        inbound.markIgnored(messageId, "Missing, stale or unauthorized assignment.");
        return;
      }
      offers.submitReply(request.getId(), seller, yes, yes ? reply.price() : 0.0);
      inbound.markProcessed(messageId, seller, request.getId());
    } catch (RuntimeException failure) {
      // Memory has no rollback. Leave its claim retryable. JPA rolls back with the offer.
      inbound.markFailed(messageId, failure.getClass().getSimpleName());
      throw failure;
    }
  }

  private SosRequest resolve(int seller, String ref, String context) {
    Integer id;
    if (context != null) {
      var notification = notifications.findByOutboundMessageId(context).orElse(null);
      if (notification == null || notification.sellerId() != seller || !sent(notification)) return null;
      id = notification.requestId();
    } else {
      if (ref == null) return null;
      id = requests.findIdByPublicRef(ref).orElse(null);
      if (id == null || notifications.findByRequestIdAndSellerId(id, seller).stream()
          .noneMatch(this::sent)) return null;
    }
    // Lock before loading matches so concurrent approval and acceptance cannot invalidate them.
    SosRequest request = requests.findOpenForReply(id).orElse(null);
    long now = System.currentTimeMillis();
    if (request == null || request.getPublicRef() == null
        || (ref != null && !ref.equals(request.getPublicRef()))
        || request.getStartTimeMillis() <= properties.cutoff(now)
        || !assignments.isUnlocked(id, seller)
        || matching.getPingedMatches(request, now).stream().noneMatch(m -> m.sellerId() == seller)) {
      return null;
    }
    return request;
  }

  private boolean sent(WhatsAppNotificationRecord notification) {
    return notification.outboundMessageId() != null && switch (notification.status()) {
      case SENT, DELIVERED, READ -> true;
      default -> false;
    };
  }
}
