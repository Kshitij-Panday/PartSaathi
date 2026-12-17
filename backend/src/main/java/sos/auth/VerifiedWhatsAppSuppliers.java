package sos.auth;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Operator-verified contacts only. Never infer ownership from a seller name or message body. */
@Component
public class VerifiedWhatsAppSuppliers {
  private final AccountStore accounts;
  private final Map<Integer, String> phones = new HashMap<>();
  private final Map<Integer, String> usernames = new HashMap<>();

  VerifiedWhatsAppSuppliers(AccountStore accounts,
      @Value("${WHATSAPP_VERIFIED_SUPPLIERS:}") String bindings) {
    this.accounts = accounts;
    if (bindings.isBlank()) return;
    var numbers = new HashSet<String>();
    var names = new HashSet<String>();
    try {
      for (String binding : bindings.split(",", -1)) {
        String[] fields = binding.strip().split(":", -1);
        int id = Integer.parseInt(fields[0]);
        if (fields.length != 3 || id <= 0 || fields[1].isBlank()
            || !fields[2].matches("[1-9][0-9]{9,14}") || !numbers.add(fields[2])
            || !names.add(fields[1]) || phones.putIfAbsent(id, fields[2]) != null) {
          throw new IllegalArgumentException();
        }
        usernames.put(id, fields[1]);
        // Never let a future registration inherit an unresolved approval.
        if (phoneFor(id).isEmpty()) throw new IllegalArgumentException();
      }
    } catch (IllegalArgumentException e) {
      phones.clear();
      usernames.clear();
      LoggerFactory.getLogger(getClass()).warn("Invalid WhatsApp supplier bindings. All contacts disabled.");
    }
  }

  public boolean configured() {
    return !phones.isEmpty();
  }

  public Optional<String> phoneFor(int sellerId) {
    String name = usernames.get(sellerId);
    if (name == null) return Optional.empty();
    var account = accounts.find(name);
    if (account == null || !"supplier".equals(account.role()) || account.sellerId() != sellerId) {
      return Optional.empty();
    }
    return Optional.of(phones.get(sellerId));
  }

  public Optional<Integer> sellerFor(String sender) {
    return phones.entrySet().stream().filter(e -> e.getValue().equals(sender))
        .map(Map.Entry::getKey).filter(id -> phoneFor(id).isPresent()).findFirst();
  }
}
