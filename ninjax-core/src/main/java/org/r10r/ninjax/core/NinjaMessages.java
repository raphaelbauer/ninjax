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

import java.text.MessageFormat;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.r10r.ninjax.core.properties.NinjaProperties;

/**
 * Translated messages from the resource bundles "messages" (messages.properties, messages_de.properties, ...).
 *
 * <p>The languages are configured with {@code application.languages=en,de}. The first one is the default.
 * A request for "en-US" uses "en" if there is no "en-US". Anything unknown uses the default language.
 */
public class NinjaMessages {

    private static final Logger logger = Logger.getLogger(NinjaMessages.class.getName());

    private static final String APPLICATION_LANGUAGES = "application.languages";
    private static final String BASE_NAME = "messages";

    // Without this, ResourceBundle falls back to the JVM's default locale. On a server with default
    // locale "de", an English user would then get German messages instead of the base messages.properties.
    private static final ResourceBundle.Control NO_JVM_LOCALE_FALLBACK =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_DEFAULT);

    private final Map<Locale, ResourceBundle> bundles;
    private final Locale defaultLocale;

    public NinjaMessages(NinjaProperties ninjaProperties) {
        List<Locale> supportedLocales = ninjaProperties.get(APPLICATION_LANGUAGES)
                .map(s -> Arrays.stream(s.split(","))
                        .map(String::trim)
                        .filter(e -> !e.isEmpty())
                        .map(tag -> Locale.forLanguageTag(tag.replace('_', '-')))
                        .toList())
                .filter(locales -> !locales.isEmpty())
                .orElseThrow(() -> new RuntimeException("Cannot find key " + APPLICATION_LANGUAGES
                        + " in your application.conf. Please add a line similar to '" + APPLICATION_LANGUAGES + "=en,de'"));

        this.defaultLocale = supportedLocales.getFirst();

        Map<Locale, ResourceBundle> loadedBundles = new LinkedHashMap<>();
        for (Locale locale : supportedLocales) {
            loadedBundles.put(locale, ResourceBundle.getBundle(BASE_NAME, locale, NO_JVM_LOCALE_FALLBACK));
        }
        this.bundles = Map.copyOf(loadedBundles);
    }

    /**
     * @return the message for key in the given locale (or the default language), formatted with params.
     *         Returns the key itself if no messages file contains it.
     */
    public String getMessage(String key, Locale locale, Object... params) {
        Optional<String> pattern = find(bundleFor(locale), key)
                .or(() -> find(bundles.get(defaultLocale), key));

        if (pattern.isEmpty()) {
            logger.log(Level.WARNING, "Cannot find key ''{0}'' in your messages files. That''s something you should look into.", key);
            return key;
        }
        return new MessageFormat(pattern.get(), locale).format(params);
    }

    private ResourceBundle bundleFor(Locale locale) {
        ResourceBundle exactMatch = bundles.get(locale);
        if (exactMatch != null) {
            return exactMatch;
        }
        return bundles.getOrDefault(Locale.of(locale.getLanguage()), bundles.get(defaultLocale));
    }

    private static Optional<String> find(ResourceBundle bundle, String key) {
        try {
            return Optional.of(bundle.getString(key));
        } catch (MissingResourceException e) {
            return Optional.empty();
        }
    }

}
