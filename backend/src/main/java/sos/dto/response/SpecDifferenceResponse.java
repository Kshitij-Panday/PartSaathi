package sos.dto.response;

/**
 * Outgoing representation of a specification difference between requested and alternative parts.
 */
public record SpecDifferenceResponse(String attribute, String requested, String alternative) {}
