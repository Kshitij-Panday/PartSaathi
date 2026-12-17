package sos.dto.request;

import java.util.Map;

/**
 * Request payload for re-mapping headers on a pending bulk inventory import batch.
 */
public record RemapImportColumnsRequest(Integer sellerId, Map<String, String> columnMapping) {}
