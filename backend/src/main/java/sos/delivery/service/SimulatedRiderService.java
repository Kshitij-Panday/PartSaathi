package sos.delivery.service;

import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import sos.delivery.model.Delivery;
import sos.delivery.model.DeliveryAssignment;
import sos.delivery.model.DeliveryAssignmentStatus;
import sos.delivery.model.DeliveryLocation;
import sos.delivery.model.DeliveryMethod;
import sos.delivery.model.DeliveryStatus;
import sos.delivery.repository.DeliveryAssignmentRepository;
import sos.delivery.repository.DeliveryLocationRepository;
import sos.delivery.repository.DeliveryRepository;

/**
 * Deterministic Spring-scheduled simulated rider engine. Advances IN_TRANSIT THIRD_PARTY
 * deliveries along their pickup-to-destination route and persists each location update.
 */
@Service
public class SimulatedRiderService {

  private static final Logger log = LoggerFactory.getLogger(SimulatedRiderService.class);
  public static final int TOTAL_ROUTE_STEPS = 8;

  private final DeliveryRepository deliveryRepository;
  private final DeliveryAssignmentRepository assignmentRepository;
  private final DeliveryLocationRepository locationRepository;

  public SimulatedRiderService(
      DeliveryRepository deliveryRepository,
      DeliveryAssignmentRepository assignmentRepository,
      DeliveryLocationRepository locationRepository) {
    this.deliveryRepository = deliveryRepository;
    this.assignmentRepository = assignmentRepository;
    this.locationRepository = locationRepository;
  }

  @Scheduled(fixedDelayString = "${delivery.simulation-poll-ms:5000}")
  public void advanceActiveDeliveries() {
    List<Delivery> inTransit = deliveryRepository.findByStatus(DeliveryStatus.IN_TRANSIT);
    for (Delivery delivery : inTransit) {
      if (delivery.method() != DeliveryMethod.THIRD_PARTY) {
        continue;
      }
      try {
        advanceSingleDelivery(delivery.id());
      } catch (RuntimeException ex) {
        log.warn(
            "Failed advancing simulated rider for deliveryId={}: {}",
            delivery.id(),
            ex.getMessage());
      }
    }
  }

  public DeliveryLocation advanceSingleDelivery(int deliveryId) {
    Delivery delivery = deliveryRepository.findById(deliveryId).orElse(null);
    if (delivery == null
        || delivery.method() != DeliveryMethod.THIRD_PARTY
        || delivery.status() != DeliveryStatus.IN_TRANSIT) {
      return null;
    }

    int completedSteps = countTransitSteps(delivery);
    int nextStep = Math.min(TOTAL_ROUTE_STEPS, completedSteps + 1);
    double fraction = (double) nextStep / TOTAL_ROUTE_STEPS;

    // Deterministic slight curve offset so the simulated route looks natural while converging on destination.
    double curveOffset = Math.sin(fraction * Math.PI) * 0.0018;
    double lat =
        delivery.pickupLat()
            + (delivery.destinationLat() - delivery.pickupLat()) * fraction
            + curveOffset;
    double lng =
        delivery.pickupLng()
            + (delivery.destinationLng() - delivery.pickupLng()) * fraction
            - curveOffset * 0.6;

    DeliveryLocation savedLocation =
        locationRepository.save(new DeliveryLocation(null, deliveryId, lat, lng, Instant.now()));

    if (nextStep >= TOTAL_ROUTE_STEPS) {
      Instant now = Instant.now();
      deliveryRepository.save(
          new Delivery(
              delivery.id(),
              delivery.orderId(),
              delivery.publicRef(),
              delivery.partDescription(),
              delivery.buyerId(),
              delivery.sellerId(),
              delivery.method(),
              DeliveryStatus.ARRIVED,
              delivery.pickupAddress(),
              delivery.destinationAddress(),
              delivery.pickupLat(),
              delivery.pickupLng(),
              delivery.destinationLat(),
              delivery.destinationLng(),
              delivery.providerType(),
              now,
              delivery.otpHash(),
              delivery.otpExpiresAt(),
              delivery.otpAttempts(),
              delivery.otpVerified(),
              delivery.createdAt(),
              now));
      assignmentRepository
          .findByDeliveryId(deliveryId)
          .ifPresent(
              a ->
                  assignmentRepository.save(
                      new DeliveryAssignment(
                          a.id(),
                          a.deliveryId(),
                          a.riderName(),
                          a.vehicleType(),
                          a.simulatedRiderId(),
                          DeliveryAssignmentStatus.ARRIVED,
                          a.createdAt(),
                          now)));
    }
    return savedLocation;
  }

  private int countTransitSteps(Delivery delivery) {
    List<DeliveryLocation> history = locationRepository.findHistoryByDeliveryId(delivery.id());
    if (history.isEmpty()) {
      return 0;
    }
    // Subtract the initial pickup pin if present.
    return Math.max(0, history.size() - 1);
  }
}
