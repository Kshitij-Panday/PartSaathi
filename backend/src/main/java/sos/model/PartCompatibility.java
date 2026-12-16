package sos.model;

import java.util.List;

/**
 * Domain model representing a persistent part compatibility record.
 */
public record PartCompatibility(
    Integer id,
    String requestedPartNumber,
    String alternativePartNumber,
    PartCategory category,
    CompatibilityClassification classification,
    List<PartSpecDifference> specificationDifferences,
    List<String> requiredChecks,
    String evidenceReference,
    String verificationStatus,
    boolean approvalRequired) {}
