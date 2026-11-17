import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.api.tasks.testing.logging.TestLogEvent.*

plugins {
  java
  application
  alias(libs.plugins.shadow)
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
  implementation(libs.vertx.launcher.application)
  implementation(libs.vertx.web.client)
  implementation(libs.vertx.auth.jwt)
  implementation(libs.vertx.web)
  implementation(libs.vertx.pg.client)
  implementation(libs.vertx.opentelemetry)
  implementation(libs.vertx.json.schema)

  testImplementation(platform(libs.vertx.bom))
  testImplementation(libs.vertx.junit5)
  testImplementation(libs.junit.jupiter)
  testRuntimeOnly(libs.junit.platform.launcher)
}

java {
  toolchain {
    languageVersion.set(JavaLanguageVersion.of(libs.versions.java.get().toInt()))
  }
}

tasks.withType<ShadowJar> {
  archiveClassifier.set("fat")
  mergeServiceFiles()
}

tasks.withType<Test> {
  useJUnitPlatform()
  testLogging {
    events = setOf(PASSED, SKIPPED, FAILED)
  }
}

// Loads config/<appEnv>.env into the process so "gradlew :api:run" works the same everywhere.
// Pick the environment with -PappEnv=stable (default: dev). Values are never printed.
tasks.named<JavaExec>("run") {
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
