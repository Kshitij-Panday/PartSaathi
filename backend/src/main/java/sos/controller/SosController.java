package sos.controller;

import sos.auth.Access;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import sos.dto.request.CreateSosRequest;
import sos.dto.request.SellerReplyRequest;
import sos.dto.response.SosResponse;
import sos.service.SosService;

/**
 * REST controller exposing the SOS request workflow endpoints.
 */
@RestController
public class SosController {
  private final Access access;

  private final SosService sosService;

  public SosController(Access access, SosService sosService) {
    this.access = access;
    this.sosService = sosService;
  }

  @PostMapping("/sos")
  public SosResponse createSos(@RequestBody CreateSosRequest request) {
    if (request.text() == null || request.text().isBlank()) {
      throw new IllegalStateException("Enter a part");
    }
    return sosService.createRequest(request.text(), access.identity("buyer", request.buyer()));
  }

  @GetMapping("/sos/{id}")
  public SosResponse getSosStatus(@PathVariable("id") int id) {
    access.canRead(id);
    return access.visible(sosService.getStatus(id));
  }

  @PostMapping("/sos/{id}/reply")
  public SosResponse replyToSos(
      @PathVariable("id") int id, @RequestBody SellerReplyRequest request) {
    access.identity("supplier", request.seller());
    access.canRead(id);
    return access.visible(sosService.replyToRequest(id, request.seller(), request.yes(), request.price()));
  }

  @PostMapping("/sos/{id}/accept/{seller}")
  public SosResponse acceptOffer(
      @PathVariable("id") int id, @PathVariable("seller") int seller) {
    access.owner(id);
    return sosService.acceptOffer(id, seller);
  }
}
