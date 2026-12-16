package sos.whatsapp.reply;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Parses seller WhatsApp text replies such as "YES", "YES 450", or "NO"
 * (optionally prefixed with an SOS reference like "SOS 12 YES 450" or "#12 YES 450").
 */
@Component
public class InboundSellerReplyParser {

  private static final Pattern SOS_PREFIX =
      Pattern.compile("^(?:SOS\\s*#?\\s*|#)(\\d+)\\s+(.+)$");
  private static final Pattern YES_ONLY = Pattern.compile("^YES$");
  private static final Pattern YES_WITH_PRICE =
      Pattern.compile("^YES\\s+(?:RS\\.?|INR|₹)?\\s*(\\d+(?:\\.\\d{1,2})?)$");
  private static final Pattern NO_ONLY = Pattern.compile("^NO$");

  public ParsedSellerReply parse(String rawText) {
    if (rawText == null || rawText.isBlank()) {
      return ParsedSellerReply.unrecognized("Empty message body.");
    }

    String normalized = rawText.strip().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    Integer sosId = null;

    Matcher sosMatcher = SOS_PREFIX.matcher(normalized);
    if (sosMatcher.matches()) {
      try {
        int parsedId = Integer.parseInt(sosMatcher.group(1));
        if (parsedId > 0) {
          sosId = parsedId;
        }
      } catch (NumberFormatException ex) {
        return ParsedSellerReply.unrecognized("Invalid SOS identifier.");
      }
      normalized = sosMatcher.group(2).strip();
    }

    if (YES_ONLY.matcher(normalized).matches()) {
      return ParsedSellerReply.yes(null, sosId);
    }

    Matcher yesPriceMatcher = YES_WITH_PRICE.matcher(normalized);
    if (yesPriceMatcher.matches()) {
      double price = Double.parseDouble(yesPriceMatcher.group(1));
      if (!Double.isFinite(price) || price <= 0) {
        return ParsedSellerReply.unrecognized("Quoted price must be positive.");
      }
      return ParsedSellerReply.yes(price, sosId);
    }

    if (NO_ONLY.matcher(normalized).matches()) {
      return ParsedSellerReply.no(sosId);
    }

    return ParsedSellerReply.unrecognized("Expected YES, YES <price>, or NO.");
  }
}
