package com.zac_fuller_fitness.modules.identity;

/**
 * The only way other modules talk to the identity module (accounts, tenant memberships, login,
 * profile, consent).
 *
 * <p>Other modules call this interface, never the module's internals, tables or collections
 * (ADR-0001). Methods are added as the module's stories are built. If this module is ever extracted
 * to its own service, this interface gets a network implementation and no caller changes. Full
 * ports and adapters: real business rules (credentials, lockout, 2FA) and consent.
 */
public interface IIdentityFacade {}
