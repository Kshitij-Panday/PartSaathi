package sos.model;

import java.time.Instant;
import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;

/**
 * Domain model representing an SOS spare-part request and its wave queue.
 */
public class SosRequest {
  private static final String REF_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
  private static final SecureRandom RANDOM = new SecureRandom();

  private Integer id;
  private final String publicRef;
  private final String part;
  private final int buyerId;
  private final long startTimeMillis;
  private Integer acceptedSellerId;
  private final List<Match> queue;
  private final Instant deliveryStartedAt;

  public Instant getDeliveryStartedAt() {
    return deliveryStartedAt;
  }

  public SosRequest(String part, int buyerId, long startTimeMillis, List<Match> queue) {
    this(null, null, part, buyerId, startTimeMillis, null, queue);
  }

  public SosRequest(
      Integer id,
      String part,
      int buyerId,
      long startTimeMillis,
      Integer acceptedSellerId,
      List<Match> queue) {
    this(id, null, part, buyerId, startTimeMillis, acceptedSellerId, queue);
  }

  public SosRequest(
      Integer id,
      String publicRef,
      String part,
      int buyerId,
      long startTimeMillis,
      Integer acceptedSellerId,
      List<Match> queue) {
    this(id, publicRef, part, buyerId, startTimeMillis, acceptedSellerId, queue, null);
  }

  public SosRequest(Integer id, String publicRef, String part, int buyerId, long startTimeMillis,
      Integer acceptedSellerId, List<Match> queue, Instant deliveryStartedAt) {
    this.deliveryStartedAt = deliveryStartedAt;
    this.id = id;
    this.publicRef = normalizePublicRef(publicRef);
    this.part = part;
    this.buyerId = buyerId;
    this.startTimeMillis = startTimeMillis;
    this.acceptedSellerId = acceptedSellerId;
    this.queue = List.copyOf(queue);
  }

  public Integer getId() {
    return id;
  }

  public void setId(Integer id) {
    this.id = id;
  }

  public String getPart() {
    return part;
  }

  public int getBuyerId() {
    return buyerId;
  }

  public long getStartTimeMillis() {
    return startTimeMillis;
  }

  public Integer getAcceptedSellerId() {
    return acceptedSellerId;
  }

  public void setAcceptedSellerId(Integer acceptedSellerId) {
    this.acceptedSellerId = acceptedSellerId;
  }

  public List<Match> getQueue() {
    return queue;
  }

  public String getPublicRef() {
    return publicRef;
  }

  public static String generatePublicRef() {
    StringBuilder sb = new StringBuilder("PS-");
    for (int i = 0; i < 10; i++) {
      sb.append(REF_ALPHABET.charAt(RANDOM.nextInt(REF_ALPHABET.length())));
    }
    return sb.toString();
  }

  public static String normalizePublicRef(String rawRef) {
    if (rawRef == null || rawRef.isBlank()) {
      return null;
    }
    String normalized = rawRef.strip().toUpperCase(Locale.ROOT);
    return normalized.startsWith("#") ? normalized.substring(1) : normalized;
  }
}
