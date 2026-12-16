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

  @Column(name = "inventory_item_id")
  private Integer inventoryItemId;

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

  @Column(name = "matched_part_number", length = 80)
  private String matchedPartNumber;

  @Column(name = "compatibility_classification", length = 40)
  private String compatibilityClassification;

  @Column(
      name = "approval_required",
      nullable = false,
      columnDefinition = "boolean not null default false")
  private boolean approvalRequired = false;

  @Column(name = "technician_decision", length = 20)
  private String technicianDecision;

  @Column(name = "decision_notes", length = 500)
  private String decisionNotes;

  @Column(name = "decided_at")
  private Instant decidedAt;

  @Column(
      name = "stock_reserved",
      nullable = false,
      columnDefinition = "boolean not null default false")
  private boolean stockReserved = false;

  protected SosMatchEntity() {}

  public SosMatchEntity(
      SosRequestEntity sosRequest,
      SellerEntity seller,
      String route,
      double score,
      int distanceKm,
      int rankOrder,
      int waveOrder) {
    this(
        sosRequest,
        seller,
        null,
        route,
        score,
        distanceKm,
        rankOrder,
        waveOrder,
        null,
        null,
        false,
        null,
        null,
        null,
        false);
  }

  public SosMatchEntity(
      SosRequestEntity sosRequest,
      SellerEntity seller,
      Integer inventoryItemId,
      String route,
      double score,
      int distanceKm,
      int rankOrder,
      int waveOrder,
      String matchedPartNumber,
      String compatibilityClassification,
      boolean approvalRequired,
      String technicianDecision,
      String decisionNotes,
      Instant decidedAt,
      boolean stockReserved) {
    this.sosRequest = sosRequest;
    this.seller = seller;
    this.inventoryItemId = inventoryItemId;
    this.route = route;
    this.score = score;
    this.distanceKm = distanceKm;
    this.rankOrder = rankOrder;
    this.waveOrder = waveOrder;
    this.matchedPartNumber = matchedPartNumber;
    this.compatibilityClassification = compatibilityClassification;
    this.approvalRequired = approvalRequired;
    this.technicianDecision = technicianDecision;
    this.decisionNotes = decisionNotes;
    this.decidedAt = decidedAt;
    this.stockReserved = stockReserved;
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

  public Integer getInventoryItemId() {
    return inventoryItemId;
  }

  public void setInventoryItemId(Integer inventoryItemId) {
    this.inventoryItemId = inventoryItemId;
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

  public void setWaveOrder(int waveOrder) {
    this.waveOrder = waveOrder;
  }

  public String getMatchedPartNumber() {
    return matchedPartNumber;
  }

  public String getCompatibilityClassification() {
    return compatibilityClassification;
  }

  public boolean isApprovalRequired() {
    return approvalRequired;
  }

  public String getTechnicianDecision() {
    return technicianDecision;
  }

  public void setTechnicianDecision(String technicianDecision) {
    this.technicianDecision = technicianDecision;
  }

  public String getDecisionNotes() {
    return decisionNotes;
  }

  public void setDecisionNotes(String decisionNotes) {
    this.decisionNotes = decisionNotes;
  }

  public Instant getDecidedAt() {
    return decidedAt;
  }

  public void setDecidedAt(Instant decidedAt) {
    this.decidedAt = decidedAt;
  }

  public boolean isStockReserved() {
    return stockReserved;
  }

  public void setStockReserved(boolean stockReserved) {
    this.stockReserved = stockReserved;
  }
}
