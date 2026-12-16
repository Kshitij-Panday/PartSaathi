package sos.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sos.dto.request.TechnicianDecisionRequest;
import sos.dto.response.SosAlternativeMatchResponse;
import sos.dto.response.SosAlternativesResponse;
import sos.service.AlternativeDiscoveryService;

/**
 * REST controller exposing per-SOS alternative recommendations and technician approval decisions.
 */
@RestController
@RequestMapping("/sos/{id}")
public class SosAlternativeController {

  private final AlternativeDiscoveryService alternativeDiscoveryService;

  public SosAlternativeController(AlternativeDiscoveryService alternativeDiscoveryService) {
    this.alternativeDiscoveryService = alternativeDiscoveryService;
  }

  @GetMapping("/alternatives")
  public SosAlternativesResponse getSosAlternatives(@PathVariable("id") int requestId) {
    return alternativeDiscoveryService.getSosAlternatives(requestId);
  }

  @PostMapping("/matches/{matchId}/decision")
  public SosAlternativeMatchResponse decideAlternativeMatch(
      @PathVariable("id") int requestId,
      @PathVariable("matchId") int matchId,
      @RequestBody TechnicianDecisionRequest request) {
    return alternativeDiscoveryService.recordDecision(requestId, matchId, request);
  }
}
