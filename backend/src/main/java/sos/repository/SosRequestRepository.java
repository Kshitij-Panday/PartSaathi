package sos.repository;

import java.util.List;
import java.util.Optional;
import sos.model.SosRequest;

/**
 * Storage-agnostic repository contract for SosRequest persistence.
 */
public interface SosRequestRepository {

  SosRequest save(SosRequest request);

  Optional<SosRequest> findById(int id);

  /** The JPA adapter serializes technician changes with acceptance before reading matches. */
  default Optional<SosRequest> findForDecision(int id) {
    return findById(id);
  }

  Optional<Integer> findIdByPublicRef(String publicRef);

  List<SosRequest> findOpenForWhatsApp(long cutoffMillis);

  default Optional<SosRequest> findOpenForReply(int id) {
    return findForDecision(id).filter(r -> r.getAcceptedSellerId() == null);
  }
}
