package sos.repository.jpa;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import sos.repository.jpa.entity.SellerEntity;

/**
 * Spring Data JPA repository for SellerEntity.
 */
interface SpringDataSellerRepository extends JpaRepository<SellerEntity, Integer> {

  @EntityGraph(attributePaths = "inventoryItems")
  Optional<SellerEntity> findWithInventoryById(int id);

  @EntityGraph(attributePaths = "inventoryItems")
  List<SellerEntity> findAllByOrderByIdAsc();

  Optional<SellerEntity> findByName(String name);

  Optional<SellerEntity> findByWhatsappPhone(String whatsappPhone);
}
