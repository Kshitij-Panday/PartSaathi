package sos.repository.jpa.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.ArrayList;
import java.util.List;

/**
 * JPA entity representing a factory, dealer, or repair shop seller.
 */
@Entity
@Table(
    name = "sellers",
    uniqueConstraints = {
      @UniqueConstraint(name = "uk_sellers_name", columnNames = "name"),
      @UniqueConstraint(name = "uk_sellers_whatsapp_phone", columnNames = "whatsapp_phone")
    })
public class SellerEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(nullable = false, length = 120)
  private String name;

  @Column(nullable = false, length = 30)
  private String kind;

  @Column(nullable = false)
  private int km;

  @Column(nullable = false)
  private int helped;

  @Column(nullable = false)
  private int asked;

  @Column(nullable = false)
  private int taken;

  @Column(name = "whatsapp_phone", length = 20)
  private String whatsappPhone;

  @OneToMany(mappedBy = "seller", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<InventoryItemEntity> inventoryItems = new ArrayList<>();

  protected SellerEntity() {}

  public SellerEntity(String name, String kind, int km, int helped, int asked, int taken) {
    this.name = name;
    this.kind = kind;
    this.km = km;
    this.helped = helped;
    this.asked = asked;
    this.taken = taken;
  }

  public Integer getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getKind() {
    return kind;
  }

  public void setKind(String kind) {
    this.kind = kind;
  }

  public int getKm() {
    return km;
  }

  public void setKm(int km) {
    this.km = km;
  }

  public int getHelped() {
    return helped;
  }

  public void setHelped(int helped) {
    this.helped = helped;
  }

  public int getAsked() {
    return asked;
  }

  public void setAsked(int asked) {
    this.asked = asked;
  }

  public int getTaken() {
    return taken;
  }

  public void setTaken(int taken) {
    this.taken = taken;
  }

  public List<InventoryItemEntity> getInventoryItems() {
    return inventoryItems;
  }

  public String getWhatsappPhone() {
    return whatsappPhone;
  }

  public void setWhatsappPhone(String whatsappPhone) {
    this.whatsappPhone = whatsappPhone;
  }
}
