package sos.model;

/**
 * Domain value object representing a single specification difference between requested and alternative parts.
 */
public record PartSpecDifference(String attribute, String requested, String alternative) {}
