package sos.repository.jpa;

import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Enables Spring Data JPA repositories and entity scanning when the "memory" profile is not active.
 */
@Configuration
@Profile("!memory")
@EntityScan(basePackages = "sos.repository.jpa.entity")
@EnableJpaRepositories(basePackages = "sos.repository.jpa")
public class JpaConfig {}
