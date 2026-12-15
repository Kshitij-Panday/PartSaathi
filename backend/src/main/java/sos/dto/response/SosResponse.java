package sos.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Outgoing SOS status response preserving the existing JSON contract.
 */
public record SosResponse(
    int id,
    String part,
    Integer accepted,
    long seconds,
    @JsonProperty("fee_percent") int feePercent,
    List<OfferSummaryResponse> offers) {
}
