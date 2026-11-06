package com.observe.shared.persistence.sqlite;

import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.LiquibaseException;
import liquibase.resource.ClassLoaderResourceAccessor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.bridge.SLF4JBridgeHandler;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;

@Slf4j
public final class LiquibaseMigrator {

    public static final String CHANGELOG = "db/changelog/db.changelog-master.xml";

    static {
        SLF4JBridgeHandler.removeHandlersForRootLogger();
        SLF4JBridgeHandler.install();
    }

    private LiquibaseMigrator() {
    }

    public static void migrate(Connection connection) throws SQLException {
        Objects.requireNonNull(connection, "connection");
        log.debug("Running Liquibase migrations: changelog={}", CHANGELOG);
        try {
            Database database = DatabaseFactory.getInstance().findCorrectDatabaseImplementation(new JdbcConnection(connection));

            Liquibase liquibase = new Liquibase(CHANGELOG, new ClassLoaderResourceAccessor(), database);
            liquibase.update((String) null);

            log.debug("Liquibase migrations completed: changelog={}", CHANGELOG);
        } catch (LiquibaseException e) {
            throw new SQLException("Liquibase migration failed: " + CHANGELOG, e);
        }
    }
}
