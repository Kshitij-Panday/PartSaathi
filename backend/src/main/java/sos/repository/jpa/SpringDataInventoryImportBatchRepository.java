package sos.repository.jpa;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sos.repository.jpa.entity.InventoryImportBatchEntity;

/**
 * Spring Data JPA repository for InventoryImportBatchEntity.
 */
interface SpringDataInventoryImportBatchRepository
    extends JpaRepository<InventoryImportBatchEntity, Integer> {

  @EntityGraph(attributePaths = {"seller", "rows"})
  Optional<InventoryImportBatchEntity> findWithDetailsById(int id);

  @EntityGraph(attributePaths = "seller")
  List<InventoryImportBatchEntity> findBySellerIdOrderByCreatedAtDescIdDesc(int sellerId);

  @EntityGraph(attributePaths = "seller")
  Optional<InventoryImportBatchEntity>
      findFirstBySellerIdAndFileSha256AndStatusOrderByConfirmedAtDescIdDesc(
          int sellerId, String fileSha256, String status);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      "UPDATE InventoryImportBatchEntity b SET b.status = 'COMMITTING' "
          + "WHERE b.id = :batchId AND b.status = 'PENDING_CONFIRMATION'")
  int claimBatchForCommit(@Param("batchId") int batchId);
}
