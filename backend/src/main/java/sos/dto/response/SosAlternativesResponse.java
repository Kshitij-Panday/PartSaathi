package sos.dto.response;

import java.util.List;

/**
 * Outgoing payload for GET /sos/{id}/alternatives.
 */
public record SosAlternativesResponse(
    int sosId,
    String requestedPart,
    Integer accepted,
    List<SosAlternativeMatchResponse> matches) {}
