package sos.repository;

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
}
