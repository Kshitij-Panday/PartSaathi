package sos.dto.request;

/**
 * Incoming payload for creating an SOS request via POST /sos.
 */
public record CreateSosRequest(String text, Integer buyer) {
}
