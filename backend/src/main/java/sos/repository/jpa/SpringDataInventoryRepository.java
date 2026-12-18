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

  @EntityGraph(attributePaths = "seller")
  @Query("""
      select i from InventoryItemEntity i where i.active = true and i.quantity > 0
      and (:brand = '' or upper(i.manufacturer) = :brand)
      and (i.normalizedPartNumber in :exact or i.normalizedPartNumber in :alternatives
           or :category = '' or i.category = :category or i.category = 'OTHER')
      order by case when i.normalizedPartNumber in :exact then 0
                    when i.normalizedPartNumber in :alternatives then 1
                    when locate(:term, i.normalizedPartNumber) > 0
                      or locate(:term, upper(i.description)) > 0 then 2 else 3 end,
               i.seller.km, i.id
      """)
  List<InventoryItemEntity> searchStock(Collection<String> exact, Collection<String> alternatives,
      String category, String brand, String term, org.springframework.data.domain.Pageable page);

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
