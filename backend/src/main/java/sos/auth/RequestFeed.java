package sos.auth;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import sos.model.Offer;
import sos.model.SosRequest;
import sos.repository.OfferRepository;
import sos.repository.memory.InMemorySosRequestRepository;
import sos.service.MatchingService;

/** Read-only account summaries. Listing requests must never trigger dispatch or reveal rival offers. */
@Service
class RequestFeed {
  static final int SIZE = 12;
  record Entry(int id, String part, Instant createdAt, String status, Double price) {}
  record Page(List<Entry> items, Integer next) {}

  private final JdbcTemplate db;
  private final InMemorySosRequestRepository memory;
  private final MatchingService matching;
  private final OfferRepository offers;

  RequestFeed(ObjectProvider<JdbcTemplate> jdbc, ObjectProvider<InMemorySosRequestRepository> memory,
      MatchingService matching, OfferRepository offers) {
    this.db = jdbc.getIfAvailable();
    this.memory = memory.getIfAvailable();
    this.matching = matching;
    this.offers = offers;
  }

  Page list(int account, boolean inbox, long before, String filter, String query) {
    if (before < 1 || query.length() > 120) throw new IllegalArgumentException("Invalid search");
    String term = query.strip().toLowerCase(Locale.ROOT);
    long now = System.currentTimeMillis();
    List<Entry> rows = db == null
        ? inMemory(account, inbox, before, filter, term, now)
        : postgres(account, inbox, before, filter, term, now);
    return rows.size() <= SIZE ? new Page(rows, null)
        : new Page(rows.subList(0, SIZE), rows.get(SIZE - 1).id());
  }

  private List<Entry> inMemory(int account, boolean inbox, long before, String filter,
      String term, long now) {
    return memory.snapshot().stream()
        .filter(r -> r.getId() < before && (r.getPart().toLowerCase(Locale.ROOT).contains(term)
            || r.getId().toString().equals(term)))
        .filter(r -> inbox ? matching.getPingedMatches(r, now).stream()
            .anyMatch(m -> m.sellerId() == account) : r.getBuyerId() == account)
        .sorted(Comparator.comparing(SosRequest::getId).reversed())
        .map(r -> summary(r, account, inbox)).filter(Objects::nonNull)
        .filter(row -> filter.isEmpty() || filter.equals(row.status()))
        .limit(SIZE + 1).toList();
  }

  boolean participated(int id, int supplier) {
    return offers.findByRequestIdAndSellerId(id, supplier).isPresent();
  }

  private Entry summary(SosRequest request, int account, boolean inbox) {
    int id = request.getId();
    Integer accepted = request.getAcceptedSellerId();
    Offer reply = inbox ? offers.findByRequestIdAndSellerId(id, account).orElse(null)
        : offers.findByRequestId(id).stream().filter(Offer::yes)
            .filter(o -> accepted == null || accepted == o.sellerId())
            .filter(o -> request.getQueue().stream()
                .anyMatch(m -> m.sellerId() == o.sellerId() && m.isDispatchEligible()))
            .min(Comparator.comparingDouble(Offer::price)).orElse(null);
    String state;
    if (accepted != null) {
      if (inbox && accepted != account && reply == null) return null;
      state = inbox && accepted != account ? "Closed" : "Accepted";
    } else if (inbox) {
      state = reply == null ? "Needs reply" : reply.yes() ? "Quoted" : "Declined";
    } else {
      state = reply == null ? "Waiting" : "Quotes received";
    }
    return new Entry(id, request.getPart(), Instant.ofEpochMilli(request.getStartTimeMillis()),
        state, reply != null && reply.yes() ? reply.price() : null);
  }

  // Compute eligible rank at read time. Stored wave_order can change when a review is reversed.
  private static final String INBOX = """
      select r.id, r.part, r.created_at,
        case when r.accepted_seller_id=m.seller_id then 'Accepted'
             when r.accepted_seller_id is not null then 'Closed'
             when o.id is null then 'Needs reply' when o.is_yes then 'Quoted'
             else 'Declined' end as state,
        case when o.is_yes then o.price end as price
      from sos_matches m join sos_requests r on r.id=m.request_id
      left join offers o on o.request_id=r.id and o.seller_id=m.seller_id
      where m.seller_id=? and (not m.approval_required or m.technician_decision='APPROVE')
        and (r.accepted_seller_id is null or r.accepted_seller_id=m.seller_id or o.id is not null)
        and (select count(*) from sos_matches earlier where earlier.request_id=r.id
             and earlier.rank_order<m.rank_order
             and (not earlier.approval_required or earlier.technician_decision='APPROVE'))
            < ? * (1 + floor(greatest(0, ? - extract(epoch from r.created_at)*1000) / ?))
      """;

  private static final String HISTORY = """
      select r.id, r.part, r.created_at,
        case when r.accepted_seller_id is not null then 'Accepted'
             when min(o.price) is null then 'Waiting' else 'Quotes received' end as state,
        min(o.price) as price
      from sos_requests r left join offers o on o.request_id=r.id and o.is_yes
        and (r.accepted_seller_id is null or r.accepted_seller_id=o.seller_id)
        and exists (select 1 from sos_matches m where m.request_id=r.id and m.seller_id=o.seller_id
                    and (not m.approval_required or m.technician_decision='APPROVE'))
      where r.buyer_id=? group by r.id
      """;

  private List<Entry> postgres(int account, boolean inbox, long before, String filter,
      String term, long now) {
    String sql = "select * from (" + (inbox ? INBOX : HISTORY) + """
        ) feed where id < ? and (?='' or state=?)
        and (strpos(lower(part), ?) > 0 or cast(id as text)=?)
        order by id desc limit ?
        """;
    Object[] params = inbox
        ? new Object[]{account, MatchingService.WAVE_SIZE, now, MatchingService.WAVE_SECONDS * 1000,
            before, filter, filter, term, term, SIZE + 1}
        : new Object[]{account, before, filter, filter, term, term, SIZE + 1};
    return db.query(sql, (rs, row) -> new Entry(rs.getInt("id"), rs.getString("part"),
        rs.getTimestamp("created_at").toInstant(), rs.getString("state"),
        rs.getObject("price", Double.class)), params);
  }
}
