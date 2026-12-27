package com.zac_fuller_fitness.modules.content;

/**
 * The only way other modules talk to the content module (exercise library, videos, images, contact
 * messages).
 *
 * <p>Other modules call this interface, never the module's internals, tables or collections
 * (ADR-0001). Methods are added as the module's stories are built. If this module is ever extracted
 * to its own service, this interface gets a network implementation and no caller changes. Simple:
 * CRUD over Couchbase and S3.
 */
public interface IContentFacade {}
