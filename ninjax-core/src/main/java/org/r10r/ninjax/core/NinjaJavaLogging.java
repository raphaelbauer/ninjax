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
package org.r10r.ninjax.core;

import java.io.InputStream;
import java.util.logging.LogManager;

public final class NinjaJavaLogging {

    public static final String DEFAULT_LOGGING_PROPERTIES_LOCATION = "conf/logging.properties";

    private NinjaJavaLogging() {
    }

    /**
     * Initializes the default Java Logging and loads a logging.properties file.
     * 
     * A viable alternative is Logback. This can be configured via simple dependencies
     * in Gradle / Maven pom.xml.
     */
    public static void initialize() {
        initialize(DEFAULT_LOGGING_PROPERTIES_LOCATION);
    }

    public static void initialize(String loggingPropertesLocation) {
        try (InputStream inputStream = Thread.currentThread().getContextClassLoader()
                .getResourceAsStream(loggingPropertesLocation)) {
            if (inputStream != null) {
                LogManager.getLogManager().readConfiguration(inputStream);
            }
        } catch (Exception e) {
            System.err.println("Failed to load logging configuration from " + loggingPropertesLocation + ": " + e.getMessage());
        }
    }

}
