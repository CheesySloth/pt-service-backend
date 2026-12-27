package com.zac_fuller_fitness.modules.billing;

/**
 * The only way other modules talk to the billing module (plans, subscriptions, credits, Stripe
 * payments).
 *
 * <p>Other modules call this interface, never the module's internals, tables or collections
 * (ADR-0001). Methods are added as the module's stories are built. If this module is ever extracted
 * to its own service, this interface gets a network implementation and no caller changes. Full
 * ports and adapters: money rules and the Stripe integration.
 */
public interface IBillingFacade {}
