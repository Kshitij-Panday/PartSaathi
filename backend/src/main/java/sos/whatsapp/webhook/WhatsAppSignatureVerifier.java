package sos.whatsapp.webhook;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;
import sos.whatsapp.config.WhatsAppProperties;

/**
 * Validates Meta X-Hub-Signature-256 webhook headers using HMAC-SHA256 and constant-time comparison.
 */
@Component
public class WhatsAppSignatureVerifier {

  private static final String SIGNATURE_PREFIX = "sha256=";
  private static final String HMAC_ALGORITHM = "HmacSHA256";

  private final WhatsAppProperties properties;

  public WhatsAppSignatureVerifier(WhatsAppProperties properties) {
    this.properties = properties;
  }

  public boolean isValid(byte[] rawPayload, String signatureHeader) {
    if (!properties.hasWebhookSignatureConfig()) {
      return false;
    }
    if (rawPayload == null || signatureHeader == null || !signatureHeader.startsWith(SIGNATURE_PREFIX)) {
      return false;
    }

    String providedHex = signatureHeader.substring(SIGNATURE_PREFIX.length()).strip();
    if (providedHex.length() != 64) {
      return false;
    }

    byte[] providedBytes;
    try {
      providedBytes = HexFormat.of().parseHex(providedHex);
    } catch (IllegalArgumentException ex) {
      return false;
    }

    byte[] expectedBytes = computeHmacSha256(rawPayload, properties.getAppSecret());
    return expectedBytes != null && MessageDigest.isEqual(expectedBytes, providedBytes);
  }

  public static String signForTest(byte[] rawPayload, String appSecret) {
    byte[] digest = computeHmacSha256(rawPayload, appSecret);
    return digest == null ? "" : SIGNATURE_PREFIX + HexFormat.of().formatHex(digest);
  }

  private static byte[] computeHmacSha256(byte[] payload, String secret) {
    try {
      Mac mac = Mac.getInstance(HMAC_ALGORITHM);
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
      return mac.doFinal(payload);
    } catch (GeneralSecurityException ex) {
      return null;
    }
  }
}
