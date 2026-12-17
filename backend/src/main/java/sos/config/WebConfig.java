package sos.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Configures CORS origins for the React frontend.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

  private final String frontendUrl;

  public WebConfig(@Value("${FRONTEND_URL:http://localhost:5173}") String frontendUrl) {
    this.frontendUrl = frontendUrl;
  }

  @Override
  public void addCorsMappings(CorsRegistry registry) {
    registry
        .addMapping("/**")
        .allowedOrigins(frontendUrl)
        .allowCredentials(true)
        .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
  }
}
