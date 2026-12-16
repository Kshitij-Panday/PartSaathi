package sos.repository;

import java.util.List;
import java.util.Optional;
import sos.model.PartCompatibility;

/**
 * Storage-agnostic repository contract for persistent part compatibility records.
 */
public interface PartCompatibilityRepository {

  List<PartCompatibility> findByRequestedPartNumber(String normalizedRequestedPartNumber);

  Optional<PartCompatibility> findByRequestedPartNumberAndAlternativePartNumber(
      String normalizedRequestedPartNumber, String normalizedAlternativePartNumber);

  PartCompatibility save(PartCompatibility compatibility);
}
