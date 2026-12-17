package sos.whatsapp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import sos.whatsapp.config.WhatsAppProperties;
import sos.whatsapp.model.WhatsAppNotificationRecord;
import sos.whatsapp.model.WhatsAppNotificationStatus;
import sos.whatsapp.repository.memory.InMemoryWhatsAppNotificationRepository;
import sos.whatsapp.service.PhoneNumberNormalizer;
import sos.whatsapp.service.WhatsAppClient;
import sos.whatsapp.service.WhatsAppNotificationService;
import sos.whatsapp.service.WhatsAppSendResult;

class WhatsAppNotificationServiceTest {

  @Test
  void skipsWhenWhatsAppIsDisabled() {
    WhatsAppProperties props = new WhatsAppProperties();
    props.setEnabled(false);

    RecordingClient client = new RecordingClient();
    WhatsAppNotificationService service =
        new WhatsAppNotificationService(
            props, client, new InMemoryWhatsAppNotificationRepository());

    WhatsAppSendResult result =
        service.sendSellerSosNotification(1, "PS-TEST", 2, 1, "+91 9876543210", "6205-2RS");
    assertTrue(result.skipped());
    assertFalse(result.sent());
    assertTrue(client.sentPayloads.isEmpty());
  }

  @Test
  void skipsSafelyWhenOutboundCredentialsAreMissing() {
    WhatsAppProperties props = new WhatsAppProperties();
    props.setEnabled(true);
    assertFalse(props.hasOutboundCredentials());
    assertTrue(props.missingOutboundFields().contains("WHATSAPP_ACCESS_TOKEN"));
    assertTrue(props.missingOutboundFields().contains("WHATSAPP_PHONE_NUMBER_ID"));

    RecordingClient client = new RecordingClient();
    WhatsAppNotificationService service =
        new WhatsAppNotificationService(
            props, client, new InMemoryWhatsAppNotificationRepository());

    WhatsAppSendResult result =
        service.sendSellerSosNotification(1, "PS-TEST", 2, 1, "+91 9876543210", "6205-2RS");
    assertTrue(result.skipped());
    assertFalse(result.sent());
    assertTrue(client.sentPayloads.isEmpty());
  }

  @Test
  void validatesAndNormalizesPhoneNumbers() {
    assertEquals("919876543210", PhoneNumberNormalizer.normalize("+91 98765-43210"));
    assertEquals("14155552671", PhoneNumberNormalizer.normalize("001 (415) 555-2671"));

    assertThrows(IllegalArgumentException.class, () -> PhoneNumberNormalizer.normalize(null));
    assertThrows(IllegalArgumentException.class, () -> PhoneNumberNormalizer.normalize("  "));
    assertThrows(IllegalArgumentException.class, () -> PhoneNumberNormalizer.normalize("12345"));
    assertThrows(IllegalArgumentException.class, () -> PhoneNumberNormalizer.normalize("+91-abc-1234"));
  }

  @Test
  void sendsTemplateMessageOncePerSosSellerWaveAndPersistsWamid() {
    WhatsAppProperties props = new WhatsAppProperties();
    props.setEnabled(true);
    props.setAccessToken("test-token");
    props.setPhoneNumberId("123456789");
    props.setNotificationTemplate("sos_part_request");
    props.setTemplateLanguage("en_US");

    RecordingClient client = new RecordingClient();
    InMemoryWhatsAppNotificationRepository repo = new InMemoryWhatsAppNotificationRepository();
    WhatsAppNotificationService service = new WhatsAppNotificationService(props, client, repo);

    WhatsAppSendResult first =
        service.sendSellerSosNotification(42, "PS-K7M2", 1, 1, "+91 98765 43210", "SKF 6205-2RS");
    assertTrue(first.sent());
    assertEquals("wamid.mock.1", first.messageId());
    assertEquals(1, client.sentPayloads.size());
    assertEquals("919876543210", client.sentPayloads.get(0).get("to"));
    assertEquals("template", client.sentPayloads.get(0).get("type"));

    WhatsAppNotificationRecord persisted =
        repo.findByOutboundMessageId("wamid.mock.1").orElseThrow();
    assertEquals(42, persisted.requestId());
    assertEquals(1, persisted.sellerId());
    assertEquals(WhatsAppNotificationStatus.SENT, persisted.status());

    WhatsAppSendResult duplicate =
        service.sendSellerSosNotification(42, "PS-K7M2", 1, 1, "+91 98765 43210", "SKF 6205-2RS");
    assertTrue(duplicate.duplicate());
    assertTrue(duplicate.skipped());
    assertEquals(1, client.sentPayloads.size());
  }

  private static class RecordingClient implements WhatsAppClient {
    final List<Map<String, Object>> sentPayloads = new ArrayList<>();

    @Override
    public WhatsAppSendResult sendTemplateMessage(Map<String, Object> payload) {
      sentPayloads.add(payload);
      return WhatsAppSendResult.sent("wamid.mock." + sentPayloads.size());
    }
  }
}
