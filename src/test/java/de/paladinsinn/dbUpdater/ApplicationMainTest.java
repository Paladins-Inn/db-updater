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

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link Application#main(String[])} muss die JVM mit dem Exit-Code von picocli beenden.
 */
class ApplicationMainTest {

    private final List<Integer> exitCodes = new ArrayList<>();

    private IntConsumer originalExit;

    @BeforeEach
    void setUp() {
        originalExit = Application.exit;
        Application.exit = exitCodes::add;
    }

    @AfterEach
    void tearDown() {
        Application.exit = originalExit;
    }

    @Test
    void mainExitsWithZeroForTheVersion() {
        Application.main(new String[] {"--version"});

        assertEquals(List.of(0), exitCodes);
    }

    @Test
    void mainExitsWithAnErrorCodeForAnUnknownOption() {
        Application.main(new String[] {"--unknown"});

        assertEquals(List.of(2), exitCodes);
    }
}
