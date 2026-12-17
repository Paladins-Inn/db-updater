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

import java.util.regex.Pattern;

import liquibase.integration.spring.SpringLiquibase;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.PriorityOrdered;
import org.springframework.stereotype.Component;

/**
 * Prüft alle Eingaben, die in SQL-Anweisungen landen, bevor Liquibase oder {@link SchemaCreator} sie verwenden.
 *
 * <p>Die Prüfung läuft als erster {@link BeanPostProcessor} ({@link PriorityOrdered}) vor der Initialisierung von
 * {@link SpringLiquibase}. Ein unzulässiger Wert bricht den Start mit einer {@link BeanCreationException} ab, bevor
 * eine einzige Anweisung die Datenbank erreicht. Die Fehlermeldung nennt die Einstellung und das erlaubte Muster,
 * aber nicht den Wert, damit kein Steuerzeichen und kein versehentlich falsch zugeordnetes Geheimnis ins Log
 * gelangt.</p>
 *
 * <p>Geprüft wird nach dem Prinzip der Positivliste:</p>
 * <ul>
 *   <li>Bezeichner ({@code default-schema}, {@code liquibase-schema}, {@code liquibase-tablespace},
 *       {@code database-change-log-table}, {@code database-change-log-lock-table}): {@value #IDENTIFIER}</li>
 *   <li>Ausdrücke ({@code contexts}, {@code label-filter}; {@code labels} ist in Liquibase nur ein anderer Name für
 *       {@code label-filter}): {@value #EXPRESSION}</li>
 *   <li>Tag ({@code tag}): {@value #TAG}</li>
 *   <li>Changelog ({@code change-log}): {@value #CHANGE_LOG}</li>
 * </ul>
 *
 * <p>Nicht geprüft werden {@code spring.datasource.url}, {@code username} und {@code password}: Der db-updater
 * übergibt sie nur als Parameter an den JDBC-Treiber und setzt sie nie in eine SQL-Anweisung ein. Ein Passwort darf
 * jedes Zeichen enthalten.</p>
 */
@Component
public class LiquibaseInputValidator implements BeanPostProcessor, PriorityOrdered {

    /** Einfache, unquotierte SQL-Bezeichner. */
    static final String IDENTIFIER = "[A-Za-z_][A-Za-z0-9_]{0,62}";

    /** Liquibase-Ausdrücke für Kontexte und Labels: Namen, Komma, Leerzeichen, Klammern, {@code !}. */
    static final String EXPRESSION = "[A-Za-z0-9_.\\-, ()!]*";

    /** Namen von Liquibase-Tags. */
    static final String TAG = "[A-Za-z0-9_.\\-]+";

    /** Ressourcenpfade, optional mit {@code classpath:} oder {@code file:}. */
    static final String CHANGE_LOG = "(classpath:|file:)?[A-Za-z0-9_./\\-]+";

    private static final Pattern IDENTIFIER_PATTERN = Pattern.compile(IDENTIFIER);
    private static final Pattern EXPRESSION_PATTERN = Pattern.compile(EXPRESSION);
    private static final Pattern TAG_PATTERN = Pattern.compile(TAG);
    private static final Pattern CHANGE_LOG_PATTERN = Pattern.compile(CHANGE_LOG);

    /**
     * Prüft, ob ein Wert ein einfacher, unquotierter SQL-Bezeichner ist.
     *
     * @param value der Wert
     * @return {@code true}, wenn der Wert ein einfacher SQL-Bezeichner ist
     */
    static boolean isIdentifier(final String value) {
        return value != null && IDENTIFIER_PATTERN.matcher(value).matches();
    }

    @Override
    public int getOrder() {
        return HIGHEST_PRECEDENCE;
    }

    @Override
    public Object postProcessBeforeInitialization(final Object bean, final String beanName) throws BeansException {
        if (bean instanceof SpringLiquibase liquibase) {
            check(beanName, "default-schema", liquibase.getDefaultSchema(), IDENTIFIER_PATTERN);
            check(beanName, "liquibase-schema", liquibase.getLiquibaseSchema(), IDENTIFIER_PATTERN);
            check(beanName, "liquibase-tablespace", liquibase.getLiquibaseTablespace(), IDENTIFIER_PATTERN);
            check(beanName, "database-change-log-table", liquibase.getDatabaseChangeLogTable(), IDENTIFIER_PATTERN);
            check(beanName, "database-change-log-lock-table", liquibase.getDatabaseChangeLogLockTable(),
                    IDENTIFIER_PATTERN);
            check(beanName, "contexts", liquibase.getContexts(), EXPRESSION_PATTERN);
            check(beanName, "label-filter", liquibase.getLabelFilter(), EXPRESSION_PATTERN);
            check(beanName, "tag", liquibase.getTag(), TAG_PATTERN);
            check(beanName, "change-log", liquibase.getChangeLog(), CHANGE_LOG_PATTERN);
        }
        return bean;
    }

    /** Leere und nicht gesetzte Werte sind erlaubt: Dann gilt der Standard von Liquibase. */
    private static void check(final String beanName, final String property, final String value,
                              final Pattern allowed) {
        if (value == null || value.isBlank()) {
            return;
        }
        if (!allowed.matcher(value.strip()).matches()) {
            throw new BeanCreationException(beanName, "Unzulässiger Wert in spring.liquibase." + property
                    + ": erlaubt ist " + allowed.pattern());
        }
    }
}
