package sos.service;

import java.util.NoSuchElementException;
import org.springframework.stereotype.Component;
import sos.repository.SellerRepository;

/**
 * Resolves the active supplier identity for inventory and bulk-import operations.
 *
 * <p>Currently accepts the demo supplier ID from unauthenticated requests and verifies that the
 * seller exists. Once Spring Security is enabled, this boundary will derive the supplier ID from
 * the authenticated principal instead of trusting client-supplied IDs.
 */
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
