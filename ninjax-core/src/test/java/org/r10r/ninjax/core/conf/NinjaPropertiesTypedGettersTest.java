/*
 * Copyright (C) the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.r10r.ninjax.core.conf;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.properties.NinjaProperties;

class NinjaPropertiesTypedGettersTest {

    private final NinjaProperties properties = new NinjaProperties(Map.of(
            "port", " 8080 ",
            "big", "10485760000",
            "yes", "TRUE",
            "no", "false",
            "typo", "ture",
            "text", "abc"));

    @Test
    void validValues_areParsed() {
        // when / then
        assertThat(properties.getInt("port")).isEqualTo(Optional.of(8080));
        assertThat(properties.getLong("big")).isEqualTo(Optional.of(10485760000L));
        assertThat(properties.getBoolean("yes")).isEqualTo(Optional.of(true));
        assertThat(properties.getBoolean("no")).isEqualTo(Optional.of(false));
    }

    @Test
    void missingValues_areEmpty() {
        // when / then
        assertThat(properties.getInt("missing")).isEqualTo(Optional.empty());
        assertThat(properties.getLong("missing")).isEqualTo(Optional.empty());
        assertThat(properties.getBoolean("missing")).isEqualTo(Optional.empty());
    }

    @Test
    void invalidNumber_failsWithKeyAndValue() {
        // when
        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> properties.getInt("text"));

        // then
        assertThat(exception).hasMessageThat().contains("'text'");
        assertThat(exception).hasMessageThat().contains("'abc'");
    }

    @Test
    void numberTooLargeForInt_fails() {
        // when / then
        assertThrows(IllegalStateException.class, () -> properties.getInt("big"));
    }

    @Test
    void typoInBoolean_failsInsteadOfBeingFalse() {
        // when
        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> properties.getBoolean("typo"));

        // then
        assertThat(exception).hasMessageThat().contains("true or false");
    }
}
