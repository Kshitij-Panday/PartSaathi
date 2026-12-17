package sos;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import sos.auth.Sessions.User;
import sos.model.*;
import sos.repository.OfferRepository;
import sos.repository.SosRequestRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("memory")
class RequestFeedTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper mapper;
  @Autowired SosRequestRepository requests;
  @Autowired OfferRepository offers;

  MockHttpSession actor(String role, int id) {
    var session = new MockHttpSession();
    session.setAttribute("account", new User("test" + id, role, id));
    return session;
  }

  JsonNode read(String path, MockHttpSession session) throws Exception {
    var result = mvc.perform(get("/sos/" + path).session(session))
        .andExpect(status().isOk()).andReturn();
    return mapper.readTree(result.getResponse().getContentAsByteArray());
  }

  @Test void roleAndOwnership() throws Exception {
    mvc.perform(get("/sos/inbox")).andExpect(status().isUnauthorized());
    mvc.perform(get("/sos/history").session(actor("supplier", 5))).andExpect(status().isForbidden());
    mvc.perform(get("/sos/inbox").session(actor("buyer", 3))).andExpect(status().isForbidden());
    mvc.perform(get("/sos/history").session(actor("technician", 0))).andExpect(status().isForbidden());
    requests.save(new SosRequest("PRIVATE", 52, System.currentTimeMillis(), List.of()));
    assertTrue(read("history?buyer=52", actor("buyer", 53)).get("items").isEmpty());
    assertTrue(read("inbox?seller=52", actor("supplier", 53)).get("items").isEmpty());
  }

  @Test void approvalAndWaveCutoffs() throws Exception {
    var queue = List.of(new Match(1,"exact",1), new Match(2,"exact",1),
        new Match(3,"exact",1), new Match(44,"exact",1));
    long now = System.currentTimeMillis();
    requests.save(new SosRequest("FUTURE", 40, now, queue));
    requests.save(new SosRequest("READY", 40, now - 31000, queue));
    requests.save(new SosRequest(null,"CLOSED",40,now - 31000,1,queue));
    for (String decision : List.of("PENDING","REJECT","APPROVE")) {
      var alt = new Match(null,44,null,"equivalent",1,"ALT",null,true,decision,null,null,false);
      requests.save(new SosRequest(decision,40,now,List.of(alt)));
    }
    var rows = read("inbox", actor("supplier",44)).get("items");
    assertEquals(2, rows.size());
    assertEquals("APPROVE", rows.get(0).get("part").asText());
    assertEquals("READY", rows.get(1).get("part").asText());
  }

  @Test void scopedPriceAndStatus() throws Exception {
    var request = requests.save(new SosRequest("VALVE", 62, System.currentTimeMillis(),
        List.of(new Match(61,"exact",1), new Match(63,"exact",1))));
    var supplier = actor("supplier",61);
    var buyer = actor("buyer",62);
    int id = request.getId();
    offers.save(new Offer(id,63,true,150));
    var waiting = read("inbox",supplier).at("/items/0");
    assertTrue(waiting.get("price").isNull());
    assertEquals("Needs reply",waiting.get("status").asText());
    offers.save(new Offer(id,61,false,0));
    assertEquals("Declined",read("inbox",supplier).at("/items/0/status").asText());
    offers.save(new Offer(id,61,true,240));
    assertEquals(240,read("inbox?status=Quoted",supplier).at("/items/0/price").asInt());
    assertEquals(150,read("history",buyer).at("/items/0/price").asInt());
    request.setAcceptedSellerId(61);
    requests.save(request);
    assertEquals(240,read("history?status=Accepted",buyer).at("/items/0/price").asInt());
    assertEquals("Closed",read("inbox",actor("supplier",63)).at("/items/0/status").asText());
  }

  @Test void rejectedSubstituteAndClosedUnansweredRequestsStayHidden() throws Exception {
    var rejected = new Match(null,81,null,"equivalent",1,"ALT",null,true,"REJECT",null,null,false);
    var original = requests.save(new SosRequest("VALVE",82,1,List.of(rejected)));
    offers.save(new Offer(original.getId(),81,true,55));
    assertTrue(read("history",actor("buyer",82)).at("/items/0/price").isNull());
    var closed = requests.save(new SosRequest(null,"VALVE",82,1,83,List.of(new Match(81,"exact",1))));
    var supplier = actor("supplier",81);
    assertTrue(read("inbox",supplier).get("items").isEmpty());
    mvc.perform(get("/sos/"+closed.getId()).session(supplier)).andExpect(status().isForbidden());
  }

  @Test void stablePaginationAndSearch() throws Exception {
    var buyer = actor("buyer",70);
    for (int i=0;i<14;i++) requests.save(new SosRequest("GEAR-"+i,70,1,List.of()));
    var first = read("history?q=gear",buyer);
    assertEquals(12,first.get("items").size());
    assertEquals("GEAR-13",first.at("/items/0/part").asText());
    requests.save(new SosRequest("GEAR-14",70,2,List.of()));
    var last = read("history?before="+first.get("next"),buyer);
    assertEquals(2,last.get("items").size());
    assertEquals("GEAR-1",last.at("/items/0/part").asText());
    assertTrue(last.get("next").isNull());
  }
}
