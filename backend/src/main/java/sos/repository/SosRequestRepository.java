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

  Optional<SosRequest> findByPublicRef(String publicRef);

  List<SosRequest> findAllOpen();
}
