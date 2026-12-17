package sos.model;

/**
 * Validation and conflict preview classification for a parsed import row.
 */
public enum ImportRowPreviewStatus {
  VALID_NEW,
  CONFLICT_EXISTING_ACTIVE,
  CONFLICT_EXISTING_INACTIVE,
  DUPLICATE_IN_FILE,
  NEEDS_REVIEW,
  INVALID
}
