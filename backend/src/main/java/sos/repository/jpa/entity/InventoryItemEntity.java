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

/**
 * JPA entity representing a spare part stocked by a seller.
 */
@Entity
@Table(
    name = "inventory_items",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_inventory_seller_part",
            columnNames = {"seller_id", "part_number"}))
public class InventoryItemEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "seller_id", nullable = false)
  private SellerEntity seller;

  @Column(name = "part_number", nullable = false, length = 80)
  private String partNumber;

  @Column(nullable = false)
  private int quantity;

  @Column
  private Double price;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected InventoryItemEntity() {}

  public InventoryItemEntity(
      SellerEntity seller, String partNumber, int quantity, Double price, Instant updatedAt) {
    this.seller = seller;
    this.partNumber = partNumber;
    this.quantity = quantity;
    this.price = price;
    this.updatedAt = updatedAt;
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

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(Instant updatedAt) {
    this.updatedAt = updatedAt;
  }
}
