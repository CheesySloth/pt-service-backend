package com.zac_fuller_fitness.modules.scheduling;

/**
 * The only way other modules talk to the scheduling module (availability rules, bookable slots,
 * sessions, calendar sync).
 *
 * <p>Other modules call this interface, never the module's internals, tables or collections
 * (ADR-0001). Methods are added as the module's stories are built. If this module is ever extracted
 * to its own service, this interface gets a network implementation and no caller changes. Full
 * ports and adapters: booking rules, 24-hour window, Google Calendar integration.
 */
public interface ISchedulingFacade {}
