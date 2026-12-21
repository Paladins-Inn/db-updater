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

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashSet;
import java.util.Set;

import javax.sql.DataSource;

import liquibase.integration.spring.SpringLiquibase;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.stereotype.Component;

/**
 * Legt die Schemas an, die Liquibase braucht, bevor Liquibase startet.
 *
 * <p>Liquibase legt ein fehlendes Schema nicht selbst an. Steht {@code LIQUIBASE_DEFAULT_SCHEMA} (oder
 * {@code spring.liquibase.liquibase-schema}) auf einem Schema, das es noch nicht gibt, scheitert das Update
 * schon beim Anlegen von {@code DATABASECHANGELOG}. Dieser {@link BeanPostProcessor} läuft vor
 * {@link SpringLiquibase#afterPropertiesSet()}, also vor dem Update, und führt für jedes fehlende Schema
 * {@code CREATE SCHEMA IF NOT EXISTS} über dieselbe {@link DataSource} aus, die auch Liquibase nutzt.
 * Ein neu angelegtes Schema wird auf INFO protokolliert.</p>
 *
 * <p>Schemanamen werden unquotiert verwendet, so wie Liquibase sie auch verwendet; die Datenbank faltet sie
 * nach ihren eigenen Regeln (PostgreSQL: klein, H2: groß). Damit daraus keine SQL-Injection werden kann,
 * sind nur einfache Bezeichner erlaubt ({@value LiquibaseInputValidator#IDENTIFIER}). Der
 * {@link LiquibaseInputValidator} prüft das schon vorher; diese Klasse prüft es trotzdem selbst, bevor sie den
 * Namen in eine SQL-Anweisung einsetzt.</p>
 */
@Component
@Slf4j
public class SchemaCreator implements BeanPostProcessor {

    @Override
    public Object postProcessBeforeInitialization(final Object bean, final String beanName) throws BeansException {
        if (bean instanceof SpringLiquibase liquibase) {
            Set<String> schemas = new LinkedHashSet<>();
            addIfSet(schemas, liquibase.getDefaultSchema());
            addIfSet(schemas, liquibase.getLiquibaseSchema());
            try {
                for (String schema : schemas) {
                    createIfMissing(liquibase.getDataSource(), schema);
                }
            } catch (SQLException | IllegalArgumentException e) {
                throw new BeanCreationException(beanName, "Das Schema für Liquibase konnte nicht angelegt werden", e);
            }
        }
        return bean;
    }

    private static void addIfSet(final Set<String> schemas, final String schema) {
        if (schema != null && !schema.isBlank()) {
            schemas.add(schema.strip());
        }
    }

    /**
     * Legt das Schema an, wenn es in der Datenbank noch nicht existiert.
     *
     * @param dataSource die Datenbank
     * @param schema     der Schemaname, ein einfacher SQL-Bezeichner
     * @return {@code true}, wenn das Schema neu angelegt wurde
     * @throws SQLException             wenn die Datenbank die Prüfung oder das Anlegen ablehnt
     * @throws IllegalArgumentException wenn der Schemaname kein einfacher SQL-Bezeichner ist
     */
    static boolean createIfMissing(final DataSource dataSource, final String schema) throws SQLException {
        if (!LiquibaseInputValidator.isIdentifier(schema)) {
            throw new IllegalArgumentException("Ungültiger Schemaname: erlaubt ist " + LiquibaseInputValidator.IDENTIFIER);
        }
        // try/finally statt try-with-resources: Der Treiber liefert nie null, und so entsteht kein ungeprüfter Zweig.
        Connection connection = dataSource.getConnection();
        try {
            if (exists(connection, schema)) {
                log.debug("Schema {} existiert bereits.", schema);
                return false;
            }
            try (Statement statement = connection.createStatement()) {
                // Safe against SQL injection: DDL cannot use bind parameters for identifiers. The name passed the
                // allowlist LiquibaseInputValidator.IDENTIFIER ([A-Za-z_][A-Za-z0-9_]{0,62}) at the top of this method,
                // and it stays unquoted on purpose so that the database folds its case like it does for Liquibase.
                statement.execute("CREATE SCHEMA IF NOT EXISTS " + schema);
            }
            if (!connection.getAutoCommit()) {
                connection.commit();
            }
            log.info("Schema {} angelegt.", schema);
            return true;
        } finally {
            connection.close();
        }
    }

    private static boolean exists(final Connection connection, final String schema) throws SQLException {
        ResultSet schemas = connection.getMetaData().getSchemas();
        try {
            while (schemas.next()) {
                if (schema.equalsIgnoreCase(schemas.getString("TABLE_SCHEM"))) {
                    return true;
                }
            }
            return false;
        } finally {
            schemas.close();
        }
    }
}
