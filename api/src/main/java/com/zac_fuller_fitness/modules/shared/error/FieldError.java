package com.zac_fuller_fitness.modules.shared.error;

/** One field-level validation failure, returned in the errors[] member of a 400. */
public record FieldError(String field, String message) {}
