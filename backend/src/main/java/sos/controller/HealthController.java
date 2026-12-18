package sos.controller;

import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Readiness without opening a session or waking a suspended Neon compute on each probe. */
@RestController
@Profile("render")
public class HealthController {
  private final ApplicationAvailability availability;

  public HealthController(ApplicationAvailability availability) {
    this.availability = availability;
  }

  @GetMapping("/healthz")
  public ResponseEntity<Void> health() {
    return ResponseEntity.status(availability.getReadinessState() == ReadinessState.ACCEPTING_TRAFFIC
        ? 200 : 503).build();
  }
}
