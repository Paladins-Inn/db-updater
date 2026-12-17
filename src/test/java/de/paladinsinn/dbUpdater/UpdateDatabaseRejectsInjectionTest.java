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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

/**
 * {@code --update-database} muss bei einem eingeschleusten Schemanamen abbrechen, bevor eine Anweisung die
 * Datenbank erreicht.
 */
class UpdateDatabaseRejectsInjectionTest {

    private static final String URL = "jdbc:h2:mem:update-database-rejects-injection-test;DB_CLOSE_DELAY=-1";

    private static final Map<String, String> PROPERTIES = Map.of(
            "spring.datasource.url", URL,
            "spring.datasource.driver-class-name", "org.h2.Driver",
            "spring.datasource.username", "sa",
            "spring.datasource.password", "",
            "spring.liquibase.change-log", "classpath:db/changelog/update-database-test.yaml",
            "spring.liquibase.default-schema", "codex; CREATE TABLE injected (id INT)");

    @BeforeEach
    void setUp() {
        PROPERTIES.forEach(System::setProperty);
    }

    @AfterEach
    void tearDown() {
        PROPERTIES.keySet().forEach(System::clearProperty);
    }

    @Test
    void updateDatabaseStopsBeforeTheDatabaseSeesTheInjection() throws Exception {
        int exitCode = new CommandLine(new Application()).execute("--update-database");

        assertNotEquals(0, exitCode, "--update-database darf mit einem eingeschleusten Schemanamen nicht gelingen");
        try (Connection connection = DriverManager.getConnection(URL, "sa", "");
             ResultSet tables = connection.createStatement().executeQuery(
                     "SELECT count(*) FROM information_schema.tables WHERE table_schema <> 'INFORMATION_SCHEMA'")) {
            assertTrue(tables.next());
            assertEquals(0, tables.getInt(1), "die Datenbank wurde trotz des Abbruchs verändert");
        }
    }
}
