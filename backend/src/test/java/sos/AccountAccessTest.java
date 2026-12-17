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
    return (MockHttpSession) call(null, post("/auth/register"), Map.of("username", name,
        "password", PASSWORD, "role", role, "invitation", "invitation-for-test-only-123"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.passwordHash").doesNotExist())
        .andReturn().getRequest().getSession();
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
        Map.of("sellerId",seller,"partNumber","X-900","quantity",3)));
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
        .andExpect(jsonPath("$.offers.length()").value(1));
    call(supplier,post("/sos/"+sos+"/accept/"+seller),null).andExpect(status().isForbidden());
    ok(call(buyer,post("/sos/"+sos+"/accept/"+seller),null));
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
