package sos.whatsapp.model;

/**
 * Auditable processing states for an inbound WhatsApp webhook message ID (WAMID).
 */
public enum InboundProcessingStatus {
  PROCESSING,
  PROCESSED,
  FAILED,
  IGNORED
}
