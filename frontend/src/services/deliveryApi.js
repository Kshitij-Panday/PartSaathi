import { apiRequest } from "./apiClient.js";
export { fetchOsrmRoute, haversineDistanceKm } from "../utils/deliveryGeo.js";

export function listDeliveries() {
  return apiRequest("/api/deliveries");
}

export function createDelivery(orderId, payload = {}) {
  return apiRequest(`/api/deliveries/${orderId}/create`, {
    method: "POST",
    body: payload,
  });
}

export function getDeliveryByOrder(orderId) {
  return apiRequest(`/api/deliveries/order/${orderId}`);
}

export function getDelivery(deliveryId) {
  return apiRequest(`/api/deliveries/${deliveryId}`);
}

export function getDeliveryTracking(deliveryId) {
  return apiRequest(`/api/deliveries/${deliveryId}/tracking`);
}

export function updateDeliveryMethod(deliveryId, method) {
  return apiRequest(`/api/deliveries/${deliveryId}/method`, {
    method: "PATCH",
    body: { method },
  });
}

export function updateDeliveryStatus(deliveryId, status) {
  return apiRequest(`/api/deliveries/${deliveryId}/status`, {
    method: "PATCH",
    body: { status },
  });
}

export function markPickupReady(deliveryId) {
  return apiRequest(`/api/deliveries/${deliveryId}/pickup-ready`, {
    method: "POST",
    body: {},
  });
}

export function confirmPickup(deliveryId) {
  return apiRequest(`/api/deliveries/${deliveryId}/confirm-pickup`, {
    method: "POST",
    body: {},
  });
}

export function confirmDeliveryWithOtp(deliveryId, otp) {
  return apiRequest(`/api/deliveries/${deliveryId}/confirm-delivery`, {
    method: "POST",
    body: { otp },
  });
}

export function getDevOtp(deliveryId) {
  return apiRequest(`/api/deliveries/${deliveryId}/dev-otp`);
}
