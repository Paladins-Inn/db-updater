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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.BiConsumer;
import java.util.stream.Stream;

import liquibase.integration.spring.SpringLiquibase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.core.Ordered;

/**
 * {@link LiquibaseInputValidator} muss jede Liquibase-Einstellung, die in SQL landet, gegen eine Positivliste
 * prüfen und den Start bei einem unzulässigen Wert abbrechen.
 */
class LiquibaseInputValidatorTest {

    private static final String INJECTION = "x'; DROP SCHEMA public CASCADE; --";

    private final LiquibaseInputValidator validator = new LiquibaseInputValidator();

    static Stream<Arguments> settings() {
        return Stream.of(
                setting("default-schema", SpringLiquibase::setDefaultSchema),
                setting("liquibase-schema", SpringLiquibase::setLiquibaseSchema),
                setting("liquibase-tablespace", SpringLiquibase::setLiquibaseTablespace),
                setting("database-change-log-table", SpringLiquibase::setDatabaseChangeLogTable),
                setting("database-change-log-lock-table", SpringLiquibase::setDatabaseChangeLogLockTable),
                setting("contexts", SpringLiquibase::setContexts),
                setting("label-filter", SpringLiquibase::setLabelFilter),
                setting("tag", SpringLiquibase::setTag),
                setting("change-log", SpringLiquibase::setChangeLog));
    }

    private static Arguments setting(final String property, final BiConsumer<SpringLiquibase, String> setter) {
        return Arguments.of(property, setter);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("settings")
    void rejectsAnInjectionInEverySetting(final String property, final BiConsumer<SpringLiquibase, String> setter) {
        SpringLiquibase liquibase = new SpringLiquibase();
        setter.accept(liquibase, INJECTION);

        BeanCreationException e = assertThrows(BeanCreationException.class,
                () -> validator.postProcessBeforeInitialization(liquibase, "liquibase"));

        assertTrue(e.getMessage().contains("spring.liquibase." + property), e.getMessage());
        assertFalse(e.getMessage().contains("DROP"), "die Meldung darf den Wert nicht wiederholen");
    }

    @Test
    void acceptsTheValuesOfARealDeployment() {
        SpringLiquibase liquibase = new SpringLiquibase();
        liquibase.setDefaultSchema("codex");
        liquibase.setLiquibaseSchema(" codex ");
        liquibase.setLiquibaseTablespace("pg_default");
        liquibase.setDatabaseChangeLogTable("DATABASECHANGELOG");
        liquibase.setDatabaseChangeLogLockTable("DATABASECHANGELOGLOCK");
        liquibase.setContexts("prod, !test");
        liquibase.setLabelFilter("(codex-data-schema-1.5.1 or codex-data-open-1.5.1) and !broken");
        liquibase.setTag("codex-data-open-1.5.1");
        liquibase.setChangeLog("classpath:db/changelog/codex-open.changelog-master.yaml");

        assertSame(liquibase, validator.postProcessBeforeInitialization(liquibase, "liquibase"));
    }

    @Test
    void acceptsUnsetAndBlankValues() {
        SpringLiquibase liquibase = new SpringLiquibase();
        liquibase.setDefaultSchema(" ");

        assertSame(liquibase, validator.postProcessBeforeInitialization(liquibase, "liquibase"));
    }

    @Test
    void acceptsAFileChangeLog() {
        SpringLiquibase liquibase = new SpringLiquibase();
        liquibase.setChangeLog("file:/data/db/changelog/codex-open.changelog-master.yaml");

        assertSame(liquibase, validator.postProcessBeforeInitialization(liquibase, "liquibase"));
    }

    @Test
    void passesOtherBeansThrough() {
        Object bean = new Object();

        assertSame(bean, validator.postProcessBeforeInitialization(bean, "other"));
    }

    @Test
    void runsBeforeAllOtherPostProcessors() {
        assertEquals(Ordered.HIGHEST_PRECEDENCE, validator.getOrder());
    }

    @Test
    void knowsAPlainIdentifier() {
        assertTrue(LiquibaseInputValidator.isIdentifier("codex_2"));
        assertFalse(LiquibaseInputValidator.isIdentifier(null));
        assertFalse(LiquibaseInputValidator.isIdentifier("2codex"));
        assertFalse(LiquibaseInputValidator.isIdentifier("codex-data"));
        assertFalse(LiquibaseInputValidator.isIdentifier("\"codex\""));
        assertFalse(LiquibaseInputValidator.isIdentifier("a".repeat(64)));
    }
}
