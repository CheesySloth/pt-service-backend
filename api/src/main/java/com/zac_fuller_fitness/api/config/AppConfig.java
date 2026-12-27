package com.zac_fuller_fitness.api.config;

import java.util.Map;

/**
 * All configuration comes from environment variables (PT-E01-S04, S32, ADR-0004). Dev, stable and
 * hosted (E1) differ only by values; no code branches on the environment name. Loading fails fast
 * and reports every problem at once. Secrets are wrapped in {@link Secret} so they never appear in
 * logs. The full variable list is in docs/configuration.md.
 */
public record AppConfig(
    String appEnv,
    Http http,
    Postgres postgres,
    Couchbase couchbase,
    S3 s3,
    Stripe stripe,
    Google google,
    Smtp smtp,
    Security security,
    boolean isSeedAllowed) {

  public record Http(
      int port,
      String baseUrl,
      String frontendBaseUrl,
      String corsAllowedOrigins,
      String defaultTenantSlug,
      boolean isSwaggerUiEnabled) {}

  public record Postgres(String host, int port, String database, String user, Secret password) {}

  public record Couchbase(String connectionString, String bucket, String user, Secret password) {}

  public record S3(
      String endpoint, String region, String bucket, String accessKey, Secret secretKey) {}

  public record Stripe(Secret secretKey, Secret webhookSecret) {}

  public record Google(String clientId, Secret clientSecret, String redirectUri) {}

  public record Smtp(String host, int port, String user, Secret password, String fromAddress) {}

  /** Keys for tokens and field-level encryption (PT-E01-S16). Never committed or logged. */
  public record Security(Secret jwtSigningKey, Secret fieldEncryptionKey, Secret blindIndexKey) {}

  public static AppConfig fromEnv() {
    return load(System.getenv());
  }

  public static AppConfig load(Map<String, String> env) {
    EnvReader r = new EnvReader(env);
    AppConfig config =
        new AppConfig(
            r.oneOf("APP_ENV", "dev", "stable", "e1"),
            new Http(
                r.port("HTTP_PORT"),
                r.url("BASE_URL"),
                r.url("FRONTEND_BASE_URL"),
                r.string("CORS_ALLOWED_ORIGINS"),
                r.slug("DEFAULT_TENANT_SLUG"),
                r.isTrue("SWAGGER_UI_ENABLED")),
            new Postgres(
                r.string("POSTGRES_HOST"),
                r.port("POSTGRES_PORT"),
                r.string("POSTGRES_DB"),
                r.string("POSTGRES_USER"),
                r.secret("POSTGRES_PASSWORD")),
            new Couchbase(
                r.string("COUCHBASE_CONNECTION_STRING"),
                r.string("COUCHBASE_BUCKET"),
                r.string("COUCHBASE_USER"),
                r.secret("COUCHBASE_PASSWORD")),
            new S3(
                r.url("S3_ENDPOINT"),
                r.string("S3_REGION"),
                r.string("S3_BUCKET"),
                r.string("S3_ACCESS_KEY"),
                r.secret("S3_SECRET_KEY")),
            new Stripe(r.secret("STRIPE_SECRET_KEY"), r.secret("STRIPE_WEBHOOK_SECRET")),
            new Google(
                r.string("GOOGLE_CLIENT_ID"),
                r.secret("GOOGLE_CLIENT_SECRET"),
                r.url("GOOGLE_REDIRECT_URI")),
            new Smtp(
                r.string("SMTP_HOST"),
                r.port("SMTP_PORT"),
                r.string("SMTP_USER"),
                r.secret("SMTP_PASSWORD"),
                r.string("EMAIL_FROM")),
            new Security(
                r.key("JWT_SIGNING_KEY", 32),
                r.key("FIELD_ENCRYPTION_KEY", 32),
                r.key("BLIND_INDEX_KEY", 32)),
            r.isTrue("SEED_ALLOWED"));
    r.throwIfInvalid();
    return config;
  }

  /** Safe to log: no secrets. */
  @Override
  public String toString() {
    return "AppConfig[appEnv="
        + appEnv
        + ", port="
        + http.port()
        + ", postgres="
        + postgres.host()
        + ":"
        + postgres.port()
        + "/"
        + postgres.database()
        + ", couchbase="
        + couchbase.connectionString()
        + "/"
        + couchbase.bucket()
        + ", defaultTenant="
        + http.defaultTenantSlug()
        + "]";
  }
}
