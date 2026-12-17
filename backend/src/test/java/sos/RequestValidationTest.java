package sos;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("memory")
class RequestValidationTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;

  private ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
    return mvc.perform(request.contentType("application/json").content(json.writeValueAsBytes(body)));
  }

  private JsonNode ok(ResultActions result) throws Exception {
    return json.readTree(result.andExpect(status().is2xxSuccessful())
        .andReturn().getResponse().getContentAsByteArray());
  }

  private void invalid(ResultActions result) throws Exception {
    result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").isNotEmpty());
  }

  @Test
  void invalidRepliesDoNotReplaceThePreviousQuote() throws Exception {
    int id = ok(send(post("/sos"), Map.of("text", "6205-2RS"))).get("id").asInt();
    String url = "/sos/" + id + "/reply";
    ok(send(post(url), Map.of("seller", 1, "yes", true, "price", 450)));
    for (Object price : List.of(-1, 0, "NaN", "Infinity")) {
      invalid(send(post(url), Map.of("seller", 1, "yes", true, "price", price)));
    }
    invalid(send(post(url), Map.of("seller", 1, "yes", true)));
    invalid(send(post(url), Map.of("seller", 1, "price", 0)));
    invalid(send(post(url), Map.of("seller", 1, "yes", false, "price", 5)));
    mvc.perform(get("/sos/{id}", id)).andExpect(jsonPath("$.offers[0].reply.price").value(450));
    send(post(url), Map.of("seller", 1, "yes", false))
        .andExpect(status().isOk()).andExpect(jsonPath("$.offers[0].reply.yes").value(false));
  }

  @Test
  void limitsApplyToStoredPartsAndNotes() throws Exception {
    ok(send(post("/sos"), Map.of("text", "x".repeat(120))));
    invalid(send(post("/sos"), Map.of("text", "x".repeat(121))));
    int id = ok(send(post("/sos"), Map.of("text", "x".repeat(125) + " 6205-2RS"))).get("id").asInt();
    var alternatives = ok(mvc.perform(get("/sos/{id}/alternatives", id)));
    int match = alternatives.get("matches").get(0).get("matchId").asInt();
    String url = "/sos/" + id + "/matches/" + match + "/decision";
    invalid(send(post(url), Map.of("decision", "APPROVE", "notes", "x".repeat(501))));
    mvc.perform(get("/sos/{id}/alternatives", id))
        .andExpect(jsonPath("$.matches[0].technicianDecision").value("PENDING"));
    ok(send(post(url), Map.of("decision", "REJECT", "notes", "x".repeat(500))));
  }

  @Test
  void inventoryLimitsCountCodePointsAndCheckNormalizedValues() throws Exception {
    String part = "A".repeat(80);
    var item = ok(send(post("/inventory"), Map.of("sellerId", 1, "quantity", 3,
        "partNumber", part, "manufacturer", "🚀".repeat(120), "description", "x".repeat(500))));
    int id = item.get("id").asInt();
    for (String code : List.of("x".repeat(81), "ß".repeat(41))) {
      invalid(send(post("/inventory"), Map.of("sellerId", 1, "quantity", 1, "partNumber", code)));
      invalid(send(patch("/inventory/{id}", id), Map.of("partNumber", code)));
    }
    invalid(send(patch("/inventory/{id}", id), Map.of("manufacturer", "x".repeat(121))));
    invalid(send(patch("/inventory/{id}", id), Map.of("description", "x".repeat(501))));
    invalid(send(patch("/inventory/{id}", id), Map.of("price", "NaN")));
    mvc.perform(get("/inventory/{id}", id)).andExpect(jsonPath("$.partNumber").value(part));
  }
}
