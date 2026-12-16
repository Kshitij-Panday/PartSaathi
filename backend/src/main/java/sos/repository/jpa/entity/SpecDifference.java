package sos.repository.jpa.entity;

import java.io.Serializable;

/**
 * JSONB value record capturing a technical specification difference between requested and alternative parts.
 */
public record SpecDifference(String attribute, String requested, String alternative)
    implements Serializable {}
