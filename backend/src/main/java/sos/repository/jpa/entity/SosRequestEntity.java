package sos.repository.jpa.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * JPA entity representing an emergency spare-part SOS request.
 */
@Entity
@Table(name = "sos_requests")
public class SosRequestEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "buyer_id", nullable = false)
  private SellerEntity buyer;

  @Column(name = "public_ref", length = 20, unique = true)
  private String publicRef;

  @Column(nullable = false, length = 120)
  private String part;

  @Column(nullable = false, length = 20)
  private String status;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "accepted_seller_id")
  private SellerEntity acceptedSeller;

  @Column(name = "delivery_started_at")
  private Instant deliveryStartedAt;

  public Instant getDeliveryStartedAt() {
    return deliveryStartedAt;
  }

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @OneToMany(mappedBy = "sosRequest", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("rankOrder ASC")
  private List<SosMatchEntity> matches = new ArrayList<>();

  protected SosRequestEntity() {}

  public SosRequestEntity(
      SellerEntity buyer,
      String publicRef,
      String part,
      String status,
      SellerEntity acceptedSeller,
      Instant createdAt) {
    this.buyer = buyer;
    this.publicRef = publicRef;
    this.part = part;
    this.status = status;
    this.acceptedSeller = acceptedSeller;
    this.createdAt = createdAt;
  }

  public Integer getId() {
    return id;
  }

  public SellerEntity getBuyer() {
    return buyer;
  }

  public String getPart() {
    return part;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public SellerEntity getAcceptedSeller() {
    return acceptedSeller;
  }

  public void setAcceptedSeller(SellerEntity acceptedSeller) {
    this.acceptedSeller = acceptedSeller;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public List<SosMatchEntity> getMatches() {
    return matches;
  }

  public String getPublicRef() {
    return publicRef;
  }

  public void setPublicRef(String publicRef) {
    this.publicRef = publicRef;
  }
}
