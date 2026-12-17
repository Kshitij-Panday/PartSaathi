package sos.repository.memory;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.Match;
import sos.model.SosRequest;
import sos.repository.SosRequestRepository;

/**
 * Temporary in-memory SosRequestRepository with sequential ID generation.
 */
@Repository
@Profile("memory")
public class InMemorySosRequestRepository implements SosRequestRepository {

  private final Map<Integer, SosRequest> requests = new ConcurrentHashMap<>();
  private final AtomicInteger nextId = new AtomicInteger(1);
  private final AtomicInteger nextMatchId = new AtomicInteger(1);

  public List<SosRequest> snapshot() { return List.copyOf(requests.values()); }

  @Override
  public SosRequest save(SosRequest request) {
    if (request.getId() == null) {
      request.setId(nextId.getAndIncrement());
    }
    List<Match> assignedQueue =
        request.getQueue().stream()
            .map(
                m ->
                    m.id() != null
                        ? m
                        : new Match(
                            nextMatchId.getAndIncrement(),
                            m.sellerId(),
                            m.inventoryItemId(),
                            m.route(),
                            m.score(),
                            m.matchedPartNumber(),
                            m.compatibilityClassification(),
                            m.approvalRequired(),
                            m.technicianDecision(),
                            m.decisionNotes(),
                            m.decidedAt(),
                            m.stockReserved()))
            .toList();
    SosRequest stored =
        new SosRequest(
            request.getId(),
            request.getPart(),
            request.getBuyerId(),
            request.getStartTimeMillis(),
            request.getAcceptedSellerId(),
            assignedQueue);
    requests.put(stored.getId(), stored);
    return stored;
  }

  @Override
  public Optional<SosRequest> findById(int id) {
    return Optional.ofNullable(requests.get(id));
  }
}
