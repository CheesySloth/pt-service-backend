package com.zac_fuller_fitness.modules.shared.infrastructure;

import com.zac_fuller_fitness.api.config.AppConfig;
import org.flywaydb.core.Flyway;
import org.postgresql.ds.PGSimpleDataSource;

/** Applies the versioned Postgres migrations from src/main/resources/db/migration (PT-E01-S05). */
public final class Migrations {

  private Migrations() {}

  public static int run(AppConfig.Postgres postgres) {
    PGSimpleDataSource dataSource = new PGSimpleDataSource();
    dataSource.setServerNames(new String[] {postgres.host()});
    dataSource.setPortNumbers(new int[] {postgres.port()});
    dataSource.setDatabaseName(postgres.database());
    dataSource.setUser(postgres.user());
    dataSource.setPassword(postgres.password().value());
    return Flyway.configure()
        .dataSource(dataSource)
        .locations("classpath:db/migration")
        .load()
        .migrate()
        .migrationsExecuted;
  }
}
