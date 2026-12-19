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


import org.r10r.ninjax.core.properties.NinjaProperties;
import static com.google.common.truth.Truth.*;
import java.util.Optional;

public class NinjaPropertiesTest {

    public NinjaPropertiesTest() {

    }


    @org.junit.jupiter.api.Test
    public void testGet() {

        NinjaProperties ninjaProperties = new NinjaProperties();
        assertThat(ninjaProperties.get("one")).isEqualTo(Optional.of("test"));
    }

    @org.junit.jupiter.api.Test
    public void missingApplicationConf_doesNotThrow_andStillReadsSystemProperties() {
        // given a context class loader that cannot find conf/application.conf
        Thread thread = Thread.currentThread();
        ClassLoader originalClassLoader = thread.getContextClassLoader();
        ClassLoader emptyClassLoader = new ClassLoader(null) {};
        System.setProperty("ninjax.test.missingConf", "fromSystemProperty");

        try {
            thread.setContextClassLoader(emptyClassLoader);

            // when
            NinjaProperties ninjaProperties = new NinjaProperties();

            // then properties from application.conf are absent, but -D properties still work
            assertThat(ninjaProperties.get("one")).isEqualTo(Optional.empty());
            assertThat(ninjaProperties.get("ninjax.test.missingConf")).isEqualTo(Optional.of("fromSystemProperty"));
        } finally {
            thread.setContextClassLoader(originalClassLoader);
            System.clearProperty("ninjax.test.missingConf");
        }
    }

    @org.junit.jupiter.api.Test
    public void mapConstructor_usesOnlyTheGivenProperties() {
        // given
        System.setProperty("ninjax.test.mapConstructor", "fromSystemProperty");

        try {
            // when
            NinjaProperties ninjaProperties = new NinjaProperties(java.util.Map.of("key", "value"));

            // then neither conf/application.conf nor system properties are read
            assertThat(ninjaProperties.get("key")).isEqualTo(Optional.of("value"));
            assertThat(ninjaProperties.get("one")).isEqualTo(Optional.empty());
            assertThat(ninjaProperties.get("ninjax.test.mapConstructor")).isEqualTo(Optional.empty());
            assertThat(ninjaProperties.getAllProperties()).containsExactly("key", "value");
        } finally {
            System.clearProperty("ninjax.test.mapConstructor");
        }
    }

}
