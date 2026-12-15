package sos.dto.response;

/**
 * Outgoing error response payload matching {"detail": "..."}.
 */
public record ErrorResponse(String detail) {
}
