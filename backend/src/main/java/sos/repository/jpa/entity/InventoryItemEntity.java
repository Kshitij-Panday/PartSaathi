package sos.repository.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * JPA entity representing a spare part stocked by a seller.
 */
@Entity
@Table(
    name = "inventory_items",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_inventory_seller_norm_part",
          columnNames = {"seller_id", "normalized_part_number"})
    })
public class InventoryItemEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "seller_id", nullable = false)
  private SellerEntity seller;

  @Column(name = "part_number", nullable = false, length = 80)
  private String partNumber;

  @Column(name = "normalized_part_number", length = 80)
  private String normalizedPartNumber;

  @Column(name = "manufacturer", length = 120)
  private String manufacturer;

  @Column(name = "description", length = 500)
  private String description;

  @Column(
      name = "category",
      nullable = false,
      length = 40,
      columnDefinition = "varchar(40) not null default 'OTHER'")
  private String category = "OTHER";

  @Column(nullable = false)
  private int quantity;

  @Column
  private Double price;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "specifications", columnDefinition = "jsonb")
  private Map<String, String> specifications = new LinkedHashMap<>();

  @Column(
      name = "active",
      nullable = false,
      columnDefinition = "boolean not null default true")
  private boolean active = true;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected InventoryItemEntity() {}

  public InventoryItemEntity(
      SellerEntity seller, String partNumber, int quantity, Double price, Instant updatedAt) {
    this(
        seller,
        partNumber,
        normalize(partNumber),
        null,
        null,
        "OTHER",
        quantity,
        price,
        Map.of(),
        true,
        updatedAt);
  }

  public InventoryItemEntity(
      SellerEntity seller,
      String partNumber,
      String normalizedPartNumber,
      String manufacturer,
      String description,
      String category,
      int quantity,
      Double price,
      Map<String, String> specifications,
      boolean active,
      Instant updatedAt) {
    this.seller = seller;
    this.partNumber = partNumber;
    this.normalizedPartNumber = normalizedPartNumber;
    this.manufacturer = manufacturer;
    this.description = description;
    this.category = category != null ? category : "OTHER";
    this.quantity = quantity;
    this.price = price;
    this.specifications =
        specifications != null ? new LinkedHashMap<>(specifications) : new LinkedHashMap<>();
    this.active = active;
    this.updatedAt = updatedAt;
  }

  private static String normalize(String raw) {
    return raw == null ? null : raw.trim().toUpperCase().replaceAll("\\s+", " ");
  }

  public Integer getId() {
    return id;
  }

  public SellerEntity getSeller() {
    return seller;
  }

  public String getPartNumber() {
    return partNumber;
  }

  public void setPartNumber(String partNumber) {
    this.partNumber = partNumber;
  }

  public String getNormalizedPartNumber() {
    return normalizedPartNumber;
  }

  public void setNormalizedPartNumber(String normalizedPartNumber) {
    this.normalizedPartNumber = normalizedPartNumber;
  }

  public String getManufacturer() {
    return manufacturer;
  }

  public void setManufacturer(String manufacturer) {
    this.manufacturer = manufacturer;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = description;
  }

  public String getCategory() {
    return category;
  }

  public void setCategory(String category) {
    this.category = category;
  }

  public int getQuantity() {
    return quantity;
  }

  public void setQuantity(int quantity) {
    this.quantity = quantity;
  }

  public Double getPrice() {
    return price;
  }

  public void setPrice(Double price) {
    this.price = price;
  }

  public Map<String, String> getSpecifications() {
    return specifications == null ? Map.of() : specifications;
  }

  public void setSpecifications(Map<String, String> specifications) {
    this.specifications =
        specifications != null ? new LinkedHashMap<>(specifications) : new LinkedHashMap<>();
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(Instant updatedAt) {
    this.updatedAt = updatedAt;
  }
}
