package sos.delivery.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import sos.auth.Sessions;
import sos.delivery.model.Delivery;
import sos.delivery.model.DeliveryAssignment;
import sos.delivery.model.DeliveryAssignmentStatus;
import sos.delivery.model.DeliveryLocation;
import sos.delivery.model.DeliveryMethod;
import sos.delivery.model.DeliveryStatus;
import sos.delivery.provider.DeliveryProvider;
import sos.delivery.provider.SimulatedDeliveryProvider;
import sos.delivery.repository.DeliveryAssignmentRepository;
import sos.delivery.repository.DeliveryLocationRepository;
import sos.delivery.repository.DeliveryRepository;
import sos.dto.request.CreateDeliveryRequest;
import sos.dto.response.DeliveryResponse;
import sos.dto.response.DeliveryResponse.DeliveryAssignmentResponse;
import sos.dto.response.DeliveryTrackingResponse;
import sos.dto.response.DeliveryTrackingResponse.DeliveryLocationPoint;
import sos.dto.response.DevOtpResponse;
import sos.model.Seller;
import sos.model.SosRequest;
import sos.repository.SellerRepository;
import sos.repository.SosRequestRepository;

/**
 * Coordinates the end-to-end delivery lifecycle, state transitions, simulated provider assignment,
 * role-based authorization, and secure OTP confirmation.
 */
@Service
public class DeliveryService {

  public static final String PROVIDER_DISCLOSURE =
      "External logistics integration planned, subject to provider API access and service availability.";

  private final DeliveryRepository deliveryRepository;
  private final DeliveryAssignmentRepository assignmentRepository;
  private final DeliveryLocationRepository locationRepository;
  private final SosRequestRepository sosRequestRepository;
  private final SellerRepository sellerRepository;
  private final SimulatedDeliveryProvider simulatedProvider;
  private final DeliveryOtpService otpService;
  private final SimulatedRiderService simulatedRiderService;

  // Dev/demo-only plaintext OTP store; never populated when delivery.dev-otp-enabled=false.
  private final Map<Integer, DevOtpEntry> devOtpStore = new ConcurrentHashMap<>();

  public DeliveryService(
      DeliveryRepository deliveryRepository,
      DeliveryAssignmentRepository assignmentRepository,
      DeliveryLocationRepository locationRepository,
      SosRequestRepository sosRequestRepository,
      SellerRepository sellerRepository,
      SimulatedDeliveryProvider simulatedProvider,
      DeliveryOtpService otpService,
      SimulatedRiderService simulatedRiderService) {
    this.deliveryRepository = deliveryRepository;
    this.assignmentRepository = assignmentRepository;
    this.locationRepository = locationRepository;
    this.sosRequestRepository = sosRequestRepository;
    this.sellerRepository = sellerRepository;
    this.simulatedProvider = simulatedProvider;
    this.otpService = otpService;
    this.simulatedRiderService = simulatedRiderService;
  }

  @Transactional
  public DeliveryResponse createDelivery(
      int orderId, CreateDeliveryRequest request, Sessions.User actor) {
    SosRequest sos =
        sosRequestRepository
            .findById(orderId)
            .orElseThrow(() -> new NoSuchElementException("SOS order not found"));
    if (sos.getAcceptedSellerId() == null) {
      throw new IllegalStateException("Offer must be accepted before creating a delivery.");
    }
    requireParticipant(sos.getBuyerId(), sos.getAcceptedSellerId(), actor);

    if (deliveryRepository.findByOrderId(orderId).isPresent()) {
      throw new IllegalStateException("Delivery already exists for order #" + orderId);
    }

    DeliveryMethod method =
        request != null && request.method() != null && !request.method().isBlank()
            ? DeliveryMethod.fromString(request.method())
            : DeliveryMethod.THIRD_PARTY;

    Seller seller =
        sellerRepository
            .findById(sos.getAcceptedSellerId())
            .orElseThrow(() -> new NoSuchElementException("Seller not found"));
    Seller buyer =
        sellerRepository
            .findById(sos.getBuyerId())
            .orElseThrow(() -> new NoSuchElementException("Buyer not found"));

    double pickupLat =
        validateCoord(
            request != null && request.pickupLat() != null
                ? request.pickupLat()
                : demoLat(seller.getId(), false),
            -90,
            90,
            "pickupLat");
    double pickupLng =
        validateCoord(
            request != null && request.pickupLng() != null
                ? request.pickupLng()
                : demoLng(seller.getId(), false),
            -180,
            180,
            "pickupLng");
    double destLat =
        validateCoord(
            request != null && request.destinationLat() != null
                ? request.destinationLat()
                : demoLat(buyer.getId(), true),
            -90,
            90,
            "destinationLat");
    double destLng =
        validateCoord(
            request != null && request.destinationLng() != null
                ? request.destinationLng()
                : demoLng(buyer.getId(), true),
            -180,
            180,
            "destinationLng");

    String pickupAddress =
        request != null && request.pickupAddress() != null && !request.pickupAddress().isBlank()
            ? request.pickupAddress().strip()
            : seller.getName() + " · Hingna MIDC, Nagpur (Simulated Demo)";
    String destinationAddress =
        request != null
                && request.destinationAddress() != null
                && !request.destinationAddress().isBlank()
            ? request.destinationAddress().strip()
            : buyer.getName() + " · Mihan Industrial Gate, Nagpur (Simulated Demo)";

    Instant now = Instant.now();
    Delivery saved =
        deliveryRepository.save(
            new Delivery(
                null,
                orderId,
                sos.getPublicRef(),
                sos.getPart(),
                buyer.getId(),
                seller.getId(),
                method,
                DeliveryStatus.PICKUP_PENDING,
                pickupAddress,
                destinationAddress,
                pickupLat,
                pickupLng,
                destLat,
                destLng,
                providerForMethod(method),
                now.plus(method == DeliveryMethod.BUYER_PICKUP ? 15 : 20, ChronoUnit.MINUTES),
                null,
                null,
                0,
                false,
                now,
                now));

    DeliveryAssignment assignment = null;
    if (method == DeliveryMethod.THIRD_PARTY) {
      assignment = assignSimulatedRider(saved);
      locationRepository.save(new DeliveryLocation(null, saved.id(), pickupLat, pickupLng, now));
    }

    return toResponse(saved, assignment);
  }

  @Transactional(readOnly = true)
  public DeliveryResponse getDelivery(int deliveryId, Sessions.User actor) {
    Delivery delivery = findDeliveryOrThrow(deliveryId);
    requireParticipant(delivery.buyerId(), delivery.sellerId(), actor);
    DeliveryAssignment assignment = assignmentRepository.findByDeliveryId(deliveryId).orElse(null);
    return toResponse(delivery, assignment);
  }

  @Transactional(readOnly = true)
  public DeliveryResponse getDeliveryByOrderId(int orderId, Sessions.User actor) {
    Delivery delivery =
        deliveryRepository
            .findByOrderId(orderId)
            .orElseThrow(() -> new NoSuchElementException("Delivery not found for order #" + orderId));
    requireParticipant(delivery.buyerId(), delivery.sellerId(), actor);
    DeliveryAssignment assignment =
        assignmentRepository.findByDeliveryId(delivery.id()).orElse(null);
    return toResponse(delivery, assignment);
  }

  @Transactional(readOnly = true)
  public List<DeliveryResponse> listMyDeliveries(Sessions.User actor) {
    if (actor == null || (!"buyer".equals(actor.role()) && !"supplier".equals(actor.role()))) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    return deliveryRepository.findByBuyerOrSeller(actor.sellerId()).stream()
        .filter(
            d ->
                ("buyer".equals(actor.role()) && d.buyerId() == actor.sellerId())
                    || ("supplier".equals(actor.role()) && d.sellerId() == actor.sellerId()))
        .map(d -> toResponse(d, assignmentRepository.findByDeliveryId(d.id()).orElse(null)))
        .toList();
  }

  @Transactional(readOnly = true)
  public DeliveryTrackingResponse getTracking(int deliveryId, Sessions.User actor) {
    Delivery delivery = findDeliveryOrThrow(deliveryId);
    requireParticipant(delivery.buyerId(), delivery.sellerId(), actor);
    DeliveryAssignment assignment = assignmentRepository.findByDeliveryId(deliveryId).orElse(null);
    List<DeliveryLocation> history = locationRepository.findHistoryByDeliveryId(deliveryId);
    DeliveryLocation latest = history.isEmpty() ? null : history.get(history.size() - 1);

    DeliveryLocationPoint currentPoint =
        latest != null
            ? new DeliveryLocationPoint(latest.latitude(), latest.longitude(), latest.recordedAt())
            : new DeliveryLocationPoint(
                delivery.pickupLat(), delivery.pickupLng(), delivery.updatedAt());

    List<DeliveryLocationPoint> points =
        history.stream()
            .map(l -> new DeliveryLocationPoint(l.latitude(), l.longitude(), l.recordedAt()))
            .toList();

    boolean active =
        delivery.method() == DeliveryMethod.THIRD_PARTY
            && (delivery.status() == DeliveryStatus.IN_TRANSIT
                || delivery.status() == DeliveryStatus.PICKED_UP
                || delivery.status() == DeliveryStatus.READY_FOR_PICKUP);

    return new DeliveryTrackingResponse(
        toResponse(delivery, assignment), currentPoint, points, active, PROVIDER_DISCLOSURE);
  }

  @Transactional
  public DeliveryResponse updateMethod(
      int deliveryId, DeliveryMethod method, Sessions.User actor) {
    Delivery delivery = findDeliveryOrThrow(deliveryId);
    requireBuyer(delivery, actor);
    if (delivery.status() != DeliveryStatus.CREATED
        && delivery.status() != DeliveryStatus.PICKUP_PENDING
        && delivery.status() != DeliveryStatus.READY_FOR_PICKUP) {
      throw new IllegalStateException("Delivery method cannot be changed after pickup.");
    }

    Instant now = Instant.now();
    Delivery updated =
        deliveryRepository.save(
            new Delivery(
                delivery.id(),
                delivery.orderId(),
                delivery.publicRef(),
                delivery.partDescription(),
                delivery.buyerId(),
                delivery.sellerId(),
                method,
                delivery.status(),
                delivery.pickupAddress(),
                delivery.destinationAddress(),
                delivery.pickupLat(),
                delivery.pickupLng(),
                delivery.destinationLat(),
                delivery.destinationLng(),
                providerForMethod(method),
                delivery.estimatedArrivalAt(),
                delivery.otpHash(),
                delivery.otpExpiresAt(),
                delivery.otpAttempts(),
                delivery.otpVerified(),
                delivery.createdAt(),
                now));

    DeliveryAssignment assignment = null;
    if (method == DeliveryMethod.THIRD_PARTY) {
      assignment =
          assignmentRepository
              .findByDeliveryId(deliveryId)
              .orElseGet(() -> assignSimulatedRider(updated));
      if (locationRepository.findLatestByDeliveryId(deliveryId).isEmpty()) {
        locationRepository.save(
            new DeliveryLocation(
                null, deliveryId, updated.pickupLat(), updated.pickupLng(), now));
      }
    } else {
      assignmentRepository.deleteByDeliveryId(deliveryId);
    }
    return toResponse(updated, assignment);
  }

  @Transactional
  public DeliveryResponse markPickupReady(int deliveryId, Sessions.User actor) {
    Delivery delivery = findDeliveryOrThrow(deliveryId);
    requireSeller(delivery, actor);
    if (!delivery.status().canTransitionTo(DeliveryStatus.READY_FOR_PICKUP, delivery.method())) {
      throw new IllegalStateException(
          "Cannot mark READY_FOR_PICKUP from status " + delivery.status());
    }

    DeliveryOtpService.GeneratedOtp otp = otpService.generateForDelivery(deliveryId);
    if (otpService.isDevOtpEnabled()) {
      devOtpStore.put(deliveryId, new DevOtpEntry(otp.plaintext(), otp.expiresAt()));
    }

    Instant now = Instant.now();
    Delivery updated =
        deliveryRepository.save(
            new Delivery(
                delivery.id(),
                delivery.orderId(),
                delivery.publicRef(),
                delivery.partDescription(),
                delivery.buyerId(),
                delivery.sellerId(),
                delivery.method(),
                DeliveryStatus.READY_FOR_PICKUP,
                delivery.pickupAddress(),
                delivery.destinationAddress(),
                delivery.pickupLat(),
                delivery.pickupLng(),
                delivery.destinationLat(),
                delivery.destinationLng(),
                delivery.providerType(),
                delivery.estimatedArrivalAt(),
                otp.hash(),
                otp.expiresAt(),
                0,
                false,
                delivery.createdAt(),
                now));

    DeliveryAssignment assignment =
        updateAssignmentStatus(deliveryId, DeliveryAssignmentStatus.AT_PICKUP, now);
    return toResponse(updated, assignment);
  }

  @Transactional
  public DeliveryResponse confirmPickup(int deliveryId, Sessions.User actor) {
    Delivery delivery = findDeliveryOrThrow(deliveryId);
    requireParticipant(delivery.buyerId(), delivery.sellerId(), actor);
    if (!delivery.status().canTransitionTo(DeliveryStatus.PICKED_UP, delivery.method())) {
      throw new IllegalStateException("Cannot confirm pickup from status " + delivery.status());
    }

    Instant now = Instant.now();
    Delivery updated =
        deliveryRepository.save(
            new Delivery(
                delivery.id(),
                delivery.orderId(),
                delivery.publicRef(),
                delivery.partDescription(),
                delivery.buyerId(),
                delivery.sellerId(),
                delivery.method(),
                DeliveryStatus.PICKED_UP,
                delivery.pickupAddress(),
                delivery.destinationAddress(),
                delivery.pickupLat(),
                delivery.pickupLng(),
                delivery.destinationLat(),
                delivery.destinationLng(),
                delivery.providerType(),
                delivery.estimatedArrivalAt(),
                delivery.otpHash(),
                delivery.otpExpiresAt(),
                delivery.otpAttempts(),
                delivery.otpVerified(),
                delivery.createdAt(),
                now));

    DeliveryAssignment assignment =
        updateAssignmentStatus(deliveryId, DeliveryAssignmentStatus.AT_PICKUP, now);
    return toResponse(updated, assignment);
  }

  @Transactional
  public DeliveryResponse updateStatus(
      int deliveryId, DeliveryStatus nextStatus, Sessions.User actor) {
    if (nextStatus == DeliveryStatus.DELIVERED) {
      throw new IllegalArgumentException(
          "Deliveries can only be marked DELIVERED via OTP verification.");
    }
    Delivery delivery = findDeliveryOrThrow(deliveryId);
    requireParticipant(delivery.buyerId(), delivery.sellerId(), actor);
    if (!delivery.status().canTransitionTo(nextStatus, delivery.method())) {
      throw new IllegalStateException(
          "Invalid delivery transition from " + delivery.status() + " to " + nextStatus);
    }

    Instant now = Instant.now();
    Delivery updated =
        deliveryRepository.save(
            new Delivery(
                delivery.id(),
                delivery.orderId(),
                delivery.publicRef(),
                delivery.partDescription(),
                delivery.buyerId(),
                delivery.sellerId(),
                delivery.method(),
                nextStatus,
                delivery.pickupAddress(),
                delivery.destinationAddress(),
                delivery.pickupLat(),
                delivery.pickupLng(),
                delivery.destinationLat(),
                delivery.destinationLng(),
                delivery.providerType(),
                nextStatus == DeliveryStatus.ARRIVED ? now : delivery.estimatedArrivalAt(),
                delivery.otpHash(),
                delivery.otpExpiresAt(),
                delivery.otpAttempts(),
                delivery.otpVerified(),
                delivery.createdAt(),
                now));

    DeliveryAssignmentStatus assignmentStatus =
        switch (nextStatus) {
          case IN_TRANSIT -> DeliveryAssignmentStatus.IN_TRANSIT;
          case ARRIVED -> DeliveryAssignmentStatus.ARRIVED;
          case CANCELLED -> DeliveryAssignmentStatus.CANCELLED;
          default -> null;
        };
    DeliveryAssignment assignment =
        assignmentStatus != null
            ? updateAssignmentStatus(deliveryId, assignmentStatus, now)
            : assignmentRepository.findByDeliveryId(deliveryId).orElse(null);

    if (delivery.method() == DeliveryMethod.THIRD_PARTY && nextStatus == DeliveryStatus.ARRIVED) {
      locationRepository.save(
          new DeliveryLocation(
              null, deliveryId, delivery.destinationLat(), delivery.destinationLng(), now));
    }

    if (delivery.method() == DeliveryMethod.THIRD_PARTY && nextStatus == DeliveryStatus.IN_TRANSIT) {
      simulatedRiderService.advanceSingleDelivery(deliveryId);
      updated = findDeliveryOrThrow(deliveryId);
      assignment = assignmentRepository.findByDeliveryId(deliveryId).orElse(assignment);
    }

    return toResponse(updated, assignment);
  }

  @Transactional(noRollbackFor = IllegalArgumentException.class)
  public DeliveryResponse confirmDeliveryWithOtp(
      int deliveryId, String otp, Sessions.User actor) {
    Delivery delivery = findDeliveryOrThrow(deliveryId);
    requireBuyer(delivery, actor);
    if (delivery.status().isTerminal()) {
      throw new IllegalStateException("Delivery is already " + delivery.status() + ".");
    }
    if (!isOtpConfirmable(delivery)) {
      throw new IllegalStateException(
          "Delivery is not ready for OTP confirmation (current status: " + delivery.status() + ").");
    }

    Instant now = Instant.now();
    try {
      otpService.verifyOrThrow(delivery, otp, now);
    } catch (IllegalArgumentException ex) {
      // Persist failed attempt count before rethrowing.
      deliveryRepository.save(
          new Delivery(
              delivery.id(),
              delivery.orderId(),
              delivery.publicRef(),
              delivery.partDescription(),
              delivery.buyerId(),
              delivery.sellerId(),
              delivery.method(),
              delivery.status(),
              delivery.pickupAddress(),
              delivery.destinationAddress(),
              delivery.pickupLat(),
              delivery.pickupLng(),
              delivery.destinationLat(),
              delivery.destinationLng(),
              delivery.providerType(),
              delivery.estimatedArrivalAt(),
              delivery.otpHash(),
              delivery.otpExpiresAt(),
              delivery.otpAttempts() + 1,
              false,
              delivery.createdAt(),
              now));
      throw ex;
    }

    Delivery completed =
        deliveryRepository.save(
            new Delivery(
                delivery.id(),
                delivery.orderId(),
                delivery.publicRef(),
                delivery.partDescription(),
                delivery.buyerId(),
                delivery.sellerId(),
                delivery.method(),
                DeliveryStatus.DELIVERED,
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
                true,
                delivery.createdAt(),
                now));

    devOtpStore.remove(deliveryId);
    DeliveryAssignment assignment =
        updateAssignmentStatus(deliveryId, DeliveryAssignmentStatus.COMPLETED, now);
    return toResponse(completed, assignment);
  }

  @Transactional(readOnly = true)
  public DevOtpResponse getDevOtp(int deliveryId, Sessions.User actor) {
    if (!otpService.isDevOtpEnabled()) {
      throw new NoSuchElementException("Demo OTP endpoint is disabled.");
    }
    Delivery delivery = findDeliveryOrThrow(deliveryId);
    requireBuyer(delivery, actor);
    DevOtpEntry entry = devOtpStore.get(deliveryId);
    if (entry == null) {
      throw new NoSuchElementException(
          "No active demo OTP available. Seller must mark the delivery READY_FOR_PICKUP first.");
    }
    return new DevOtpResponse(
        deliveryId,
        entry.otp(),
        entry.expiresAt(),
        "DEMO ONLY — disabled in production (DELIVERY_DEV_OTP_ENABLED=false).");
  }

  private boolean isOtpConfirmable(Delivery delivery) {
    return switch (delivery.method()) {
      case BUYER_PICKUP ->
          delivery.status() == DeliveryStatus.READY_FOR_PICKUP
              || delivery.status() == DeliveryStatus.PICKED_UP
              || delivery.status() == DeliveryStatus.ARRIVED;
      case SELLER_DELIVERY ->
          delivery.status() == DeliveryStatus.READY_FOR_PICKUP
              || delivery.status() == DeliveryStatus.PICKED_UP
              || delivery.status() == DeliveryStatus.IN_TRANSIT
              || delivery.status() == DeliveryStatus.ARRIVED;
      case THIRD_PARTY -> delivery.status() == DeliveryStatus.ARRIVED;
    };
  }

  private DeliveryAssignment assignSimulatedRider(Delivery delivery) {
    DeliveryProvider.ProviderBooking booking =
        simulatedProvider.createBooking(
            new DeliveryProvider.ProviderBookingRequest(
                delivery.id(),
                delivery.orderId(),
                delivery.pickupAddress(),
                delivery.destinationAddress(),
                delivery.pickupLat(),
                delivery.pickupLng(),
                delivery.destinationLat(),
                delivery.destinationLng()));
    Instant now = Instant.now();
    return assignmentRepository.save(
        new DeliveryAssignment(
            null,
            delivery.id(),
            booking.riderName(),
            booking.vehicleType(),
            booking.simulatedRiderId(),
            booking.status(),
            now,
            now));
  }

  private DeliveryAssignment updateAssignmentStatus(
      int deliveryId, DeliveryAssignmentStatus status, Instant now) {
    return assignmentRepository
        .findByDeliveryId(deliveryId)
        .map(
            existing ->
                assignmentRepository.save(
                    new DeliveryAssignment(
                        existing.id(),
                        existing.deliveryId(),
                        existing.riderName(),
                        existing.vehicleType(),
                        existing.simulatedRiderId(),
                        status,
                        existing.createdAt(),
                        now)))
        .orElse(null);
  }

  private Delivery findDeliveryOrThrow(int deliveryId) {
    return deliveryRepository
        .findById(deliveryId)
        .orElseThrow(() -> new NoSuchElementException("Delivery not found: #" + deliveryId));
  }

  private void requireParticipant(int buyerId, int sellerId, Sessions.User actor) {
    if (actor == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
    boolean isBuyer = "buyer".equals(actor.role()) && actor.sellerId() == buyerId;
    boolean isSeller = "supplier".equals(actor.role()) && actor.sellerId() == sellerId;
    if (!isBuyer && !isSeller) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
  }

  private void requireBuyer(Delivery delivery, Sessions.User actor) {
    if (actor == null || !"buyer".equals(actor.role()) || actor.sellerId() != delivery.buyerId()) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
  }

  private void requireSeller(Delivery delivery, Sessions.User actor) {
    if (actor == null
        || !"supplier".equals(actor.role())
        || actor.sellerId() != delivery.sellerId()) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
  }

  private String providerForMethod(DeliveryMethod method) {
    return switch (method) {
      case THIRD_PARTY -> SimulatedDeliveryProvider.PROVIDER_CODE;
      case BUYER_PICKUP -> "BUYER_SELF";
      case SELLER_DELIVERY -> "SELLER_OWN";
    };
  }

  private double validateCoord(double value, double min, double max, String name) {
    if (!Double.isFinite(value) || value < min || value > max) {
      throw new IllegalArgumentException("Invalid coordinate for " + name);
    }
    return value;
  }

  // Simulated Nagpur industrial corridor coordinates (Hingna MIDC -> Mihan Industrial Zone).
  private double demoLat(int id, boolean buyer) {
    return (buyer ? 21.0890 : 21.1245) + ((id % 5) * 0.0025);
  }

  private double demoLng(int id, boolean buyer) {
    return (buyer ? 79.0480 : 78.9845) + ((id % 5) * 0.0025);
  }

  private DeliveryResponse toResponse(Delivery d, DeliveryAssignment assignment) {
    String buyerName =
        sellerRepository.findById(d.buyerId()).map(Seller::getName).orElse("Buyer #" + d.buyerId());
    String sellerName =
        sellerRepository
            .findById(d.sellerId())
            .map(Seller::getName)
            .orElse("Seller #" + d.sellerId());

    DeliveryAssignmentResponse assignmentDto =
        assignment == null
            ? null
            : new DeliveryAssignmentResponse(
                assignment.riderName(),
                assignment.vehicleType(),
                assignment.simulatedRiderId(),
                assignment.status().name());

    return new DeliveryResponse(
        d.id(),
        d.orderId(),
        d.publicRef(),
        d.partDescription(),
        d.buyerId(),
        buyerName,
        d.sellerId(),
        sellerName,
        d.method().name(),
        d.status().name(),
        d.pickupAddress(),
        d.destinationAddress(),
        d.pickupLat(),
        d.pickupLng(),
        d.destinationLat(),
        d.destinationLng(),
        d.providerType(),
        d.method() == DeliveryMethod.THIRD_PARTY,
        d.estimatedArrivalAt(),
        d.otpHash() != null && !d.otpVerified(),
        d.otpVerified(),
        Math.max(0, DeliveryOtpService.MAX_ATTEMPTS - d.otpAttempts()),
        assignmentDto,
        d.createdAt(),
        d.updatedAt());
  }

  private record DevOtpEntry(String otp, Instant expiresAt) {}
}
