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

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Key-value data that lives in the NINJA_SESSION cookie between requests.
 *
 * <p>The cookie is a signed JWT. Signed means the client can't change the values without the
 * server noticing. It is NOT encrypted: anyone with the cookie can base64-decode and read every
 * value. Store ids (e.g. a user id), never secrets such as passwords, tokens or personal data.
 *
 * <p>The keys "exp", "iat" and "nbf" are reserved: the cookie uses them for its own expiry dates.
 */
public record NinjaSession(Map<String, String> keyValueStore) {

    /**
     * The JWT claims the session cookie uses for its dates. They are never part of a NinjaSession.
     */
    public static final Set<String> RESERVED_KEYS = Set.of("exp", "iat", "nbf");

    public NinjaSession() {
        this(Map.of());
    }

    /**
     * @throws IllegalArgumentException if a key is one of the {@link #RESERVED_KEYS}
     */
    public NinjaSession {
        keyValueStore = Map.copyOf(keyValueStore);
        for (String reservedKey : RESERVED_KEYS) {
            if (keyValueStore.containsKey(reservedKey)) {
                throw new IllegalArgumentException("The session key '" + reservedKey + "' is reserved for the"
                        + " expiry dates of the session cookie " + RESERVED_KEYS + ". Please use another key.");
            }
        }
    }

    public Optional<String> get(String key) {
        return Optional.ofNullable(keyValueStore.get(key));
    }

    public NinjaSession withValue(String key, String value) {
        Map<String, String> temp = new HashMap<>(keyValueStore);
        temp.put(key, value);
        return new NinjaSession(Map.copyOf(temp));
    }

    public NinjaSession removeValue(String key) {
        Map<String, String> temp = new HashMap<>(keyValueStore);
        temp.remove(key);
        return new NinjaSession(Map.copyOf(temp));
    }

}
