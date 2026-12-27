package com.zac_fuller_fitness.modules.notifications;

/**
 * The only way other modules talk to the notifications module (email and other outbound messages).
 *
 * <p>Other modules call this interface, never the module's internals, tables or collections
 * (ADR-0001). Methods are added as the module's stories are built. If this module is ever extracted
 * to its own service, this interface gets a network implementation and no caller changes. Port for
 * the mail sender, adapter for SMTP/SES.
 */
public interface INotificationsFacade {}
