package sos.model;

import java.util.List;

/**
 * Domain model representing an SOS spare-part request and its wave queue.
 */
public class SosRequest {
  private Integer id;
  private final String part;
  private final int buyerId;
  private final long startTimeMillis;
  private Integer acceptedSellerId;
  private final List<Match> queue;

  public SosRequest(String part, int buyerId, long startTimeMillis, List<Match> queue) {
    this(null, part, buyerId, startTimeMillis, null, queue);
  }

  public SosRequest(
      Integer id,
      String part,
      int buyerId,
      long startTimeMillis,
      Integer acceptedSellerId,
      List<Match> queue) {
    this.id = id;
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
}
