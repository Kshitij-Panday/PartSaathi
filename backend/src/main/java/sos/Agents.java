package sos;

import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Owner: P3. Swap the insides for Gemini and WhatsApp calls. */
@Component
public class Agents {
  static final Pattern PART = Pattern.compile("\\b\\d{4}-?[A-Z0-9]{2,3}\\b|\\bB-?\\d{2} BELT\\b");

  public String parseRequest(String text) {
    var m = PART.matcher(text.toUpperCase());
    return m.find() ? m.group() : text.strip().toUpperCase();
  }
  // TODO: readLabel(photo), cleanInventory(csv), notify(seller, message)
}
