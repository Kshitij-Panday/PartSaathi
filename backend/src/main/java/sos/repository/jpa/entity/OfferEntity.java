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
 * JPA entity representing a seller's yes/no reply and quoted price for an SOS request.
 */
@Entity
@Table(
    name = "offers",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_offers_request_seller",
            columnNames = {"request_id", "seller_id"}))
public class OfferEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "request_id", nullable = false)
  private SosRequestEntity sosRequest;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "seller_id", nullable = false)
  private SellerEntity seller;

  @Column(name = "is_yes", nullable = false)
  private boolean yes;

  @Column(nullable = false)
  private double price;

  @Column(name = "replied_at", nullable = false)
  private Instant repliedAt;

  protected OfferEntity() {}

  public OfferEntity(
      SosRequestEntity sosRequest,
      SellerEntity seller,
      boolean yes,
      double price,
      Instant repliedAt) {
    this.sosRequest = sosRequest;
    this.seller = seller;
    this.yes = yes;
    this.price = price;
    this.repliedAt = repliedAt;
  }

  public Integer getId() {
    return id;
  }

  public SosRequestEntity getSosRequest() {
    return sosRequest;
  }

  public SellerEntity getSeller() {
    return seller;
  }

  public boolean isYes() {
    return yes;
  }

  public void setYes(boolean yes) {
    this.yes = yes;
  }

  public double getPrice() {
    return price;
  }

  public void setPrice(double price) {
    this.price = price;
  }

  public Instant getRepliedAt() {
    return repliedAt;
  }

  public void setRepliedAt(Instant repliedAt) {
    this.repliedAt = repliedAt;
  }
}
