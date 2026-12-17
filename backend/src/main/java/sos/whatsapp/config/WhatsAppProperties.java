package sos.whatsapp.config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Environment-driven Meta WhatsApp Cloud API settings.
 * Safe to load when disabled or partially configured so local dev and tests start normally.
 */
@ConfigurationProperties(prefix = "whatsapp")
public class WhatsAppProperties {

  private Duration requestWindow = Duration.ofHours(24);

  public void setRequestWindow(Duration window) {
    this.requestWindow = window;
  }

  public long cutoff(long nowMillis) {
    return nowMillis - requestWindow.toMillis();
  }

  public boolean canDispatch() {
    return enabled && hasOutboundCredentials() && hasWebhookSignatureConfig()
        && !requestWindow.isNegative() && !requestWindow.isZero();
  }

  private boolean enabled = false;
  private String accessToken = "";
  private String phoneNumberId = "";
  private String businessAccountId = "";
  private String verifyToken = "";
  private String appSecret = "";
  private String apiVersion = "v22.0";
  private String notificationTemplate = "sos_part_request";
  private String templateLanguage = "en_US";
  private String graphApiBaseUrl = "https://graph.facebook.com";
  private int connectTimeoutSeconds = 5;
  private int requestTimeoutSeconds = 10;

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  public String getAccessToken() {
    return accessToken;
  }

  public void setAccessToken(String accessToken) {
    this.accessToken = accessToken == null ? "" : accessToken.strip();
  }

  public String getPhoneNumberId() {
    return phoneNumberId;
  }

  public void setPhoneNumberId(String phoneNumberId) {
    this.phoneNumberId = phoneNumberId == null ? "" : phoneNumberId.strip();
  }

  public String getBusinessAccountId() {
    return businessAccountId;
  }

  public void setBusinessAccountId(String businessAccountId) {
    this.businessAccountId = businessAccountId == null ? "" : businessAccountId.strip();
  }

  public String getVerifyToken() {
    return verifyToken;
  }

  public void setVerifyToken(String verifyToken) {
    this.verifyToken = verifyToken == null ? "" : verifyToken.strip();
  }

  public String getAppSecret() {
    return appSecret;
  }

  public void setAppSecret(String appSecret) {
    this.appSecret = appSecret == null ? "" : appSecret.strip();
  }

  public String getApiVersion() {
    return apiVersion;
  }

  public void setApiVersion(String apiVersion) {
    this.apiVersion = apiVersion == null || apiVersion.isBlank() ? "v22.0" : apiVersion.strip();
  }

  public String getNotificationTemplate() {
    return notificationTemplate;
  }

  public void setNotificationTemplate(String notificationTemplate) {
    this.notificationTemplate =
        notificationTemplate == null || notificationTemplate.isBlank()
            ? "sos_part_request"
            : notificationTemplate.strip();
  }

  public String getTemplateLanguage() {
    return templateLanguage;
  }

  public void setTemplateLanguage(String templateLanguage) {
    this.templateLanguage =
        templateLanguage == null || templateLanguage.isBlank()
            ? "en_US"
            : templateLanguage.strip();
  }

  public String getGraphApiBaseUrl() {
    return graphApiBaseUrl;
  }

  public void setGraphApiBaseUrl(String graphApiBaseUrl) {
    this.graphApiBaseUrl =
        graphApiBaseUrl == null || graphApiBaseUrl.isBlank()
            ? "https://graph.facebook.com"
            : graphApiBaseUrl.strip().replaceAll("/+$", "");
  }

  public int getConnectTimeoutSeconds() {
    return connectTimeoutSeconds;
  }

  public void setConnectTimeoutSeconds(int connectTimeoutSeconds) {
    this.connectTimeoutSeconds = Math.max(1, connectTimeoutSeconds);
  }

  public int getRequestTimeoutSeconds() {
    return requestTimeoutSeconds;
  }

  public void setRequestTimeoutSeconds(int requestTimeoutSeconds) {
    this.requestTimeoutSeconds = Math.max(1, requestTimeoutSeconds);
  }

  public List<String> missingOutboundFields() {
    List<String> missing = new ArrayList<>();
    if (accessToken.isBlank()) missing.add("WHATSAPP_ACCESS_TOKEN");
    if (phoneNumberId.isBlank()) missing.add("WHATSAPP_PHONE_NUMBER_ID");
    if (notificationTemplate.isBlank()) missing.add("WHATSAPP_NOTIFICATION_TEMPLATE");
    if (templateLanguage.isBlank()) missing.add("WHATSAPP_TEMPLATE_LANGUAGE");
    return List.copyOf(missing);
  }

  public boolean hasOutboundCredentials() {
    return missingOutboundFields().isEmpty();
  }

  public boolean hasWebhookVerifyConfig() {
    return !verifyToken.isBlank();
  }

  public boolean hasWebhookSignatureConfig() {
    return !appSecret.isBlank();
  }
}
