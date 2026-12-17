package sos.whatsapp.reply;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Parses seller WhatsApp text replies such as:
 * - "YES 500 #PS-K7M2"
 * - "NO #PS-K7M2"
 * - "YES 450" / "NO" (when replying directly to a notification via context.id)
 */
@Component
public class InboundSellerReplyParser {

  private static final Pattern PUBLIC_REF_PATTERN =
      Pattern.compile("(?:^|\\s)#?(PS-[A-Z0-9]{4,10})(?=\\s|$)");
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
    String publicRef = null;
    Integer sosId = null;

    Matcher refMatcher = PUBLIC_REF_PATTERN.matcher(normalized);
    if (refMatcher.find()) {
      publicRef = refMatcher.group(1);
      normalized =
          (normalized.substring(0, refMatcher.start())
                  + " "
                  + normalized.substring(refMatcher.end()))
              .strip()
              .replaceAll("\\s+", " ");
    }

    if (publicRef == null) {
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
    }

    if (YES_ONLY.matcher(normalized).matches()) {
      return ParsedSellerReply.yes(null, publicRef, sosId);
    }

    Matcher yesPriceMatcher = YES_WITH_PRICE.matcher(normalized);
    if (yesPriceMatcher.matches()) {
      double price = Double.parseDouble(yesPriceMatcher.group(1));
      if (!Double.isFinite(price) || price <= 0) {
        return ParsedSellerReply.unrecognized("Quoted price must be positive.");
      }
      return ParsedSellerReply.yes(price, publicRef, sosId);
    }

    if (NO_ONLY.matcher(normalized).matches()) {
      return ParsedSellerReply.no(publicRef, sosId);
    }

    return ParsedSellerReply.unrecognized("Expected YES <price> [#PS-XXXX], NO [#PS-XXXX], or reply-context message.");
  }
}
