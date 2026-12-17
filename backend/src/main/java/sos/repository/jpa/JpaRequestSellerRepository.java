package sos.repository.jpa;

import java.util.Collection;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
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
  public boolean isUnlocked(int requestId, int sellerId) {
    return requestSellerRepository.findBySosRequestIdAndSellerId(requestId, sellerId)
        .map(row -> RequestSellerEntity.DISPATCH_UNLOCKED.equals(row.getDispatchStatus())
            || RequestSellerEntity.DISPATCH_NOTIFIED.equals(row.getDispatchStatus()))
        .orElse(false);
  }

  @Override
  @Transactional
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
