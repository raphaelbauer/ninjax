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
package org.r10r.ninjax.core.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.r10r.ninjax.core.HttpOnly;
import org.r10r.ninjax.core.NinjaCookie;
import org.r10r.ninjax.core.Secure;

/**
 * Reads cookies from "Cookie" request headers and writes "Set-Cookie" response headers. The JDK HttpServer has no
 * cookie support of its own.
 */
final class CookieHeaders {

    private CookieHeaders() {
    }

    /**
     * @param cookieHeaderValues the values of all "Cookie" headers, e.g. "a=1; b=2"
     * @return the cookies (name and value only, a request carries no attributes)
     */
    static List<NinjaCookie> parse(List<String> cookieHeaderValues) {
        List<NinjaCookie> cookies = new ArrayList<>();
        for (String header : cookieHeaderValues) {
            for (String pair : header.split(";")) {
                int eq = pair.indexOf('=');
                if (eq > 0 && !pair.substring(0, eq).isBlank()) {
                    String name = pair.substring(0, eq).trim();
                    String value = pair.substring(eq + 1).trim();
                    // the canonical constructor does not validate: whatever the client sends is passed on as is
                    cookies.add(new NinjaCookie(name, value, Optional.empty(), -1, Optional.empty(),
                            Secure.No, HttpOnly.No, Optional.empty()));
                }
            }
        }
        return cookies;
    }

    static String toSetCookieHeader(NinjaCookie ninjaCookie) {
        ninjaCookie.requireValidForResponse();
        StringBuilder header = new StringBuilder();
        header.append(ninjaCookie.name()).append("=").append(ninjaCookie.value() == null ? "" : ninjaCookie.value());
        ninjaCookie.path().ifPresent(path -> header.append("; Path=").append(path));
        ninjaCookie.domain().ifPresent(domain -> header.append("; Domain=").append(domain));
        if (ninjaCookie.maxAge() >= 0) {
            header.append("; Max-Age=").append(ninjaCookie.maxAge());
        }
        if (ninjaCookie.secure().toBoolean()) {
            header.append("; Secure");
        }
        if (ninjaCookie.httpOnly().toBoolean()) {
            header.append("; HttpOnly");
        }
        ninjaCookie.sameSite().ifPresent(sameSite -> header.append("; SameSite=").append(sameSite.name()));
        return header.toString();
    }
}
