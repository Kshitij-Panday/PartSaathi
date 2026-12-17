package sos.whatsapp.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import sos.model.SosRequest;
import sos.auth.VerifiedWhatsAppSuppliers;
import sos.repository.RequestSellerRepository;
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
  private final RequestSellerRepository assignments;
  private final VerifiedWhatsAppSuppliers suppliers;
  private final SosRequestRepository sosRequestRepository;
  private final WhatsAppNotificationService notificationService;

  public WaveNotificationListener(
      WhatsAppProperties properties,
      RequestSellerRepository assignments,
      VerifiedWhatsAppSuppliers suppliers,
      SosRequestRepository sosRequestRepository,
      WhatsAppNotificationService notificationService) {
    this.properties = properties;
    this.suppliers = suppliers;
    this.assignments = assignments;
    this.sosRequestRepository = sosRequestRepository;
    this.notificationService = notificationService;
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
  public void onWaveUnlocked(SosWaveUnlockedEvent event) {
    if (!properties.canDispatch()) return;
    for (int seller : event.sellerIds()) {
      try {
        String phone = suppliers.phoneFor(seller).orElse(null);
        if (phone == null) continue;
        SosRequest request = sosRequestRepository.findById(event.sosId()).orElse(null);
        if (request == null || request.getAcceptedSellerId() != null || request.getPublicRef() == null
            || request.getStartTimeMillis() <= properties.cutoff(System.currentTimeMillis())) return;
        if (!assignments.isUnlocked(request.getId(), seller) || request.getQueue().stream()
            .noneMatch(m -> m.sellerId() == seller && m.isDispatchEligible())) continue;
        notificationService.sendSellerSosNotification(request.getId(), request.getPublicRef(),
            seller, event.waveNumber(), phone, request.getPart());
      } catch (RuntimeException ex) {
        log.warn("WhatsApp wave dispatch failed (request={}, wave={}).", event.sosId(), event.waveNumber());
      }
    }
  }
}
