package sos;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.*;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = "TECHNICIAN_INVITE=invitation-for-test-only-123")
@AutoConfigureMockMvc
@ActiveProfiles("memory")
class AccountAccessTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  static final String PASSWORD = "unique sample password";

  ResultActions call(MockHttpSession session, MockHttpServletRequestBuilder request, Object body)
      throws Exception {
    if (session != null) request.session(session);
    return mvc.perform(request.header("X-PartSaathi","1").contentType("application/json")
        .content(json.writeValueAsBytes(body)));
  }

  JsonNode ok(ResultActions result) throws Exception {
    return json.readTree(result.andExpect(status().is2xxSuccessful())
        .andReturn().getResponse().getContentAsByteArray());
  }

  MockHttpSession register(String name, String role) throws Exception {
    return (MockHttpSession) call(null, post(role.equals("technician")
        ? "/auth/technician-invitations/redeem" : "/auth/register"), Map.of("username", name,
        "password", PASSWORD, "role", role, "invitation", "invitation-for-test-only-123"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.passwordHash").doesNotExist())
        .andReturn().getRequest().getSession();
  }

  @Test void oneAccountTwoWorkspacesAndNoPublicTechnicianElevation() throws Exception {
    var credentials = Map.of("username", "dualshop", "password", PASSWORD);
    var result = call(null, post("/auth/register"), credentials)
        .andExpect(status().isOk()).andExpect(jsonPath("$.workspaces[0]").value("buyer"))
        .andExpect(jsonPath("$.workspaces[1]").value("supplier")).andReturn();
    var session = (MockHttpSession) result.getRequest().getSession();
    int id = ok(call(session, get("/auth/me"), null)).get("sellerId").asInt();
    call(session, get("/inventory/seller/" + id).header("X-Workspace", "supplier"), null)
        .andExpect(status().isOk());
    call(session, get("/sos/history").header("X-Workspace", "buyer"), null).andExpect(status().isOk());
    call(session, get("/inventory/seller/1").header("X-Workspace", "supplier"), null)
        .andExpect(status().isForbidden());
    call(session, get("/auth/me").header("X-Workspace", "technician"), null)
        .andExpect(status().isForbidden());
    call(null, post("/auth/register"), Map.of("username","rejecttech","password",PASSWORD,
        "role","technician","invitation","invitation-for-test-only-123")).andExpect(status().isForbidden());
    call(null, post("/auth/technician-invitations/redeem"), credentials).andExpect(status().isForbidden());
    var tech = register("invitedtech","technician");
    call(tech, get("/sos/history").header("X-Workspace", "buyer"), null).andExpect(status().isForbidden());
    call(tech, get("/sos/inbox").header("X-Workspace", "supplier"), null).andExpect(status().isForbidden());
    call(session, post("/auth/login"), credentials).andExpect(status().isOk());
    assertTrue(session.isInvalid());
  }

  @Test void contactsAreNormalizedUniqueAndPrivate() throws Exception {
    var input = Map.of("username", "northshop", "password", PASSWORD,
        "email", " North.Shop+Sales@EXAMPLE.COM ", "mobile", "+91 98765-43210");
    var registration = call(null, post("/auth/register").with(remote("10.0.0.5")), input)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").doesNotExist()).andExpect(jsonPath("$.mobile").doesNotExist())
        .andExpect(jsonPath("$.passwordHash").doesNotExist()).andExpect(jsonPath("$.password").doesNotExist());
    var session = (MockHttpSession) registration.andReturn().getRequest().getSession();
    for (var field : java.util.List.of(Map.of("email", "north.shop+sales@example.com"),
        Map.of("mobile", "+919876543210"))) {
      var duplicate = new java.util.HashMap<>(field);
      duplicate.put("username", "another");
      duplicate.put("password", PASSWORD);
      call(null, post("/auth/register").with(remote("10.0.0.5")), duplicate)
          .andExpect(status().isConflict());
    }
    var me = ok(call(session, get("/auth/me").header("X-Workspace","supplier"), null));
    assertEquals("supplier", me.get("role").asText());
    assertEquals(4, me.size()); // username, persisted seller identity, role and workspaces only
    call(null, post("/auth/login").with(remote("10.0.0.5")),
        Map.of("username","northshop", "password",PASSWORD))
        .andExpect(status().isOk()).andExpect(jsonPath("$.workspaces.length()").value(2));
  }

  private static org.springframework.test.web.servlet.request.RequestPostProcessor remote(String ip) {
    return req -> { req.setRemoteAddr(ip); return req; };
  }

  @Test void invalidContactsDoNotCreateAnAccount() throws Exception {
    for (String email : java.util.List.of("missing-domain", "a..b@example.org", "x@-bad.net", "a@local")) {
      call(null, post("/auth/register").with(remote("10.0.0.6")),
          Map.of("username","retry", "password",PASSWORD, "email",email))
          .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(
              org.hamcrest.Matchers.containsString("email")));
    }
    for (String mobile : java.util.List.of("9876543210", "+0123456789", "+91 abc", "+123", "+1234567890123456")) {
      call(null, post("/auth/register").with(remote("10.0.0.6")),
          Map.of("username","retry", "password",PASSWORD, "mobile",mobile))
          .andExpect(status().isBadRequest());
    }
    call(null, post("/auth/register").with(remote("10.0.0.6")),
        Map.of("username","retry", "password",PASSWORD, "mobile"," ", "email",""))
        .andExpect(status().isOk());
  }

  @Test void sessionLifecycle() throws Exception {
    mvc.perform(get("/inventory/search?partNumber=6205")).andExpect(status().isUnauthorized());
    mvc.perform(post("/auth/login")).andExpect(status().isForbidden());
    call(null, post("/auth/register"), Map.of("username","fake","role","technician",
        "password",PASSWORD)).andExpect(status().isForbidden());
    var account = register("Alice","buyer");
    call(null, post("/auth/register"), Map.of("username","alice","role","supplier",
        "password",PASSWORD)).andExpect(status().isConflict());
    call(account, post("/auth/logout"), Map.of()).andExpect(status().isOk());
    assertTrue(account.isInvalid());
    call(null, post("/auth/login"), Map.of("username","alice","password","bad"))
        .andExpect(status().isUnauthorized());
    call(null, post("/auth/login"), Map.of("username","ALICE","password",PASSWORD,"role","supplier"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("buyer"));
  }

  @Test void inventoryAndQuoteIsolation() throws Exception {
    var supplier = register("dealer","supplier");
    var other = register("other","supplier");
    var buyer = register("works","buyer");
    int seller = ok(call(supplier,get("/auth/me"),null)).get("sellerId").asInt();
    assertTrue(seller > 5);
    var item = ok(call(supplier,post("/inventory"),
        Map.of("sellerId",seller,"partNumber","X-900","quantity",3,
            "description","Pilot bearing","price",99)));
    int id = item.get("id").asInt();
    call(other, get("/inventory/"+id),null).andExpect(status().isForbidden());
    call(other, patch("/inventory/"+id),Map.of("quantity",0)).andExpect(status().isForbidden());
    call(other, delete("/inventory/"+id),null).andExpect(status().isForbidden());
    call(buyer, get("/inventory/seller/"+seller),null).andExpect(status().isForbidden());
    call(buyer,post("/sos"), Map.of("text","X-900","buyer",3)).andExpect(status().isForbidden());
    int sos = ok(call(buyer,post("/sos"),Map.of("text","X-900"))).get("id").asInt();
    var quote = Map.of("seller",seller,"yes",true,"price",120);
    call(other,post("/sos/"+sos+"/reply"),quote).andExpect(status().isForbidden());
    call(supplier,post("/sos/"+sos+"/reply"),quote).andExpect(status().isOk())
        .andExpect(jsonPath("$.offers.length()").value(1))
        .andExpect(jsonPath("$.offers[0].reservedPart").doesNotExist());
    call(supplier,post("/sos/"+sos+"/accept/"+seller),null).andExpect(status().isForbidden());
    String delivery = "/api/deliveries/order/" + sos;
    call(buyer,get(delivery),null).andExpect(status().isNoContent());
    var summary = ok(call(buyer,post("/sos/"+sos+"/accept/"+seller),null));
    var winner = summary.get("offers").findValues("reservedPart");
    assertEquals(1, winner.size());
    assertEquals("X-900", winner.getFirst().get("number").asText());
    assertEquals("Pilot bearing", winner.getFirst().get("description").asText());
    assertEquals(120, summary.get("offers").findValue("price").asInt());
    call(other, get("/sos/"+sos).header("X-Workspace","buyer"), null).andExpect(status().isForbidden());
    assertEquals(winner, ok(call(buyer,get("/sos/"+sos),null)).get("offers").findValues("reservedPart"));
    call(buyer,get(delivery),null).andExpect(status().isOk()).andExpect(jsonPath("$.simulated").value(true));
    call(supplier,get(delivery),null).andExpect(status().isOk());
    call(other,get(delivery),null).andExpect(status().isForbidden());
    call(other,get(delivery).header("X-Workspace","buyer"),null).andExpect(status().isForbidden());
    call(null,get(delivery),null).andExpect(status().isUnauthorized());
    call(supplier,patch(delivery),Map.of("status","DELIVERED")).andExpect(status().isMethodNotAllowed());
    call(buyer,post("/sos/"+sos+"/accept/"+seller),null).andExpect(status().isConflict());
    call(supplier,get("/inventory/"+id),null).andExpect(jsonPath("$.quantity").value(2));
  }

  @Test void scopeAndRevocation() throws Exception {
    var buyer = register("mill","buyer");
    var other = register("press","buyer");
    var tech = register("repair","technician");
    int id = ok(call(buyer,post("/sos"),Map.of("text","6205-2RS"))).get("id").asInt();
    String root = "/sos/"+id;
    String review = root+"/alternatives";
    String assign = root+"/technician";
    call(other,get(root),null).andExpect(status().isForbidden());
    call(tech,get(review),null).andExpect(status().isForbidden());
    call(tech,put(assign),Map.of("username","repair")).andExpect(status().isForbidden());
    ok(call(buyer,put(assign),Map.of("username","repair")));
    int match = ok(call(tech,get(review),null)).get("matches").get(0).get("matchId").asInt();
    String path = root+"/matches/"+match+"/decision";
    var decision = Map.of("decision","APPROVE");
    call(buyer,post(path),decision).andExpect(status().isForbidden());
    ok(call(tech,post(path),decision));
    ok(call(buyer,put(assign),Map.of("username","")));
    call(tech,get(review),null).andExpect(status().isForbidden());
    call(tech,post(path),decision).andExpect(status().isForbidden());
  }
}
