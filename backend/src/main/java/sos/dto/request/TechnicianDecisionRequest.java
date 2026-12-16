package sos.dto.request;

/**
 * Request payload for technician approval or rejection of a potential alternative SOS match.
 */
public record TechnicianDecisionRequest(String decision, String notes) {}
