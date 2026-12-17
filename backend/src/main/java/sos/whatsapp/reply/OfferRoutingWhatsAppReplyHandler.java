package sos.whatsapp.reply;

import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import sos.model.Seller;
import sos.model.SosRequest;
import sos.repository.SellerRepository;
import sos.repository.SosRequestRepository;
import sos.service.OfferService;
import sos.whatsapp.model.WhatsAppNotificationRecord;
import sos.whatsapp.repository.WhatsAppInboundMessageRepository;
import sos.whatsapp.repository.WhatsAppNotificationRepository;
import sos.whatsapp.service.PhoneNumberNormalizer;

/**
 * Production W2 reply router: verifies sender phone -> Seller, correlates via context.id or
 * explicit publicRef (without guessing), enforces idempotency via WAMID log, and delegates to OfferService.
 */
@Service
public class OfferRoutingWhatsAppReplyHandler implements SellerReplyRoutingBoundary {

  private static final Logger log = LoggerFactory.getLogger(OfferRoutingWhatsAppReplyHandler.class);

  private final WhatsAppInboundMessageRepository inboundMessageRepository;
  private final WhatsAppNotificationRepository notificationRepository;
  private final SellerRepository sellerRepository;
  private final SosRequestRepository sosRequestRepository;
  private final OfferService offerService;

  public OfferRoutingWhatsAppReplyHandler(
      WhatsAppInboundMessageRepository inboundMessageRepository,
      WhatsAppNotificationRepository notificationRepository,
      SellerRepository sellerRepository,
      SosRequestRepository sosRequestRepository,
      OfferService offerService) {
    this.inboundMessageRepository = inboundMessageRepository;
    this.notificationRepository = notificationRepository;
    this.sellerRepository = sellerRepository;
    this.sosRequestRepository = sosRequestRepository;
    this.offerService = offerService;
  }

  @Override
  public void routeInboundReply(
      String senderPhone, ParsedSellerReply reply, String waMessageId, String replyToWamid) {
    if (!inboundMessageRepository.tryClaimInbound(waMessageId)) {
      log.info("Skipping duplicate or non-retryable inbound WhatsApp message (messageId={}).", waMessageId);
      return;
    }

    try {
      String normalizedPhone;
      try {
        normalizedPhone = PhoneNumberNormalizer.normalize(senderPhone);
      } catch (IllegalArgumentException ex) {
        inboundMessageRepository.markIgnored(waMessageId, "Invalid sender phone format.");
        return;
      }

      Optional<Seller> sellerOpt = sellerRepository.findByWhatsappPhone(normalizedPhone);
      if (sellerOpt.isEmpty()) {
        log.info("Ignoring inbound WhatsApp message from unregistered sender (messageId={}).", waMessageId);
        inboundMessageRepository.markIgnored(waMessageId, "Unregistered sender phone.");
        return;
      }
      Seller seller = sellerOpt.get();

      if (reply == null || reply.decision() == InboundReplyDecision.UNRECOGNIZED) {
        inboundMessageRepository.markIgnored(
            waMessageId, reply == null ? "Null reply." : reply.reason());
        return;
      }

      boolean isYes = reply.decision() == InboundReplyDecision.YES;
      if (isYes && (reply.price() == null || !Double.isFinite(reply.price()) || reply.price() <= 0)) {
        inboundMessageRepository.markIgnored(waMessageId, "YES reply requires a positive quoted price.");
        return;
      }

      SosRequest targetSos = correlateSosRequest(seller.getId(), reply, replyToWamid);
      if (targetSos == null) {
        log.info(
            "Unable to correlate inbound WhatsApp reply (messageId={}, sellerId={}, hasContext={}, hasPublicRef={}).",
            waMessageId,
            seller.getId(),
            replyToWamid != null,
            reply.publicRef() != null);
        inboundMessageRepository.markIgnored(
            waMessageId, "Uncorrelated reply or unauthorized SOS reference.");
        return;
      }

      if (targetSos.getAcceptedSellerId() != null) {
        inboundMessageRepository.markIgnored(waMessageId, "SOS request is already closed.");
        return;
      }

      double quotedPrice = isYes ? reply.price() : 0.0;
      offerService.submitReply(targetSos.getId(), seller.getId(), isYes, quotedPrice);
      inboundMessageRepository.markProcessed(waMessageId, seller.getId(), targetSos.getId());
      log.info(
          "Routed WhatsApp seller reply to OfferService (messageId={}, requestId={}, sellerId={}, yes={}).",
          waMessageId,
          targetSos.getId(),
          seller.getId(),
          isYes);
    } catch (IllegalStateException ex) {
      // Business rule rejection (e.g., closed request, seller not pinged, unapproved alternative).
      inboundMessageRepository.markIgnored(waMessageId, ex.getMessage());
      log.info(
          "Rejected inbound WhatsApp reply by SOS rules (messageId={}, reason={}).",
          waMessageId,
          ex.getMessage());
    } catch (RuntimeException ex) {
      inboundMessageRepository.markFailed(waMessageId, ex.getClass().getSimpleName());
      log.error("Failed processing inbound WhatsApp reply (messageId={}).", waMessageId, ex);
      throw ex;
    }
  }

  private SosRequest correlateSosRequest(
      int sellerId, ParsedSellerReply reply, String replyToWamid) {
    if (replyToWamid != null && !replyToWamid.isBlank()) {
      Optional<WhatsAppNotificationRecord> notifOpt =
          notificationRepository.findByOutboundMessageId(replyToWamid);
      if (notifOpt.isEmpty()) {
        return null;
      }
      WhatsAppNotificationRecord notif = notifOpt.get();
      if (notif.sellerId() != sellerId) {
        return null;
      }
      return sosRequestRepository.findById(notif.requestId()).orElse(null);
    }

    if (reply.publicRef() != null && !reply.publicRef().isBlank()) {
      Optional<SosRequest> sosOpt = sosRequestRepository.findByPublicRef(reply.publicRef());
      if (sosOpt.isEmpty()) {
        return null;
      }
      SosRequest sos = sosOpt.get();
      boolean sellerNotified =
          !notificationRepository.findByRequestIdAndSellerId(sos.getId(), sellerId).isEmpty();
      if (!sellerNotified) {
        // Also allow if seller is in the SOS match queue as dispatch-eligible (e.g., disabled outbound in test/dev).
        boolean inEligibleQueue =
            sos.getQueue().stream()
                .anyMatch(m -> m.sellerId() == sellerId && m.isDispatchEligible());
        if (!inEligibleQueue) {
          return null;
        }
      }
      return sos;
    }

    return null;
  }
}
