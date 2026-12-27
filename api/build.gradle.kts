import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.api.tasks.testing.logging.TestLogEvent.*

plugins {
  java
  application
  alias(libs.plugins.shadow)
  alias(libs.plugins.spotless)
  checkstyle
}

group = "com.zac-fuller-fitness"
version = "1.0.0-SNAPSHOT"

repositories {
  mavenCentral()
}

application {
  mainClass.set("com.zac_fuller_fitness.api.Application")
}

dependencies {
  implementation(platform(libs.vertx.bom))
  implementation(platform(libs.junit.bom))
  implementation(libs.vertx.launcher.application)
  implementation(libs.vertx.web.client)
  implementation(libs.vertx.auth.jwt)
  implementation(libs.vertx.web)
  implementation(libs.vertx.pg.client)
  implementation(libs.vertx.opentelemetry)
  implementation(libs.vertx.json.schema)
  implementation(libs.couchbase.client)
  implementation(libs.flyway.core)
  runtimeOnly(libs.flyway.postgresql)
  implementation(libs.postgres.jdbc)
  implementation(libs.logback.classic)
  runtimeOnly(libs.swagger.ui)

  testImplementation(platform(libs.vertx.bom))
  testImplementation(platform(libs.junit.bom))
  testImplementation(libs.vertx.junit5)
  testImplementation(libs.junit.jupiter)
  testImplementation(libs.jqwik)
  testImplementation(libs.mockito.core)
  testImplementation(libs.testcontainers.junit)
  testImplementation(libs.testcontainers.postgresql)
  testRuntimeOnly(libs.junit.platform.launcher)
}

// Formatting (PT-E01-S12): "./gradlew spotlessApply" fixes, "spotlessCheck" fails the build.
spotless {
  java {
    target("src/**/*.java")
    googleJavaFormat()
    removeUnusedImports()
  }
}

// Naming and style rules (AGENTS.md "Naming conventions"): "./gradlew checkstyleMain checkstyleTest".
checkstyle {
  toolVersion = libs.versions.checkstyle.get()
  configFile = rootProject.file("config/checkstyle/checkstyle.xml")
  isIgnoreFailures = false
  maxWarnings = 0
}

java {
  toolchain {
    languageVersion.set(JavaLanguageVersion.of(libs.versions.java.get().toInt()))
  }
}

// The API contract is served by Swagger UI, so it ships on the classpath (single source: root openapi.yaml).
tasks.named<ProcessResources>("processResources") {
  from(rootProject.file("openapi.yaml")) { into("openapi") }
}

tasks.withType<ShadowJar> {
  archiveClassifier.set("fat")
  mergeServiceFiles()
  // Flyway discovers its plugins through service files in several jars; they must all be merged.
  filesMatching("META-INF/services/**") { duplicatesStrategy = DuplicatesStrategy.INCLUDE }
}

tasks.withType<Test> {
  useJUnitPlatform()
  testLogging {
    events = setOf(PASSED, SKIPPED, FAILED)
  }
}

// Loads config/<appEnv>.env into a task's process so every Gradle entry point behaves the same.
// Pick the environment with -PappEnv=stable (default: dev). Values are never printed.
fun JavaExec.loadAppEnv() {
  val appEnv = providers.gradleProperty("appEnv").orElse("dev")
  val envFile = rootProject.layout.projectDirectory.file(appEnv.map { "config/$it.env" })
  doFirst {
    val file = envFile.get().asFile
    if (!file.exists()) {
      throw GradleException("Missing ${file}. Copy config/${appEnv.get()}.env.example to config/${appEnv.get()}.env first.")
    }
    file.readLines()
      .map { it.trim() }
      .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("=") }
      .forEach { line ->
        val key = line.substringBefore("=").trim()
        environment(key, line.substringAfter("=").trim())
      }
  }
}

tasks.named<JavaExec>("run") { loadAppEnv() }

// Seeds local data: ./gradlew :api:seed   (add -PseedReset=true to wipe and rebuild first).
// Needs SEED_TRAINER_PASSWORD in config/<env>.env. SeedGuard refuses anything but a local setup.
tasks.register<JavaExec>("seed") {
  group = "application"
  description = "Seeds the default tenant, trainer, plans and sample exercises (local only)."
  classpath = sourceSets["main"].runtimeClasspath
  mainClass.set("com.zac_fuller_fitness.api.seed.SeedMain")
  if (providers.gradleProperty("seedReset").orNull == "true") {
    args("--reset")
  }
  loadAppEnv()
}
