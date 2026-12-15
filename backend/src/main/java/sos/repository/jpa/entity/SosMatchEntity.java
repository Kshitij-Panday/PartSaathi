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

/**
 * JPA entity representing a ranked candidate seller match for an SOS request.
 */
@Entity
@Table(
    name = "sos_matches",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_sos_matches_request_seller",
            columnNames = {"request_id", "seller_id"}))
public class SosMatchEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "request_id", nullable = false)
  private SosRequestEntity sosRequest;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "seller_id", nullable = false)
  private SellerEntity seller;

  @Column(nullable = false, length = 30)
  private String route;

  @Column(nullable = false)
  private double score;

  @Column(name = "distance_km", nullable = false)
  private int distanceKm;

  @Column(name = "rank_order", nullable = false)
  private int rankOrder;

  @Column(name = "wave_order", nullable = false)
  private int waveOrder;

  protected SosMatchEntity() {}

  public SosMatchEntity(
      SosRequestEntity sosRequest,
      SellerEntity seller,
      String route,
      double score,
      int distanceKm,
      int rankOrder,
      int waveOrder) {
    this.sosRequest = sosRequest;
    this.seller = seller;
    this.route = route;
    this.score = score;
    this.distanceKm = distanceKm;
    this.rankOrder = rankOrder;
    this.waveOrder = waveOrder;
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

  public String getRoute() {
    return route;
  }

  public double getScore() {
    return score;
  }

  public int getDistanceKm() {
    return distanceKm;
  }

  public int getRankOrder() {
    return rankOrder;
  }

  public int getWaveOrder() {
    return waveOrder;
  }
}
