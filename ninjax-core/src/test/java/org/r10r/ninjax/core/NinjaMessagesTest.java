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

import static com.google.common.truth.Truth.assertThat;

import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.properties.NinjaProperties;

/**
 * Uses src/test/resources/messages.properties (English, the base file) and messages_de.properties.
 */
class NinjaMessagesTest {

    @BeforeEach
    void clearResourceBundleCache() {
        ResourceBundle.clearCache();
    }

    private static NinjaMessages messagesFor(String languages) {
        return new NinjaMessages(new NinjaProperties(Map.of("application.languages", languages)));
    }

    @Test
    void exactLocale_isUsed() {
        // given
        NinjaMessages messages = messagesFor("en,de");

        // when
        String message = messages.getMessage("greeting", Locale.GERMAN, "Anna");

        // then
        assertThat(message).isEqualTo("Hallo Anna");
    }

    @Test
    void localeWithRegion_fallsBackToItsLanguage() {
        // given German is the default language, English is supported too
        NinjaMessages messages = messagesFor("de,en");

        // when a browser asks for "en-US"
        String message = messages.getMessage("greeting", Locale.forLanguageTag("en-US"), "Anna");

        // then English is used, not the German default
        assertThat(message).isEqualTo("Hello Anna");
    }

    @Test
    void unsupportedLocale_usesDefaultLanguage() {
        // given
        NinjaMessages messages = messagesFor("de,en");

        // when
        String message = messages.getMessage("greeting", Locale.FRENCH, "Anna");

        // then
        assertThat(message).isEqualTo("Hallo Anna");
    }

    @Test
    void jvmDefaultLocale_doesNotLeakIntoOtherLanguages() {
        // given a server running with German as JVM default locale
        Locale originalDefault = Locale.getDefault();
        Locale.setDefault(Locale.GERMAN);
        try {
            NinjaMessages messages = messagesFor("en,de");

            // when an English user asks (there is no messages_en.properties, only the base file)
            String message = messages.getMessage("greeting", Locale.ENGLISH, "Anna");

            // then the base file is used, not messages_de.properties of the JVM default locale
            assertThat(message).isEqualTo("Hello Anna");
        } finally {
            Locale.setDefault(originalDefault);
        }
    }

    @Test
    void keyMissingInLanguageFile_usesBaseFile() {
        // given
        NinjaMessages messages = messagesFor("de,en");

        // when
        String message = messages.getMessage("onlyInBase", Locale.GERMAN);

        // then
        assertThat(message).isEqualTo("Base only");
    }

    @Test
    void unknownKey_returnsKey() {
        // given
        NinjaMessages messages = messagesFor("en");

        // when
        String message = messages.getMessage("does.not.exist", Locale.ENGLISH);

        // then
        assertThat(message).isEqualTo("does.not.exist");
    }

    @Test
    void numbers_areFormattedForTheRequestedLocale() {
        // given
        NinjaMessages messages = messagesFor("en,de");

        // when
        String english = messages.getMessage("count", Locale.ENGLISH, 1234567);
        String german = messages.getMessage("count", Locale.GERMAN, 1234567);

        // then
        assertThat(english).isEqualTo("Count: 1,234,567");
        assertThat(german).isEqualTo("Anzahl: 1.234.567");
    }

    @Test
    void languageTagsWithUnderscore_areAccepted() {
        // given
        NinjaMessages messages = messagesFor("en_US,de_DE");

        // when
        String message = messages.getMessage("greeting", Locale.forLanguageTag("de-DE"), "Anna");

        // then
        assertThat(message).isEqualTo("Hallo Anna");
    }
}
