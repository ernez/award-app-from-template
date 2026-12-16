package pl.piomin.services.myaward.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Shared infrastructure of every integration test: the real database of production (PostgreSQL 18, H2 is not used)
 * and the properties that point the resource server at {@link TestJwtIssuer}. Declared as a bean rather than as a
 * per-class {@code @DynamicPropertySource}, so that test classes with the same imports share one cached context.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresContainerConfig {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:18");
    }

    @Bean
    DynamicPropertyRegistrar tokenIssuerProperties() {
        return TestJwtIssuer::register;
    }
}
