package sos.dto.response;

import java.time.Instant;

public record DevOtpResponse(int deliveryId, String otp, Instant expiresAt, String note) {}
