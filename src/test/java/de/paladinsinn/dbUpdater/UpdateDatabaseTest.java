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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code --update-database} muss die Liquibase-Changelogs tatsächlich anwenden, nicht nur erfolgreich enden.
 */
class UpdateDatabaseTest {

    private static final String URL = "jdbc:h2:mem:update-database-test;DB_CLOSE_DELAY=-1";

    private static final Map<String, String> PROPERTIES = Map.of(
            "spring.datasource.url", URL,
            "spring.datasource.driver-class-name", "org.h2.Driver",
            "spring.datasource.username", "sa",
            "spring.datasource.password", "",
            "spring.liquibase.change-log", "classpath:db/changelog/update-database-test.yaml",
            "spring.liquibase.default-schema", "PUBLIC");

    @BeforeEach
    void setUp() {
        PROPERTIES.forEach(System::setProperty);
    }

    @AfterEach
    void tearDown() {
        PROPERTIES.keySet().forEach(System::clearProperty);
    }

    @Test
    void updateDatabaseAppliesTheChangelog() throws Exception {
        int exitCode = new CommandLine(new Application()).execute("--update-database");

        assertEquals(0, exitCode, "--update-database sollte mit Exit-Code 0 beenden");
        try (Connection connection = DriverManager.getConnection(URL, "sa", "");
             ResultSet tables = connection.createStatement().executeQuery(
                     "SELECT count(*) FROM information_schema.tables WHERE upper(table_name) = 'UPDATE_DATABASE_TEST'")) {
            assertTrue(tables.next() && tables.getInt(1) == 1, "das Changeset des Test-Changelogs wurde nicht angewendet");
        }
    }
}
