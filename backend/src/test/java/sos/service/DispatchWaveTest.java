package sos.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import sos.dto.request.TechnicianDecisionRequest;
import sos.model.Match;
import sos.repository.SosRequestRepository;

@SpringBootTest
@ActiveProfiles("memory")
class DispatchWaveTest {
  @Autowired SosService sos;
  @Autowired AlternativeDiscoveryService alternatives;
  @Autowired SosRequestRepository requests;
  @Autowired MatchingService matching;

  private List<Integer> visible(int id, long elapsedMillis) {
    var request = requests.findById(id).orElseThrow();
    return matching.getPingedMatches(request, request.getStartTimeMillis() + elapsedMillis)
        .stream().map(Match::sellerId).toList();
  }

  @Test
  void approvalRespectsTheWaveBoundaryAndRejectionRemovesEligibility() {
    int id = sos.createRequest("6205-2RS", 3).id();
    int match = alternatives.getSosAlternatives(id).matches().get(0).matchId();
    assertFalse(visible(id, 30_000).contains(5));
    alternatives.recordDecision(id, match, new TechnicianDecisionRequest("APPROVE", null));
    assertEquals(List.of(1, 4, 2), visible(id, 29_999));
    assertEquals(List.of(1, 4, 2, 5), visible(id, 30_000));
    alternatives.recordDecision(id, match, new TechnicianDecisionRequest("REJECT", null));
    assertFalse(visible(id, 30_000).contains(5));
  }
}
