package sos.auth;

import java.util.regex.Pattern;

/** Optional, unverified registration details. Never used for identity or WhatsApp routing. */
record RegistrationContact(String email, String mobile) {
  private static final Pattern LOCAL = Pattern.compile("[a-z0-9!#$%&'*+/=?^_`{}|~.-]+");
  private static final Pattern LABEL = Pattern.compile("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?");

  static RegistrationContact parse(String email, String mobile) {
    String address = Sessions.normalize(email);
    if (!address.isEmpty() && !validEmail(address)) {
      throw new IllegalArgumentException("Enter a valid email address, such as name@example.com.");
    }
    String phone = mobile == null ? "" : mobile.strip();
    if (!phone.isEmpty()) {
      if (phone.length() > 32 || !phone.matches("\\+[1-9][0-9]*(?:[ -][0-9]+)*")) {
        throw new IllegalArgumentException("Start the mobile number with + and a country code. Use digits, spaces or hyphens.");
      }
      phone = phone.replace(" ", "").replace("-", "");
      if (phone.length() < 9 || phone.length() > 16) {
        throw new IllegalArgumentException("Enter 8–15 digits including the country code.");
      }
    }
    return new RegistrationContact(address.isEmpty() ? null : address, phone.isEmpty() ? null : phone);
  }

  private static boolean validEmail(String email) {
    int at = email.indexOf('@');
    if (email.length() > 254 || at < 1 || at > 64) return false;
    String local = email.substring(0, at);
    if (!LOCAL.matcher(local).matches() || local.startsWith(".") || local.endsWith(".")
        || local.contains("..")) return false;
    String[] labels = email.substring(at + 1).split("\\.", -1);
    if (labels.length < 2 || !labels[labels.length - 1].matches("[a-z]{2,63}")) return false;
    for (String label : labels) if (!LABEL.matcher(label).matches()) return false;
    return true;
  }
}
