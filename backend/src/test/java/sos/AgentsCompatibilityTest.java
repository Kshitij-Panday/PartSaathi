package sos;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("memory")
class AgentsCompatibilityTest {

  @Autowired
  private MockMvc mockMvc;

  @Test
  void postSosPreservesExistingContractAndExtractsPart() throws Exception {
    mockMvc
        .perform(
            post("/sos")
                .sessionAttr("account", new sos.auth.Sessions.User("buyer", "buyer", 3))
                .header("X-PartSaathi", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\":\"need bearing 6205-2RS urgently\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").isNumber())
        .andExpect(jsonPath("$.part").value("6205-2RS"))
        .andExpect(jsonPath("$.accepted").isEmpty())
        .andExpect(jsonPath("$.fee_percent").value(8))
        .andExpect(jsonPath("$.offers").isArray())
        .andExpect(jsonPath("$.offers.length()").value(3));
  }
}
