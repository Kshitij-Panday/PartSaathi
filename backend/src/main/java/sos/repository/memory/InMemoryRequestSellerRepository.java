package sos.repository.memory;

import java.util.Collection;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.repository.RequestSellerRepository;

/**
 * In-memory no-op RequestSellerRepository active when running with the "memory" profile.
 */
@Repository
@Profile("memory")
public class InMemoryRequestSellerRepository implements RequestSellerRepository {

  @Override
  public void markUnlocked(int requestId, Collection<Integer> sellerIds) {
    // In-memory mode derives active wave visibility directly from SosRequest.queue and startTimeMillis.
  }
}
