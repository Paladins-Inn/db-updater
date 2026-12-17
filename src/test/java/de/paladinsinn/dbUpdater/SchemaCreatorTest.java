/*
 * Copyright (c) 2026. Roland T. Lichti, Kaiserpfalz EDV-Service
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package de.paladinsinn.dbUpdater;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import javax.sql.DataSource;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import liquibase.integration.spring.SpringLiquibase;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.BeanCreationException;

/**
 * {@link SchemaCreator} muss fehlende Schemas vor Liquibase anlegen, vorhandene in Ruhe lassen und ein neu
 * angelegtes Schema auf INFO protokollieren.
 */
class SchemaCreatorTest {

    private static final String URL = "jdbc:h2:mem:schema-creator-test;DB_CLOSE_DELAY=-1";

    private final SchemaCreator creator = new SchemaCreator();

    private JdbcDataSource dataSource;

    private ListAppender<ILoggingEvent> appender;

    private Logger logger;

    @BeforeEach
    void setUp() {
        dataSource = new JdbcDataSource();
        dataSource.setURL(URL);
        dataSource.setUser("sa");

        logger = (Logger) LoggerFactory.getLogger(SchemaCreator.class);
        logger.setLevel(Level.DEBUG);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void tearDown() throws SQLException {
        logger.detachAppender(appender);
        logger.setLevel(null);
        try (Connection connection = dataSource.getConnection()) {
            connection.createStatement().execute("DROP ALL OBJECTS");
        }
    }

    @Test
    void createsAMissingSchemaAndLogsItOnInfo() throws SQLException {
        assertTrue(SchemaCreator.createIfMissing(dataSource, "codex"));

        assertTrue(schemaExists("CODEX"), "das Schema wurde nicht angelegt");
        assertEquals(List.of("INFO Schema codex angelegt."), messages(Level.INFO));
    }

    @Test
    void leavesAnExistingSchemaAloneWithoutInfoLog() throws SQLException {
        assertFalse(SchemaCreator.createIfMissing(dataSource, "public"));

        assertEquals(List.of(), messages(Level.INFO));
        assertEquals(List.of("DEBUG Schema public existiert bereits."), messages(Level.DEBUG));
    }

    @Test
    void commitsWhenAutoCommitIsOff() throws SQLException {
        DataSource manualCommit = mock(DataSource.class);
        Connection connection = dataSource.getConnection();
        connection.setAutoCommit(false);
        when(manualCommit.getConnection()).thenReturn(connection);

        assertTrue(SchemaCreator.createIfMissing(manualCommit, "dcis"));

        assertTrue(schemaExists("DCIS"), "das Schema wurde ohne Auto-Commit nicht festgeschrieben");
    }

    @Test
    void rejectsASchemaNameThatIsNoPlainIdentifier() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> SchemaCreator.createIfMissing(dataSource, "codex; DROP SCHEMA public"));

        assertTrue(e.getMessage().contains("Ungültiger Schemaname"), e.getMessage());
    }

    @Test
    void createsTheDefaultAndTheLiquibaseSchemaBeforeLiquibaseStarts() throws SQLException {
        SpringLiquibase liquibase = liquibase(" torgen ", "torgen_log");

        assertSame(liquibase, creator.postProcessBeforeInitialization(liquibase, "liquibase"));

        assertTrue(schemaExists("TORGEN"), "das Default-Schema wurde nicht angelegt");
        assertTrue(schemaExists("TORGEN_LOG"), "das Liquibase-Schema wurde nicht angelegt");
        assertEquals(List.of("INFO Schema torgen angelegt.", "INFO Schema torgen_log angelegt."),
                messages(Level.INFO));
    }

    @Test
    void createsASchemaNamedTwiceOnlyOnce() {
        SpringLiquibase liquibase = liquibase("codex", "codex");

        creator.postProcessBeforeInitialization(liquibase, "liquibase");

        assertEquals(List.of("INFO Schema codex angelegt."), messages(Level.INFO));
    }

    @Test
    void ignoresUnsetSchemas() {
        SpringLiquibase liquibase = liquibase(null, " ");

        assertSame(liquibase, creator.postProcessBeforeInitialization(liquibase, "liquibase"));

        assertEquals(List.of(), messages(Level.DEBUG));
    }

    @Test
    void passesOtherBeansThrough() {
        Object bean = new Object();

        assertSame(bean, creator.postProcessBeforeInitialization(bean, "other"));

        assertEquals(List.of(), messages(Level.DEBUG));
    }

    @Test
    void stopsTheStartWhenTheSchemaNameIsInvalid() {
        SpringLiquibase liquibase = liquibase("codex-data", null);

        BeanCreationException e = assertThrows(BeanCreationException.class,
                () -> creator.postProcessBeforeInitialization(liquibase, "liquibase"));

        assertInstanceOf(IllegalArgumentException.class, e.getCause());
    }

    @Test
    void stopsTheStartWhenTheDatabaseFails() throws SQLException {
        DataSource broken = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        when(broken.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenThrow(new SQLException("keine Verbindung"));
        SpringLiquibase liquibase = liquibase("codex", null);
        liquibase.setDataSource(broken);

        BeanCreationException e = assertThrows(BeanCreationException.class,
                () -> creator.postProcessBeforeInitialization(liquibase, "liquibase"));

        assertInstanceOf(SQLException.class, e.getCause());
    }

    private SpringLiquibase liquibase(final String defaultSchema, final String liquibaseSchema) {
        SpringLiquibase liquibase = new SpringLiquibase();
        liquibase.setDataSource(dataSource);
        liquibase.setDefaultSchema(defaultSchema);
        liquibase.setLiquibaseSchema(liquibaseSchema);
        return liquibase;
    }

    private boolean schemaExists(final String schema) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             ResultSet result = connection.createStatement().executeQuery(
                     "SELECT count(*) FROM information_schema.schemata WHERE schema_name = '" + schema + "'")) {
            return result.next() && result.getInt(1) == 1;
        }
    }

    private List<String> messages(final Level minimum) {
        return appender.list.stream()
                .filter(event -> event.getLevel().isGreaterOrEqual(minimum))
                .map(event -> event.getLevel() + " " + event.getFormattedMessage())
                .toList();
    }
}
