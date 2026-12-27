package com.zac_fuller_fitness.modules.training;

/**
 * The only way other modules talk to the training module (workouts, session templates, workout
 * logs).
 *
 * <p>Other modules call this interface, never the module's internals, tables or collections
 * (ADR-0001). Methods are added as the module's stories are built. If this module is ever extracted
 * to its own service, this interface gets a network implementation and no caller changes. Simple:
 * stored in Couchbase, light business rules.
 */
public interface ITrainingFacade {}
