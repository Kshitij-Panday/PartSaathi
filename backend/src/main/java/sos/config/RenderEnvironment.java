package sos.config;

import java.net.URI;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/** Check the deployment settings before Spring instantiates the data source. */
@Configuration(proxyBeanMethods = false)
@Profile("render")
public final class RenderEnvironment {
  @Bean
  static BeanFactoryPostProcessor verifyRenderSettings(Environment environment) {
    return beanFactory -> validate(environment);
  }

  static void validate(Environment env) {
    String origin = required(env, "FRONTEND_URL");
    URI uri;
    try {
      uri = URI.create(origin);
    } catch (IllegalArgumentException invalid) {
      throw new IllegalArgumentException("Invalid FRONTEND_URL");
    }
    if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
        || !origin.equals("https://" + uri.getRawAuthority())) {
      throw new IllegalArgumentException("FRONTEND_URL must be a single HTTPS origin without a trailing slash");
    }

    // pgJDBC URL options override Hikari's TLS settings. Keep credentials and options out of the URL.
    if (!required(env, "SPRING_DATASOURCE_URL").matches("jdbc:postgresql://[a-zA-Z0-9.-]+:5432/[a-zA-Z0-9_-]+")) {
      throw new IllegalArgumentException("Expected SPRING_DATASOURCE_URL=jdbc:postgresql://host:5432/database");
    }
    required(env, "SPRING_DATASOURCE_USERNAME");
    required(env, "SPRING_DATASOURCE_PASSWORD");
    if (!"validate".equals(env.getProperty("spring.jpa.hibernate.ddl-auto"))
        || !"never".equals(env.getProperty("spring.sql.init.mode"))
        || !"false".equals(env.getProperty("partsaathi.initialize-tables"))) {
      throw new IllegalStateException("Render requires a pre-initialized schema with validation only");
    }
  }

  private static String required(Environment env, String key) {
    String value = env.getProperty(key);
    if (value == null || value.isBlank()) throw new IllegalArgumentException("Set " + key + " on Render");
    return value;
  }
}
