package sos.whatsapp.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import sos.model.Match;
import sos.model.SosRequest;
import sos.repository.RequestSellerRepository;
import sos.repository.SosRequestRepository;
import sos.service.MatchingService;
import sos.whatsapp.config.WhatsAppProperties;

/**
 * Periodically advances unlocked waves for open SOS requests and publishes wave unlock events
 * so Wave 2+ sellers receive WhatsApp notifications without triggering sends from GET /sos.
 *
 * <p>Note: Multi-instance production deployments should add distributed scheduler coordination
 * (e.g., ShedLock or PostgreSQL advisory locks); database unique constraints and atomic claim
 * updates still protect individual notification dispatches against concurrent instances.
 */
@Component
public class SosWaveDispatchScheduler {

  private static final Logger log = LoggerFactory.getLogger(SosWaveDispatchScheduler.class);

  private final WhatsAppProperties properties;
  private final SosRequestRepository sosRequestRepository;
  private final MatchingService matchingService;
  private final RequestSellerRepository requestSellerRepository;
  private final ApplicationEventPublisher eventPublisher;

  public SosWaveDispatchScheduler(
      WhatsAppProperties properties,
      SosRequestRepository sosRequestRepository,
      MatchingService matchingService,
      RequestSellerRepository requestSellerRepository,
      ApplicationEventPublisher eventPublisher) {
    this.properties = properties;
    this.sosRequestRepository = sosRequestRepository;
    this.matchingService = matchingService;
    this.requestSellerRepository = requestSellerRepository;
    this.eventPublisher = eventPublisher;
  }

  @Scheduled(fixedDelayString = "${whatsapp.wave-poll-ms:5000}")
  public void pollAndDispatchWaves() {
    if (!properties.canDispatch()) {
      return;
    }
    dispatchEligibleWaves(System.currentTimeMillis());
  }

  public void dispatchEligibleWaves(long nowMillis) {
    if (!properties.canDispatch()) {
      return;
    }
    for (SosRequest request : sosRequestRepository.findOpenForWhatsApp(properties.cutoff(nowMillis))) {
      try {
        List<Match> unlocked = matchingService.getPingedMatches(request, nowMillis);
        if (unlocked.isEmpty()) {
          continue;
        }
        requestSellerRepository.markUnlocked(
            request.getId(), unlocked.stream().map(Match::sellerId).toList());

        Map<Integer, List<Integer>> byWave = new LinkedHashMap<>();
        for (int i = 0; i < unlocked.size(); i++) {
          int waveNumber = (i / MatchingService.WAVE_SIZE) + 1;
          byWave
              .computeIfAbsent(waveNumber, k -> new ArrayList<>())
              .add(unlocked.get(i).sellerId());
        }

        for (Map.Entry<Integer, List<Integer>> entry : byWave.entrySet()) {
          eventPublisher.publishEvent(
              new SosWaveUnlockedEvent(
                  request.getId(),
                  request.getPublicRef(),
                  request.getPart(),
                  entry.getKey(),
                  entry.getValue()));
        }
      } catch (RuntimeException ex) {
        log.warn("Failed advancing SOS wave dispatch (requestId={}, error={}).",
            request.getId(), ex.getClass().getSimpleName());
      }
    }
  }
}
