package sos.service;

import java.util.NoSuchElementException;
import org.springframework.stereotype.Component;
import sos.repository.SellerRepository;

/** Validates supplier existence after the HTTP controller checks session ownership. */
@Component
public class SupplierIdentityResolver {

  private final SellerRepository sellerRepository;

  public SupplierIdentityResolver(SellerRepository sellerRepository) {
    this.sellerRepository = sellerRepository;
  }

  public int resolveSupplierId(Integer requestedSellerId) {
    if (requestedSellerId == null || requestedSellerId <= 0) {
      throw new IllegalArgumentException("sellerId must be a positive integer");
    }
    if (!sellerRepository.existsById(requestedSellerId)) {
      throw new NoSuchElementException("Seller not found");
    }
    return requestedSellerId;
  }
}
