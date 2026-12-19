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

import java.util.Arrays;
import java.util.Optional;

/**
 * The SameSite attribute of a cookie. The enum names are exactly the values
 * written into the Set-Cookie header (e.g. "SameSite=Lax").
 */
public enum SameSite {
    Strict, Lax, None;

    /**
     * Parses "Strict", "Lax" or "None" case-insensitively.
     *
     * @return the matching SameSite or empty if the value is unknown
     */
    public static Optional<SameSite> ofString(String value) {
        return Arrays.stream(values())
                .filter(sameSite -> sameSite.name().equalsIgnoreCase(value.trim()))
                .findFirst();
    }
}
