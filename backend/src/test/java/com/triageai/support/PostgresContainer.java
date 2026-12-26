package com.triageai.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** The PostgreSQL container shared by the whole suite, on the same image as production. */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresContainer {

  private static final PostgreSQLContainer CONTAINER =
      new PostgreSQLContainer(
          DockerImageName.parse("pgvector/pgvector:1.0.0-pg18")
              .asCompatibleSubstituteFor("postgres"));

  static {
    CONTAINER.start();
  }

  /** Spring must not stop it: other cached contexts keep using it. */
  @Bean(destroyMethod = "")
  @ServiceConnection
  PostgreSQLContainer postgres() {
    return CONTAINER;
  }

  /**
   * Creates an empty database in the same container, for tests about the first ADMIN or the last
   * one, which cannot share accounts with other tests.
   *
   * @return its JDBC URL; user and password are those of {@link #username()} and {@link
   *     #password()}
   */
  public static String createEmptyDatabase() {
    String name = "test_" + UUID.randomUUID().toString().replace("-", "");
    try (Connection connection =
            DriverManager.getConnection(CONTAINER.getJdbcUrl(), username(), password());
        Statement statement = connection.createStatement()) {
      statement.execute("create database " + name);
    } catch (SQLException e) {
      throw new IllegalStateException(e);
    }
    return CONTAINER.getJdbcUrl().replace("/" + CONTAINER.getDatabaseName(), "/" + name);
  }

  public static String username() {
    return CONTAINER.getUsername();
  }

  public static String password() {
    return CONTAINER.getPassword();
  }
}
