package sos.service.search;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import sos.auth.Sessions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("memory")
class PartSearchAccessTest {
  @Autowired private MockMvc mvc;
  private final Sessions.User buyer = new Sessions.User("test", "buyer", 3);

  @Test void sessionAndWriteHeaderRequired() throws Exception {
    mvc.perform(post("/inventory/search").header("X-PartSaathi", "1")).andExpect(status().isUnauthorized());
    mvc.perform(post("/inventory/search").sessionAttr("account", buyer)).andExpect(status().isForbidden());
    mvc.perform(post("/inventory/search").sessionAttr("account", buyer)
        .header("X-PartSaathi", "1").header("X-Account", "other")).andExpect(status().isUnauthorized());
  }

  @Test void searchDoesNotGrantAccessToSupplierInventory() throws Exception {
    mvc.perform(post("/inventory/search").sessionAttr("account", buyer)
        .header("X-PartSaathi", "1").contentType("application/json").content("{\"query\":\"6205-2RS\"}"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.results[0].classification").value("EXACT"))
        .andExpect(jsonPath("$.results[0].sellerId").doesNotExist())
        .andExpect(jsonPath("$.results[0].sellerName").value(org.hamcrest.Matchers.startsWith("Seller ")));
    mvc.perform(get("/inventory/seller/1").sessionAttr("account", buyer)).andExpect(status().isForbidden());
    mvc.perform(get("/inventory/seller/1").sessionAttr("account", new Sessions.User("seller", "supplier", 2)))
        .andExpect(status().isForbidden());
  }
}
