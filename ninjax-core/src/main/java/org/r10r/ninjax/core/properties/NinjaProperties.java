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
package org.r10r.ninjax.core.properties;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

public class NinjaProperties {

    private static final Logger logger = Logger.getLogger(NinjaProperties.class.getName());

    private final Map<String, String> properties;

    public static final String DEFAULT_LOCATION_OF_APPLICATION_CONF = "conf/application.conf";

    /**
     * Loads conf/application.conf from the classpath. System properties (-Dkey=value) override its values.
     */
    public NinjaProperties() {
        this(loadProperties());
    }

    /**
     * Uses exactly the given properties: no conf/application.conf, no system properties.
     * Handy in tests, or if you load your configuration yourself.
     */
    public NinjaProperties(Map<String, String> properties) {
        this.properties = Map.copyOf(properties);
    }

    public Optional<String> get(String propertyName) {
        return Optional.ofNullable(properties.get(propertyName));
    }

    /**
     * @return the property as int, e.g. {@code getInt("ninja.port").orElse(8080)}
     * @throws IllegalStateException if the property is set but is no int. A typo fails at startup
     *                               instead of silently using a default.
     */
    public Optional<Integer> getInt(String propertyName) {
        return get(propertyName).map(value -> parse(propertyName, value, "an integer", Integer::valueOf));
    }

    /**
     * @return the property as long
     * @throws IllegalStateException if the property is set but is no long
     */
    public Optional<Long> getLong(String propertyName) {
        return get(propertyName).map(value -> parse(propertyName, value, "an integer", Long::valueOf));
    }

    /**
     * @return the property as boolean. Only "true" and "false" are allowed (case-insensitive).
     * @throws IllegalStateException for any other value. Boolean.parseBoolean would turn a typo like "ture"
     *                               into false, which silently disables e.g. secure cookies.
     */
    public Optional<Boolean> getBoolean(String propertyName) {
        return get(propertyName).map(value -> parse(propertyName, value, "true or false", v -> {
            if (v.equalsIgnoreCase("true")) {
                return true;
            }
            if (v.equalsIgnoreCase("false")) {
                return false;
            }
            throw new IllegalArgumentException(v);
        }));
    }

    private static <T> T parse(String propertyName, String value, String expected, Function<String, T> parser) {
        try {
            return parser.apply(value.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Property '" + propertyName + "' must be " + expected
                    + ", but is '" + value + "'. Check conf/application.conf and your -D options.", e);
        }
    }

    public Map<String, String> getAllProperties() {
        return this.properties;
    }

    private static Map<String, String> loadProperties() {

        Properties properties = new Properties();

        ////////////////////////////////////////////////////////////////////////
        // Load Default properties
        ////////////////////////////////////////////////////////////////////////
        // Only create the reader once we know the file exists. Creating it in the try-with-resources
        // header threw a NullPointerException before the null check could log a helpful message.
        try (InputStream inputStream = Thread.currentThread().getContextClassLoader().getResourceAsStream(DEFAULT_LOCATION_OF_APPLICATION_CONF)) {
            if (inputStream == null) {
                logger.log(Level.SEVERE, "Sorry, unable to find " + DEFAULT_LOCATION_OF_APPLICATION_CONF);
            } else {
                properties.load(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Opsi. Failure loading " + DEFAULT_LOCATION_OF_APPLICATION_CONF, e);
        }

        ////////////////////////////////////////////////////////////////////////
        // Add all properties '-Dmy.property=...'
        // This overrides existing properties
        ////////////////////////////////////////////////////////////////////////
        System.getProperties().forEach((key, value) ->
            properties.put(String.valueOf(key), String.valueOf(value))
        );

        // Convert Properties to Map<String, String>
        Map<String, String> stringMap = new HashMap<>();
        properties.forEach((key, value) ->
            stringMap.put(String.valueOf(key), String.valueOf(value))
        );

        return Map.copyOf(stringMap);
    }
}
