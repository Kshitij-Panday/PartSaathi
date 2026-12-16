package sos.whatsapp;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import sos.whatsapp.webhook.WhatsAppSignatureVerifier;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("memory")
@TestPropertySource(
    properties = {
      "whatsapp.enabled=true",
      "whatsapp.verify-token=test-verify-token",
      "whatsapp.app-secret=test-app-secret"
    })
class WhatsAppWebhookControllerTest {

  private static final String APP_SECRET = "test-app-secret";

  @Autowired
  private MockMvc mockMvc;

  @Test
  void getWebhookVerificationSucceedsWithValidToken() throws Exception {
    mockMvc
        .perform(
            get("/webhooks/whatsapp")
                .param("hub.mode", "subscribe")
                .param("hub.verify_token", "test-verify-token")
                .param("hub.challenge", "challenge-12345"))
        .andExpect(status().isOk())
        .andExpect(content().string("challenge-12345"));
  }

  @Test
  void getWebhookVerificationFailsWithInvalidToken() throws Exception {
    mockMvc
        .perform(
            get("/webhooks/whatsapp")
                .param("hub.mode", "subscribe")
                .param("hub.verify_token", "wrong-token")
                .param("hub.challenge", "challenge-12345"))
        .andExpect(status().isForbidden());
  }

  @Test
  void postWebhookAcceptsValidSignatureAndSeparatesMessagesAndStatuses() throws Exception {
    String payload =
        """
        {
          "object": "whatsapp_business_account",
          "entry": [
            {
              "id": "123",
              "changes": [
                {
                  "field": "messages",
                  "value": {
                    "messages": [
                      {
                        "id": "wamid.in.1",
                        "from": "919876543210",
                        "type": "text",
                        "text": { "body": "YES 450" }
                      }
                    ],
                    "statuses": [
                      {
                        "id": "wamid.out.1",
                        "status": "delivered"
                      }
                    ]
                  }
                }
              ]
            }
          ]
        }
        """;
    byte[] raw = payload.getBytes(StandardCharsets.UTF_8);
    String signature = WhatsAppSignatureVerifier.signForTest(raw, APP_SECRET);

    mockMvc
        .perform(
            post("/webhooks/whatsapp")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Hub-Signature-256", signature)
                .content(raw))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("received"))
        .andExpect(jsonPath("$.messages").value(1))
        .andExpect(jsonPath("$.statuses").value(1));
  }

  @Test
  void postWebhookRejectsInvalidOrMissingSignature() throws Exception {
    byte[] raw = "{\"entry\":[]}".getBytes(StandardCharsets.UTF_8);

    mockMvc
        .perform(
            post("/webhooks/whatsapp")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Hub-Signature-256", "sha256=0000000000000000000000000000000000000000000000000000000000000000")
                .content(raw))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(post("/webhooks/whatsapp").contentType(MediaType.APPLICATION_JSON).content(raw))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void postWebhookRejectsMalformedPayloadEvenWithValidSignature() throws Exception {
    byte[] malformed = "{not-valid-json".getBytes(StandardCharsets.UTF_8);
    String signature = WhatsAppSignatureVerifier.signForTest(malformed, APP_SECRET);

    mockMvc
        .perform(
            post("/webhooks/whatsapp")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Hub-Signature-256", signature)
                .content(malformed))
        .andExpect(status().isBadRequest());
  }
}
