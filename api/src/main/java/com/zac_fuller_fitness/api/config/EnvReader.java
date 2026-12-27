package com.zac_fuller_fitness.api.config;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Reads variables and collects every problem so startup can report them all at once. */
final class EnvReader {

  /** Template values that must be replaced before a hosted (E1) run. */
  static final String PLACEHOLDER = "__SET_ME__";

  private final Map<String, String> env;
  private final List<String> problems = new ArrayList<>();

  EnvReader(Map<String, String> env) {
    this.env = env;
  }

  String string(String name) {
    String value = env.get(name);
    if (value == null || value.isBlank()) {
      problems.add(name + " is missing");
      return "";
    }
    value = value.trim();
    if (value.contains(PLACEHOLDER)) {
      problems.add(name + " still has the template placeholder " + PLACEHOLDER);
    }
    return value;
  }

  /** A tenant slug: lowercase letters, digits and hyphens (matches the tenant table constraint). */
  String slug(String name) {
    String raw = string(name);
    if (!raw.isEmpty()
        && !raw.contains(PLACEHOLDER)
        && !raw.matches("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$")) {
      problems.add(name + " must be lowercase letters, digits and hyphens");
    }
    return raw;
  }

  Secret secret(String name) {
    return new Secret(string(name));
  }

  int port(String name) {
    String raw = string(name);
    if (raw.isEmpty()) {
      return 0;
    }
    try {
      int port = Integer.parseInt(raw);
      if (port < 1 || port > 65535) {
        problems.add(name + " must be between 1 and 65535");
      }
      return port;
    } catch (NumberFormatException e) {
      problems.add(name + " must be a number");
      return 0;
    }
  }

  String url(String name) {
    String raw = string(name);
    if (!raw.isEmpty()) {
      try {
        URI uri = URI.create(raw);
        if (uri.getScheme() == null || uri.getHost() == null) {
          problems.add(name + " must be an absolute URL such as http://localhost:8888");
        }
      } catch (IllegalArgumentException e) {
        problems.add(name + " is not a valid URL");
      }
    }
    return raw;
  }

  String oneOf(String name, String... allowed) {
    String raw = string(name);
    if (!raw.isEmpty() && !List.of(allowed).contains(raw)) {
      problems.add(name + " must be one of " + String.join(", ", allowed));
    }
    return raw;
  }

  boolean isTrue(String name) {
    String raw = string(name);
    if (!raw.isEmpty() && !raw.equals("true") && !raw.equals("false")) {
      problems.add(name + " must be true or false");
    }
    return raw.equals("true");
  }

  /** Minimum length for keys, so a stray short value cannot be used as a signing key. */
  Secret key(String name, int minLength) {
    Secret secret = secret(name);
    if (!secret.value().isEmpty() && secret.value().length() < minLength) {
      problems.add(name + " must be at least " + minLength + " characters");
    }
    return secret;
  }

  void throwIfInvalid() {
    if (!problems.isEmpty()) {
      throw new IllegalStateException(
          "Invalid configuration:\n - " + String.join("\n - ", problems));
    }
  }
}
