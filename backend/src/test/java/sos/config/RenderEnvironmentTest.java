package sos.config;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;

class RenderEnvironmentTest {
  private final MockEnvironment env = new MockEnvironment()
      .withProperty("FRONTEND_URL", "https://frontend.example.org")
      .withProperty("SPRING_DATASOURCE_URL", "jdbc:postgresql://db.example.org:5432/neondb")
      .withProperty("SPRING_DATASOURCE_USERNAME", "demo")
      .withProperty("SPRING_DATASOURCE_PASSWORD", UUID.randomUUID().toString())
      .withProperty("spring.jpa.hibernate.ddl-auto", "validate")
      .withProperty("spring.sql.init.mode", "never")
      .withProperty("partsaathi.initialize-tables", "false");

  @Test void rejectsUnsafeRenderConfigurationBeforeCreatingApplicationBeans() {
    env.setActiveProfiles("render");
    env.setProperty("SPRING_DATASOURCE_URL", env.getProperty("SPRING_DATASOURCE_URL") + "?sslmode=disable");
    try (var context = new AnnotationConfigApplicationContext()) {
      context.setEnvironment(env);
      context.register(RenderEnvironment.class);
      context.registerBean(Object.class, () -> fail("Application beans must not be initialized"));
      assertThrows(IllegalArgumentException.class, context::refresh);
    }
  }

  @Test void acceptsSeparateHttpsOriginAndPlainJdbcUrl() {
    assertDoesNotThrow(() -> RenderEnvironment.validate(env));
  }

  @Test void rejectsInsecureAmbiguousOrMissingOrigins() {
    for (String origin : new String[]{"", "*", "http://example.org", "https://a.example.org/",
        "https://user@example.org", "https://a.example.org,https://b.example.org"}) {
      env.setProperty("FRONTEND_URL", origin);
      assertThrows(IllegalArgumentException.class, () -> RenderEnvironment.validate(env));
    }
  }

  @Test void rejectsOverrideOfTlsOrBlankCredentials() {
    String url = env.getProperty("SPRING_DATASOURCE_URL");
    env.setProperty("SPRING_DATASOURCE_URL", url + "?sslmode=disable");
    assertThrows(IllegalArgumentException.class, () -> RenderEnvironment.validate(env));
    env.setProperty("SPRING_DATASOURCE_URL", url);
    env.setProperty("SPRING_DATASOURCE_PASSWORD", " ");
    assertThrows(IllegalArgumentException.class, () -> RenderEnvironment.validate(env));
  }

  @Test void disallowsSchemaWritesOnStartup() {
    env.setProperty("spring.jpa.hibernate.ddl-auto", "create-drop");
    assertThrows(IllegalStateException.class, () -> RenderEnvironment.validate(env));
  }
}
