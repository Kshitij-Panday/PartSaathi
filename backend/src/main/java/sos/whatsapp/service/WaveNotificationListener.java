package sos.whatsapp.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import sos.model.SosRequest;
import sos.repository.SellerRepository;
import sos.repository.SosRequestRepository;
import sos.whatsapp.config.WhatsAppProperties;

/**
 * Dispatches outbound WhatsApp notifications after the SOS transaction commits so external HTTP
 * calls never block database transactions or fire on failed/rolled-back SOS creations.
 */
@Component
public class WaveNotificationListener {

  private static final Logger log = LoggerFactory.getLogger(WaveNotificationListener.class);

  private final WhatsAppProperties properties;
  private final SellerRepository sellerRepository;
  private final SosRequestRepository sosRequestRepository;
  private final WhatsAppNotificationService notificationService;

  public WaveNotificationListener(
      WhatsAppProperties properties,
      SellerRepository sellerRepository,
      SosRequestRepository sosRequestRepository,
      WhatsAppNotificationService notificationService) {
    this.properties = properties;
    this.sellerRepository = sellerRepository;
    this.sosRequestRepository = sosRequestRepository;
    this.notificationService = notificationService;
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
  public void onWaveUnlocked(SosWaveUnlockedEvent event) {
    if (!properties.isEnabled() || event.sellerIds() == null || event.sellerIds().isEmpty()) {
      return;
    }

    SosRequest request = sosRequestRepository.findById(event.sosId()).orElse(null);
    if (request == null || request.getAcceptedSellerId() != null) {
      log.info(
          "Skipping WhatsApp wave dispatch for ineligible or closed SOS (sosId={}, wave={}).",
          event.sosId(),
          event.waveNumber());
      return;
    }

    for (Integer sellerId : event.sellerIds()) {
      if (sellerId == null) {
        continue;
      }
      sellerRepository
          .findById(sellerId)
          .ifPresent(
              seller -> {
                if (seller.getWhatsappPhone() == null || seller.getWhatsappPhone().isBlank()) {
                  return;
                }
                try {
                  notificationService.sendSellerSosNotification(
                      event.sosId(),
                      event.publicRef(),
                      seller.getId(),
                      event.waveNumber(),
                      seller.getWhatsappPhone(),
                      event.partDescription());
                } catch (RuntimeException ex) {
                  log.warn(
                      "WhatsApp wave notification failed (sosId={}, sellerId={}, wave={}).",
                      event.sosId(),
                      seller.getId(),
                      event.waveNumber());
                }
              });
    }
  }
}
