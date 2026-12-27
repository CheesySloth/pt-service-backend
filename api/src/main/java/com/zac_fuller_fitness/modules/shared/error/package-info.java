/**
 * Shared kernel, error model.
 *
 * <p>The expected-failure vocabulary every layer can use: {@code ApiException} with a stable {@code
 * ErrorCode}. Framework-free (no Vert.x imports) so use cases can throw it; the Vert.x {@code
 * ProblemHandler} in {@code shared.api} turns it into an RFC 9457 response.
 */
package com.zac_fuller_fitness.modules.shared.error;
