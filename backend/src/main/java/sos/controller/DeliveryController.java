package sos.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sos.auth.Sessions;
import sos.delivery.model.DeliveryMethod;
import sos.delivery.model.DeliveryStatus;
import sos.delivery.service.DeliveryService;
import sos.dto.request.ConfirmDeliveryOtpRequest;
import sos.dto.request.CreateDeliveryRequest;
import sos.dto.request.UpdateDeliveryMethodRequest;
import sos.dto.request.UpdateDeliveryStatusRequest;
import sos.dto.response.DeliveryResponse;
import sos.dto.response.DeliveryTrackingResponse;
import sos.dto.response.DevOtpResponse;

/**
 * REST controller for the Delivery & Simulated Logistics Tracking module.
 * Protected by Sessions authentication interceptor.
 */
@RestController
@RequestMapping("/api/deliveries")
public class DeliveryController {

  private final DeliveryService deliveryService;
  private final HttpServletRequest http;

  public DeliveryController(DeliveryService deliveryService, HttpServletRequest http) {
    this.deliveryService = deliveryService;
    this.http = http;
  }

  private Sessions.User actor() {
    return (Sessions.User) http.getAttribute("actor");
  }

  @PostMapping("/{orderId}/create")
  public DeliveryResponse createDelivery(
      @PathVariable("orderId") int orderId,
      @RequestBody(required = false) CreateDeliveryRequest request) {
    return deliveryService.createDelivery(orderId, request, actor());
  }

  @GetMapping
  public List<DeliveryResponse> listDeliveries() {
    return deliveryService.listMyDeliveries(actor());
  }

  @GetMapping("/order/{orderId}")
  public DeliveryResponse getByOrder(@PathVariable("orderId") int orderId) {
    return deliveryService.getDeliveryByOrderId(orderId, actor());
  }

  @GetMapping("/{deliveryId}")
  public DeliveryResponse getDelivery(@PathVariable("deliveryId") int deliveryId) {
    return deliveryService.getDelivery(deliveryId, actor());
  }

  @GetMapping("/{deliveryId}/tracking")
  public DeliveryTrackingResponse getTracking(@PathVariable("deliveryId") int deliveryId) {
    return deliveryService.getTracking(deliveryId, actor());
  }

  @PatchMapping("/{deliveryId}/method")
  public DeliveryResponse updateMethod(
      @PathVariable("deliveryId") int deliveryId,
      @RequestBody UpdateDeliveryMethodRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("Delivery method is required");
    }
    return deliveryService.updateMethod(
        deliveryId, DeliveryMethod.fromString(request.method()), actor());
  }

  @PatchMapping("/{deliveryId}/status")
  public DeliveryResponse updateStatus(
      @PathVariable("deliveryId") int deliveryId,
      @RequestBody UpdateDeliveryStatusRequest request) {
    if (request == null || request.status() == null || request.status().isBlank()) {
      throw new IllegalArgumentException("Delivery status is required");
    }
    DeliveryStatus next;
    try {
      next = DeliveryStatus.valueOf(request.status().trim().toUpperCase());
    } catch (IllegalArgumentException ex) {
      throw new IllegalArgumentException("Invalid delivery status: " + request.status());
    }
    return deliveryService.updateStatus(deliveryId, next, actor());
  }

  @PostMapping("/{deliveryId}/pickup-ready")
  public DeliveryResponse markPickupReady(@PathVariable("deliveryId") int deliveryId) {
    return deliveryService.markPickupReady(deliveryId, actor());
  }

  @PostMapping("/{deliveryId}/confirm-pickup")
  public DeliveryResponse confirmPickup(@PathVariable("deliveryId") int deliveryId) {
    return deliveryService.confirmPickup(deliveryId, actor());
  }

  @PostMapping("/{deliveryId}/confirm-delivery")
  public DeliveryResponse confirmDelivery(
      @PathVariable("deliveryId") int deliveryId,
      @RequestBody ConfirmDeliveryOtpRequest request) {
    return deliveryService.confirmDeliveryWithOtp(
        deliveryId, request != null ? request.otp() : null, actor());
  }

  @GetMapping("/{deliveryId}/dev-otp")
  public DevOtpResponse getDevOtp(@PathVariable("deliveryId") int deliveryId) {
    return deliveryService.getDevOtp(deliveryId, actor());
  }
}
