package sos.repository.jpa;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sos.repository.jpa.entity.SellerEntity;
import sos.repository.jpa.entity.SosRequestEntity;

/**
 * Spring Data JPA repository for SosRequestEntity.
 */
interface SpringDataSosRequestRepository extends JpaRepository<SosRequestEntity, Integer> {

  @EntityGraph(attributePaths = {"buyer", "acceptedSeller", "matches", "matches.seller"})
  Optional<SosRequestEntity> findWithDetailsById(int id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT r FROM SosRequestEntity r WHERE r.id = :requestId")
  Optional<SosRequestEntity> findByIdForUpdate(@Param("requestId") int requestId);

  @Query("SELECT r.id FROM SosRequestEntity r WHERE r.publicRef = :ref")
  Optional<Integer> findIdByPublicRef(@Param("ref") String ref);

  @EntityGraph(attributePaths = {"buyer", "acceptedSeller", "matches", "matches.seller"})
  @Query("SELECT r FROM SosRequestEntity r WHERE r.acceptedSeller IS NULL "
      + "AND r.publicRef IS NOT NULL AND r.status = :status AND r.createdAt > :cutoff")
  List<SosRequestEntity> findDispatchable(@Param("status") String status, @Param("cutoff") Instant cutoff);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      "UPDATE SosRequestEntity r SET r.acceptedSeller = :acceptedSeller, r.status = 'ACCEPTED', "
          + "r.deliveryStartedAt = :deliveryStart "
          + "WHERE r.id = :requestId AND r.acceptedSeller IS NULL")
  int claimOpenRequest(
      @Param("requestId") int requestId, @Param("acceptedSeller") SellerEntity acceptedSeller,
      @Param("deliveryStart") Instant deliveryStart);
}
