package com.zac_fuller_fitness.api.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class AppConfigTest {

  /** Reads a KEY=value file the way a shell would load it, ignoring comments and blanks. */
  public static Map<String, String> readEnvFile(String name) throws IOException {
    Map<String, String> env = new HashMap<>();
    for (String line : Files.readAllLines(Path.of("..", "config", name))) {
      String t = line.trim();
      if (t.isEmpty() || t.startsWith("#")) {
        continue;
      }
      int i = t.indexOf('=');
      env.put(t.substring(0, i), t.substring(i + 1));
    }
    return env;
  }

  @ParameterizedTest
  @ValueSource(strings = {"dev.env.example", "stable.env.example"})
  void shippedLocalTemplatesAreValid(String file) throws IOException {
    AppConfig config = AppConfig.load(readEnvFile(file));
    assertEquals(file.startsWith("dev") ? "dev" : "stable", config.appEnv());
  }

  @Test
  void devAndStableNeverClashOnPortsOrDatabases() throws IOException {
    AppConfig dev = AppConfig.load(readEnvFile("dev.env.example"));
    AppConfig stable = AppConfig.load(readEnvFile("stable.env.example"));
    assertTrue(dev.http().port() != stable.http().port());
    assertTrue(!dev.postgres().database().equals(stable.postgres().database()));
    assertTrue(!dev.couchbase().bucket().equals(stable.couchbase().bucket()));
    assertTrue(!dev.security().jwtSigningKey().equals(stable.security().jwtSigningKey()));
  }

  @Test
  void hostedTemplateFailsUntilEveryPlaceholderIsFilledIn() throws IOException {
    IllegalStateException e =
        assertThrows(
            IllegalStateException.class, () -> AppConfig.load(readEnvFile("e1.env.example")));
    assertTrue(e.getMessage().contains("POSTGRES_HOST still has the template placeholder"));
    assertTrue(e.getMessage().contains("STRIPE_SECRET_KEY still has the template placeholder"));
  }

  @Test
  void hostedStyleValuesPointedAtLocalContainersWork() throws IOException {
    Map<String, String> env = readEnvFile("dev.env.example");
    env.put("APP_ENV", "e1");
    AppConfig config = AppConfig.load(env);
    assertEquals("e1", config.appEnv());
  }

  @Test
  void reportsEveryProblemAtOnce() throws IOException {
    Map<String, String> env = readEnvFile("dev.env.example");
    env.remove("POSTGRES_DB");
    env.put("HTTP_PORT", "abc");
    env.put("POSTGRES_PORT", "70000");
    env.put("APP_ENV", "prod");
    env.put("JWT_SIGNING_KEY", "short");
    env.put("BASE_URL", "not a url");

    String message =
        assertThrows(IllegalStateException.class, () -> AppConfig.load(env)).getMessage();

    assertTrue(message.contains("POSTGRES_DB is missing"));
    assertTrue(message.contains("HTTP_PORT must be a number"));
    assertTrue(message.contains("POSTGRES_PORT must be between 1 and 65535"));
    assertTrue(message.contains("APP_ENV must be one of dev, stable, e1"));
    assertTrue(message.contains("JWT_SIGNING_KEY must be at least 32 characters"));
    assertTrue(message.contains("BASE_URL"));
  }

  @Test
  void secretsNeverAppearInLogsOrToString() throws IOException {
    Map<String, String> env = readEnvFile("dev.env.example");
    AppConfig config = AppConfig.load(env);
    String all = config + " " + config.postgres() + " " + config.stripe() + " " + config.security();
    for (String name : new String[] {"POSTGRES_PASSWORD", "STRIPE_SECRET_KEY", "JWT_SIGNING_KEY"}) {
      assertFalse(all.contains(env.get(name)), name + " leaked");
    }
  }

  @Test
  void seedGuardAllowsLocalDevOnly() throws IOException {
    Map<String, String> env = readEnvFile("dev.env.example");
    SeedGuard.assertSafe(AppConfig.load(env)); // dev: allowed

    Map<String, String> stable = readEnvFile("stable.env.example");
    assertThrows(IllegalStateException.class, () -> SeedGuard.assertSafe(AppConfig.load(stable)));

    env.put("POSTGRES_HOST", "db.example.com");
    env.put("STRIPE_SECRET_KEY", "sk_live_abcdefghijklmnopqrstuvwxyz");
    String message =
        assertThrows(IllegalStateException.class, () -> SeedGuard.assertSafe(AppConfig.load(env)))
            .getMessage();
    assertTrue(message.contains("POSTGRES_HOST"));
    assertTrue(message.contains("live key"));
  }

  @Test
  void swaggerUiIsOnForLocalTiersAndOffForTheHostedTemplate() throws IOException {
    assertTrue(AppConfig.load(readEnvFile("dev.env.example")).http().isSwaggerUiEnabled());
    assertTrue(AppConfig.load(readEnvFile("stable.env.example")).http().isSwaggerUiEnabled());
    assertFalse(Boolean.parseBoolean(readEnvFile("e1.env.example").get("SWAGGER_UI_ENABLED")));
  }

  @Test
  void invalidDefaultTenantSlugIsRejected() throws IOException {
    Map<String, String> env = readEnvFile("dev.env.example");
    env.put("DEFAULT_TENANT_SLUG", "Not A Slug");
    IllegalStateException e = assertThrows(IllegalStateException.class, () -> AppConfig.load(env));
    assertTrue(e.getMessage().contains("DEFAULT_TENANT_SLUG must be lowercase"));
  }
}
