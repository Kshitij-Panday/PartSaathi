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
 * JPA entity tracking wave dispatch and notification/response status per SOS request and seller.
 * Distinguishes matched/unlocked visibility from actual external notification delivery.
 */
@Entity
@Table(
    name = "request_sellers",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_request_sellers_request_seller",
            columnNames = {"request_id", "seller_id"}))
public class RequestSellerEntity {

  public static final String DISPATCH_MATCHED = "MATCHED";
  public static final String DISPATCH_UNLOCKED = "UNLOCKED";
  public static final String DISPATCH_NOTIFIED = "NOTIFIED";

  public static final String RESPONSE_PENDING = "PENDING";
  public static final String RESPONSE_YES = "YES";
  public static final String RESPONSE_NO = "NO";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "request_id", nullable = false)
  private SosRequestEntity sosRequest;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "seller_id", nullable = false)
  private SellerEntity seller;

  @Column(name = "wave_number", nullable = false)
  private int waveNumber;

  @Column(name = "dispatch_status", nullable = false, length = 30)
  private String dispatchStatus;

  @Column(name = "notified_at")
  private Instant notifiedAt;

  @Column(name = "response_status", nullable = false, length = 30)
  private String responseStatus;

  protected RequestSellerEntity() {}

  public RequestSellerEntity(
      SosRequestEntity sosRequest,
      SellerEntity seller,
      int waveNumber,
      String dispatchStatus,
      Instant notifiedAt,
      String responseStatus) {
    this.sosRequest = sosRequest;
    this.seller = seller;
    this.waveNumber = waveNumber;
    this.dispatchStatus = dispatchStatus;
    this.notifiedAt = notifiedAt;
    this.responseStatus = responseStatus;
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

  public int getWaveNumber() {
    return waveNumber;
  }

  public void setWaveNumber(int waveNumber) {
    this.waveNumber = waveNumber;
  }

  public String getDispatchStatus() {
    return dispatchStatus;
  }

  public void setDispatchStatus(String dispatchStatus) {
    this.dispatchStatus = dispatchStatus;
  }

  public Instant getNotifiedAt() {
    return notifiedAt;
  }

  public void setNotifiedAt(Instant notifiedAt) {
    this.notifiedAt = notifiedAt;
  }

  public String getResponseStatus() {
    return responseStatus;
  }

  public void setResponseStatus(String responseStatus) {
    this.responseStatus = responseStatus;
  }
}
