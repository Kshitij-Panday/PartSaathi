package sos.repository.jpa;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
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

  @EntityGraph(attributePaths = {"buyer", "acceptedSeller", "matches", "matches.seller"})
  Optional<SosRequestEntity> findWithDetailsByPublicRef(String publicRef);

  @EntityGraph(attributePaths = {"buyer", "acceptedSeller", "matches", "matches.seller"})
  List<SosRequestEntity> findByAcceptedSellerIsNullAndStatus(String status);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      "UPDATE SosRequestEntity r SET r.acceptedSeller = :acceptedSeller, r.status = 'ACCEPTED' "
          + "WHERE r.id = :requestId AND r.acceptedSeller IS NULL")
  int claimOpenRequest(
      @Param("requestId") int requestId, @Param("acceptedSeller") SellerEntity acceptedSeller);
}
