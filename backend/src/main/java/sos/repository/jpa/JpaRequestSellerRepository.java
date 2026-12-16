package sos.repository.jpa;

import java.util.Collection;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.repository.RequestSellerRepository;
import sos.repository.jpa.entity.RequestSellerEntity;

/**
 * PostgreSQL/JPA adapter for tracking per-request wave unlock transitions without duplicate rows.
 */
@Repository
@Profile("!memory")
public class JpaRequestSellerRepository implements RequestSellerRepository {

  private final SpringDataRequestSellerRepository requestSellerRepository;

  public JpaRequestSellerRepository(SpringDataRequestSellerRepository requestSellerRepository) {
    this.requestSellerRepository = requestSellerRepository;
  }

  @Override
  public void markUnlocked(int requestId, Collection<Integer> sellerIds) {
    if (sellerIds == null || sellerIds.isEmpty()) {
      return;
    }
    requestSellerRepository.markUnlockedIfMatched(
        requestId,
        sellerIds,
        RequestSellerEntity.DISPATCH_UNLOCKED,
        RequestSellerEntity.DISPATCH_MATCHED);
  }
}
