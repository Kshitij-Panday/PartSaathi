package sos.model;

/**
 * Lifecycle state of a staged bulk inventory import batch.
 */
public enum ImportBatchStatus {
  PENDING_CONFIRMATION,
  COMMITTING,
  COMMITTED,
  CANCELLED
}
