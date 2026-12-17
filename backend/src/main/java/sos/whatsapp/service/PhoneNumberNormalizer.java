package sos.whatsapp.service;

/**
 * Validates and normalizes phone numbers into Meta WhatsApp Cloud API E.164 digits-only format.
 */
public final class PhoneNumberNormalizer {

  private static final int MIN_DIGITS = 10;
  private static final int MAX_DIGITS = 15;

  private PhoneNumberNormalizer() {}

  public static String normalize(String rawPhone) {
    if (rawPhone == null || rawPhone.isBlank()) {
      throw new IllegalArgumentException("Recipient phone number is required.");
    }

    String trimmed = rawPhone.strip();
    if (!trimmed.matches("^\\+?[0-9\\s().-]+$")) {
      throw new IllegalArgumentException("Recipient phone number contains invalid characters.");
    }

    String digits = trimmed.replaceAll("\\D", "");
    if (digits.startsWith("00") && digits.length() > 2) {
      digits = digits.substring(2);
    }

    if (digits.length() < MIN_DIGITS || digits.length() > MAX_DIGITS) {
      throw new IllegalArgumentException(
          "Recipient phone number must contain between 10 and 15 digits.");
    }

    if (digits.chars().allMatch(ch -> ch == '0')) {
      throw new IllegalArgumentException("Recipient phone number is invalid.");
    }

    return digits;
  }
}
