package sos.repository.jpa;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sos.repository.jpa.entity.RequestSellerEntity;

/**
 * Spring Data JPA repository for RequestSellerEntity.
 */
interface SpringDataRequestSellerRepository extends JpaRepository<RequestSellerEntity, Integer> {

  List<RequestSellerEntity> findBySosRequestId(int requestId);

  Optional<RequestSellerEntity> findBySosRequestIdAndSellerId(int requestId, int sellerId);

  @Modifying
  @Query(
      "UPDATE RequestSellerEntity rs SET rs.dispatchStatus = :unlockedStatus "
          + "WHERE rs.sosRequest.id = :requestId "
          + "AND rs.seller.id IN :sellerIds "
          + "AND rs.dispatchStatus = :matchedStatus "
          + "AND EXISTS (SELECT m.id FROM SosMatchEntity m WHERE m.sosRequest = rs.sosRequest "
          + "AND m.seller = rs.seller AND m.sosRequest.acceptedSeller IS NULL "
          + "AND (m.approvalRequired = false OR m.technicianDecision = 'APPROVE'))")
  int markUnlockedIfMatched(
      @Param("requestId") int requestId,
      @Param("sellerIds") Collection<Integer> sellerIds,
      @Param("unlockedStatus") String unlockedStatus,
      @Param("matchedStatus") String matchedStatus);

  @Modifying
  @Query(
      "UPDATE RequestSellerEntity rs SET rs.responseStatus = :responseStatus "
          + "WHERE rs.sosRequest.id = :requestId AND rs.seller.id = :sellerId")
  int updateResponseStatus(
      @Param("requestId") int requestId,
      @Param("sellerId") int sellerId,
      @Param("responseStatus") String responseStatus);
}
