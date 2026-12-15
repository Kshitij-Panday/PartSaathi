package sos.repository.memory;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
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

  @Override
  public SosRequest save(SosRequest request) {
    if (request.getId() == null) {
      request.setId(nextId.getAndIncrement());
    }
    requests.put(request.getId(), request);
    return request;
  }

  @Override
  public Optional<SosRequest> findById(int id) {
    return Optional.ofNullable(requests.get(id));
  }
}
