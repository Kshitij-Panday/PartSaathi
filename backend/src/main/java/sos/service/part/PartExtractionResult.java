package sos.service.part;

import java.util.List;

/**
 * Structured output of industrial spare-part identifier and manufacturer extraction.
 */
public record PartExtractionResult(
    String originalText,
    String normalizedText,
    String primaryPart,
    List<String> candidates,
    String manufacturer,
    List<String> manufacturers) {

  public PartExtractionResult {
    originalText = originalText == null ? "" : originalText;
    normalizedText = normalizedText == null ? "" : normalizedText;
    primaryPart = primaryPart == null ? "" : primaryPart;
    candidates = candidates == null ? List.of() : List.copyOf(candidates);
    manufacturers = manufacturers == null ? List.of() : List.copyOf(manufacturers);
  }

  public boolean hasIdentifiedPart() {
    return !candidates.isEmpty();
  }
}
