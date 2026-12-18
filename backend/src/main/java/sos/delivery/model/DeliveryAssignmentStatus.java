package sos.delivery.model;

/**
 * Lifecycle states for a simulated or external rider assignment.
 */
public enum DeliveryAssignmentStatus {
  UNASSIGNED,
  ASSIGNED,
  EN_ROUTE_PICKUP,
  AT_PICKUP,
  IN_TRANSIT,
  ARRIVED,
  COMPLETED,
  CANCELLED
}
