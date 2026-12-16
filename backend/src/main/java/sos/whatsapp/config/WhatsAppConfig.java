package sos.whatsapp.config;

import java.net.http.HttpClient;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers WhatsApp Cloud API properties and a bounded-timeout HTTP client.
 */
@Configuration
@EnableConfigurationProperties(WhatsAppProperties.class)
public class WhatsAppConfig {

  private static final Logger log = LoggerFactory.getLogger(WhatsAppConfig.class);

  public WhatsAppConfig(WhatsAppProperties properties) {
    if (!properties.isEnabled()) {
      log.info("WhatsApp Cloud API integration is disabled (WHATSAPP_ENABLED=false).");
      return;
    }
    if (!properties.hasOutboundCredentials()) {
      log.warn(
          "WhatsApp is enabled but missing outbound config: {}. Outbound sends will be skipped.",
          String.join(", ", properties.missingOutboundFields()));
    } else {
      log.info(
          "WhatsApp Cloud API enabled (apiVersion={}, template={}, lang={}).",
          properties.getApiVersion(),
          properties.getNotificationTemplate(),
          properties.getTemplateLanguage());
    }
  }

  @Bean
  public HttpClient whatsAppHttpClient(WhatsAppProperties properties) {
    return HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(properties.getConnectTimeoutSeconds()))
        .build();
  }
}
