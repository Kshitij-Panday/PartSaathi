package sos.repository.jpa;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sos.repository.jpa.entity.InventoryItemEntity;

/**
 * Spring Data JPA repository for InventoryItemEntity.
 */
interface SpringDataInventoryRepository extends JpaRepository<InventoryItemEntity, Integer> {

  @EntityGraph(attributePaths = "seller")
  Optional<InventoryItemEntity> findWithSellerById(int id);

  @EntityGraph(attributePaths = "seller")
  Optional<InventoryItemEntity> findWithSellerBySellerIdAndNormalizedPartNumber(
      int sellerId, String normalizedPartNumber);

  @EntityGraph(attributePaths = "seller")
  List<InventoryItemEntity> findBySellerIdAndNormalizedPartNumberIn(
      int sellerId, Collection<String> normalizedPartNumbers);

  @EntityGraph(attributePaths = "seller")
  List<InventoryItemEntity> findBySellerIdOrderByIdAsc(int sellerId);

  @EntityGraph(attributePaths = "seller")
  List<InventoryItemEntity> findBySellerIdAndActiveTrueOrderByIdAsc(int sellerId);

  @EntityGraph(attributePaths = "seller")
  List<InventoryItemEntity>
      findByNormalizedPartNumberAndActiveTrueAndQuantityGreaterThanOrderBySellerKmAscIdAsc(
          String normalizedPartNumber, int minQuantity);

  @EntityGraph(attributePaths = "seller")
  List<InventoryItemEntity> findByActiveTrueAndQuantityGreaterThanOrderBySellerKmAscIdAsc(
      int minQuantity);

  List<InventoryItemEntity> findByNormalizedPartNumberIsNull();

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      "UPDATE InventoryItemEntity i SET i.quantity = i.quantity - 1, i.updatedAt = :now "
          + "WHERE i.id = :id AND i.seller.id = :sellerId "
          + "AND i.normalizedPartNumber = :normalizedPartNumber "
          + "AND i.active = true AND i.quantity >= 1")
  int reserveOneUnit(
      @Param("id") int id,
      @Param("sellerId") int sellerId,
      @Param("normalizedPartNumber") String normalizedPartNumber,
      @Param("now") Instant now);
}
