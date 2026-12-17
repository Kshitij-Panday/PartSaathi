package sos.repository;

import java.util.List;
import java.util.Optional;
import sos.model.Seller;

/**
 * Storage-agnostic repository contract for Seller persistence.
 */
public interface SellerRepository {

  Optional<Seller> findById(int id);

  Optional<Seller> findByWhatsappPhone(String whatsappPhone);

  List<Seller> findAll();

  Seller save(Seller seller);

  boolean existsById(int id);
}
