package sos.repository.jpa;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sos.repository.jpa.entity.SosMatchEntity;

/**
 * Spring Data JPA repository for SosMatchEntity.
 */
interface SpringDataSosMatchRepository extends JpaRepository<SosMatchEntity, Integer> {

  @EntityGraph(attributePaths = "seller")
  List<SosMatchEntity> findBySosRequestIdOrderByRankOrderAsc(int requestId);

  @EntityGraph(attributePaths = "seller")
  Optional<SosMatchEntity> findByIdAndSosRequestId(int id, int requestId);

  @EntityGraph(attributePaths = "seller")
  Optional<SosMatchEntity> findBySosRequestIdAndSellerId(int requestId, int sellerId);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query("UPDATE SosMatchEntity m SET m.stockReserved = true WHERE m.id = :matchId")
  int markStockReserved(@Param("matchId") int matchId);
}
