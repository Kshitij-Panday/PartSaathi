package sos.auth;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import sos.dto.request.TechnicianDecisionRequest;
import sos.dto.response.*;
import sos.model.SosRequest;
import sos.repository.SosRequestRepository;
import sos.service.*;

@RestController
public class Access {
  private final RequestFeed feed;
  private final HttpServletRequest http;
  private final AccountStore store;
  private final SosRequestRepository requests;
  private final MatchingService matching;
  private final AlternativeDiscoveryService alternatives;

  Access(RequestFeed feed, HttpServletRequest http, AccountStore store, SosRequestRepository requests,
      MatchingService matching, AlternativeDiscoveryService alternatives) {
    this.feed = feed;
    this.http = http;
    this.store = store;
    this.requests = requests;
    this.matching = matching;
    this.alternatives = alternatives;
  }

  private Sessions.User actor() { return (Sessions.User) http.getAttribute("actor"); }

  private static ResponseStatusException denied() {
    return new ResponseStatusException(HttpStatus.FORBIDDEN);
  }

  public int identity(String role, Integer claimed) {
    var user = actor();
    if (!role.equals(user.role()) || (claimed != null && claimed != user.sellerId())) throw denied();
    return user.sellerId();
  }

  @GetMapping("/sos/inbox")
  RequestFeed.Page inbox(@RequestParam(defaultValue = "2147483648") long before,
      @RequestParam(defaultValue = "") String status, @RequestParam(defaultValue = "") String q) {
    return feed.list(identity("supplier", null), true, before, status, q);
  }

  @GetMapping("/sos/history")
  RequestFeed.Page history(@RequestParam(defaultValue = "2147483648") long before,
      @RequestParam(defaultValue = "") String status, @RequestParam(defaultValue = "") String q) {
    return feed.list(identity("buyer", null), false, before, status, q);
  }

  private SosRequest request(int id) {
    return requests.findById(id).orElseThrow(Access::denied);
  }

  public void owner(int id) { identity("buyer", request(id).getBuyerId()); }

  public void canRead(int id) {
    var sos = request(id);
    if ("buyer".equals(actor().role())) {
      identity("buyer", sos.getBuyerId());
    } else {
      int seller = identity("supplier", null);
      if (sos.getAcceptedSellerId() != null && sos.getAcceptedSellerId() != seller
          && !feed.participated(id, seller)) throw denied();
      if (matching.getPingedMatches(sos, System.currentTimeMillis()).stream()
          .noneMatch(m -> m.sellerId() == seller)) throw denied();
    }
  }

  public SosResponse visible(SosResponse result) {
    if ("buyer".equals(actor().role())) return result;
    return new SosResponse(result.id(), result.part(), result.accepted(), result.seconds(), 0,
        result.offers().stream().filter(o -> o.seller() == actor().sellerId()).toList());
  }

  private void requireAssigned(SosRequest sos) {
    identity("technician", null);
    var current = store.assignment(sos.getId());
    if (sos.getAcceptedSellerId() != null || current == null
        || !current.technician().equals(actor().username())
        || !current.expires().isAfter(Instant.now())) throw denied();
  }

  public SosAlternativesResponse inspect(int id) {
    if ("technician".equals(actor().role())) requireAssigned(request(id));
    else canRead(id);
    var result = alternatives.getSosAlternatives(id);
    if (!"supplier".equals(actor().role())) return result;
    return new SosAlternativesResponse(id, result.requestedPart(), result.accepted(),
        result.matches().stream().filter(m -> m.sellerId() == actor().sellerId()).toList());
  }

  record AssignmentInput(String username) {}

  @GetMapping("/sos/{id}/technician")
  Object current(@PathVariable int id) {
    owner(id);
    var current = store.assignment(id);
    return current == null || !current.expires().isAfter(Instant.now()) ? null : current;
  }

  @PutMapping("/sos/{id}/technician")
  AccountStore.Assignment assign(@PathVariable int id, @RequestBody AssignmentInput input) {
    owner(id);
    return store.atomic(() -> {
      var sos = requests.findForDecision(id).orElseThrow(Access::denied);
      identity("buyer", sos.getBuyerId());
      if (sos.getAcceptedSellerId() != null) throw denied();
      String name = Sessions.normalize(input.username());
      if (!name.isEmpty()) {
        var reviewer = store.find(name);
        if (reviewer == null || !"technician".equals(reviewer.role()))
          throw new IllegalArgumentException("Enter a registered technician username");
      }
      var assignment = new AccountStore.Assignment(id, name, actor().username(),
          name.isEmpty() ? Instant.EPOCH : Instant.now().plus(24, ChronoUnit.HOURS));
      store.assign(assignment);
      return assignment;
    });
  }

  public SosAlternativeMatchResponse decide(int id, int match, TechnicianDecisionRequest body) {
    requireAssigned(request(id));
    return store.atomic(() -> {
      requireAssigned(requests.findForDecision(id).orElseThrow(Access::denied));
      var updated = alternatives.recordDecision(id, match, body);
      store.review(new AccountStore.Review(id, match, actor().username(),
          updated.technicianDecision(), Instant.now()));
      return updated;
    });
  }
}
