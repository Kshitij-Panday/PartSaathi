package sos.repository.jpa;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import sos.repository.jpa.entity.OfferEntity;

/**
 * Spring Data JPA repository for OfferEntity.
 */
interface SpringDataOfferRepository extends JpaRepository<OfferEntity, Integer> {

  Optional<OfferEntity> findBySosRequestIdAndSellerId(int requestId, int sellerId);

  List<OfferEntity> findBySosRequestId(int requestId);
}
