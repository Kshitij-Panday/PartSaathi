package sos.repository.memory;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentSkipListMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.Seller;
import sos.repository.SellerRepository;
import sos.whatsapp.service.PhoneNumberNormalizer;

/**
 * Temporary in-memory SellerRepository seeded with the sample sellers.
 */
@Repository
@Profile("memory")
public class InMemorySellerRepository implements SellerRepository {

  private final Map<Integer, Seller> sellers = new ConcurrentSkipListMap<>();

  public InMemorySellerRepository() {
    save(new Seller(1, "Factory A", "factory", 2, 8, 9, 3, "6205-2RS"));
    save(new Seller(2, "Dealer B", "dealer", 4, 15, 18, 0, "6205-2RS", "B-42 BELT"));
    save(new Seller(3, "Factory C", "factory", 1, 1, 8, 9, "6205-2RS"));
    save(new Seller(4, "Repair D", "repair", 3, 5, 6, 0));
    save(new Seller(5, "Factory E", "factory", 6, 0, 0, 0, "6205-ZZ"));
  }

  @Override
  public Optional<Seller> findById(int id) {
    return Optional.ofNullable(sellers.get(id));
  }

  @Override
  public Optional<Seller> findByWhatsappPhone(String whatsappPhone) {
    if (whatsappPhone == null || whatsappPhone.isBlank()) {
      return Optional.empty();
    }
    String normalized;
    try {
      normalized = PhoneNumberNormalizer.normalize(whatsappPhone);
    } catch (IllegalArgumentException ex) {
      return Optional.empty();
    }
    return sellers.values().stream()
        .filter(seller -> normalized.equals(seller.getWhatsappPhone()))
        .findFirst();
  }

  @Override
  public List<Seller> findAll() {
    return List.copyOf(sellers.values());
  }

  @Override
  public Seller save(Seller seller) {
    if (seller.getWhatsappPhone() != null) {
      boolean conflict =
          sellers.values().stream()
              .anyMatch(
                  existing ->
                      existing.getId() != seller.getId()
                          && seller.getWhatsappPhone().equals(existing.getWhatsappPhone()));
      if (conflict) {
        throw new IllegalStateException("WhatsApp phone number is already assigned to another seller.");
      }
    }
    sellers.put(seller.getId(), seller);
    return seller;
  }

  @Override
  public boolean existsById(int id) {
    return sellers.containsKey(id);
  }
}
