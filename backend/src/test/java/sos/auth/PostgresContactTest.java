package sos.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Real commits on a disposable database to verify uniqueness violations also roll back seller creation. */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "RUN_DISPOSABLE_CONTACT_TESTS", matches = "true")
class PostgresContactTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate db;

  private ResultActions register(String name, String email, String mobile) throws Exception {
    return mvc.perform(post("/auth/register").header("X-PartSaathi", "1").contentType("application/json")
        .content(json.writeValueAsBytes(Map.of("username", name, "password", UUID.randomUUID().toString(),
            "email", email, "mobile", mobile))));
  }

  @Test void normalizedContactsAndNoOrphanSellerAfterConflict() throws Exception {
    String name = "shop" + UUID.randomUUID().toString().substring(0, 8);
    String email = name + "@example.org";
    String phone = "+91" + java.util.concurrent.ThreadLocalRandom.current().nextLong(7000000000L, 9999999999L);
    register(name, " " + name + "@EXAMPLE.ORG ", "+91 " + phone.substring(3))
        .andExpect(status().isOk()).andExpect(jsonPath("$.email").doesNotExist())
        .andExpect(jsonPath("$.mobile").doesNotExist());
    assertEquals(1, db.queryForObject("""
        select count(*) from auth_accounts a join sellers s on s.id=a.seller_id
        where a.username=? and a.email=? and a.mobile=?
        """, Integer.class, name, email, phone));
    String other = name + "x";
    register(other, email, "").andExpect(status().isConflict());
    register(other, "", phone).andExpect(status().isConflict());
    assertEquals(0, db.queryForObject("select count(*) from sellers where name=?", Integer.class, "Member " + other));
    register(other, "", "").andExpect(status().isOk());
    register(name + "y", "", "").andExpect(status().isOk());
  }
}
