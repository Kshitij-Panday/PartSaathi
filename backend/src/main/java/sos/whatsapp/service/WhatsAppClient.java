package sos.whatsapp.service;

import java.util.Map;

/**
 * Transport boundary for sending payloads to Meta's WhatsApp Cloud API.
 */
public interface WhatsAppClient {

  WhatsAppSendResult sendTemplateMessage(Map<String, Object> payload);
}
