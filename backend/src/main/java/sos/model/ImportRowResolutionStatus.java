package sos.model;

/**
 * Final outcome recorded on each row after import confirmation or cancellation.
 */
public enum ImportRowResolutionStatus {
  PENDING,
  INSERTED,
  UPDATED_ADD,
  UPDATED_REPLACE,
  REACTIVATED,
  SKIPPED,
  NOT_IMPORTED
}
