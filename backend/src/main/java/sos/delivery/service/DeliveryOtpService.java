package sos.delivery.service;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import sos.delivery.model.Delivery;

/**
 * Generates and verifies four-digit delivery confirmation OTPs using salted SHA-256 hashes,
 * expiration windows, and attempt limits. Plaintext OTPs are never returned in normal responses.
 */
@Service
public class DeliveryOtpService {

  private static final Logger log = LoggerFactory.getLogger(DeliveryOtpService.class);
  public static final int MAX_ATTEMPTS = 5;
  public static final int EXPIRY_MINUTES = 30;

  private final SecureRandom random = new SecureRandom();
  private final boolean devOtpEnabled;

  public DeliveryOtpService(
      @Value("${delivery.dev-otp-enabled:true}") boolean devOtpEnabled) {
    this.devOtpEnabled = devOtpEnabled;
  }

  public boolean isDevOtpEnabled() {
    return devOtpEnabled;
  }

  public GeneratedOtp generateForDelivery(int deliveryId) {
    int code = random.nextInt(10000);
    String plaintext = String.format("%04d", code);
    String hash = hashOtp(plaintext);
    Instant expiresAt = Instant.now().plus(EXPIRY_MINUTES, ChronoUnit.MINUTES);
    if (devOtpEnabled) {
      log.info("DEMO/DEV Delivery OTP generated for deliveryId={}: {}", deliveryId, plaintext);
    }
    return new GeneratedOtp(plaintext, hash, expiresAt);
  }

  public void verifyOrThrow(Delivery delivery, String rawOtp, Instant now) {
    if (delivery.otpVerified()) {
      throw new IllegalStateException("Delivery OTP has already been used.");
    }
    if (delivery.otpHash() == null || delivery.otpExpiresAt() == null) {
      throw new IllegalStateException("Delivery OTP has not been generated yet.");
    }
    if (now.isAfter(delivery.otpExpiresAt())) {
      throw new IllegalStateException("Delivery OTP has expired.");
    }
    if (delivery.otpAttempts() >= MAX_ATTEMPTS) {
      throw new IllegalStateException("Maximum OTP verification attempts exceeded.");
    }
    if (rawOtp == null || !rawOtp.strip().matches("\\d{4}")) {
      throw new IllegalArgumentException("Enter a valid 4-digit delivery OTP.");
    }
    if (!matchesHash(rawOtp.strip(), delivery.otpHash())) {
      throw new IllegalArgumentException("Incorrect delivery OTP.");
    }
  }

  private static final int PBKDF2_ITERATIONS = 120_000;
  private static final int PBKDF2_KEY_BITS = 256;

  String hashOtp(String plaintext) {
    byte[] salt = new byte[16];
    random.nextBytes(salt);
    byte[] digest = pbkdf2(salt, plaintext);
    return HexFormat.of().formatHex(salt) + "." + HexFormat.of().formatHex(digest);
  }

  boolean matchesHash(String plaintext, String storedHash) {
    if (storedHash == null || !storedHash.contains(".")) {
      return false;
    }
    String[] parts = storedHash.split("\\.", 2);
    if (parts.length != 2) {
      return false;
    }
    try {
      byte[] salt = HexFormat.of().parseHex(parts[0]);
      byte[] expected = HexFormat.of().parseHex(parts[1]);
      byte[] actual = pbkdf2(salt, plaintext);
      return MessageDigest.isEqual(expected, actual);
    } catch (IllegalArgumentException ex) {
      return false;
    }
  }

  private byte[] pbkdf2(byte[] salt, String plaintext) {
    PBEKeySpec spec = new PBEKeySpec(plaintext.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS);
    try {
      return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
          .generateSecret(spec)
          .getEncoded();
    } catch (GeneralSecurityException ex) {
      throw new IllegalStateException("PBKDF2WithHmacSHA256 unavailable", ex);
    } finally {
      spec.clearPassword();
    }
  }

  public record GeneratedOtp(String plaintext, String hash, Instant expiresAt) {}
}
