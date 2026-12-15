package sos.model;

/**
 * Candidate seller match produced for an SOS request, including rescue route and ranking score.
 */
public record Match(int sellerId, String route, double score) {
}
