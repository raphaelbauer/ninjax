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

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Protects against cross-site request forgery (CSRF): another website can't make a visitor's browser send a POST
 * (or PUT, PATCH, DELETE) to your application, with the visitor's session cookie. No tokens in forms are needed.
 *
 * <pre>
 * router.filter(new CrossOriginProtectionFilter());
 * </pre>
 *
 * GET, HEAD and OPTIONS requests always pass, so they must never change anything. All other requests are checked
 * with the headers browsers add themselves, which websites can't change:
 *
 * <ol>
 * <li>Sec-Fetch-Site (all current browsers): "same-origin" and "none" (typed URL, bookmark) pass. Everything else,
 * "cross-site" and "same-site" (another subdomain), is answered with 403.</li>
 * <li>Without Sec-Fetch-Site (older browsers): requests whose Origin has the host of the Host header pass, other
 * origins get 403.</li>
 * <li>Requests with neither header pass: they come from tools like curl or other servers, not from a browser on
 * another website.</li>
 * </ol>
 *
 * Origins of other websites that may send such requests (e.g. your frontend on another domain) can be trusted:
 * {@code new CrossOriginProtectionFilter(Set.of("https://app.example.com"))}.
 *
 * The same approach as CrossOriginProtection in Go's net/http.
 */
public final class CrossOriginProtectionFilter implements NinjaFilter {

    private static final Logger logger = Logger.getLogger(CrossOriginProtectionFilter.class.getName());

    static final String FORBIDDEN_TEXT = "Cross-origin request blocked";

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private final Set<String> trustedOrigins;

    public CrossOriginProtectionFilter() {
        this(Set.of());
    }

    /**
     * @param trustedOrigins origins as browsers send them: scheme, host and port if it is not the default,
     *                       e.g. "https://app.example.com" or "http://localhost:3000"
     * @throws IllegalArgumentException if a trusted origin has a path, query or fragment, or no scheme and host
     */
    public CrossOriginProtectionFilter(Set<String> trustedOrigins) {
        trustedOrigins.forEach(CrossOriginProtectionFilter::requireValidOrigin);
        this.trustedOrigins = trustedOrigins.stream()
                .map(origin -> origin.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Result doFilter(Request request, FilterChain chain) {
        if (isAllowed(request)) {
            return chain.doFilter(request);
        }
        // a client error, logged at FINE only, so such requests can't flood the logs
        logger.log(Level.FINE, "Blocked cross-origin {0} {1}",
                new Object[] {request.getHttpMethod(), request.getRequestPath()});
        return Result.builder().status(Result.SC_403_FORBIDDEN).text(FORBIDDEN_TEXT).build();
    }

    boolean isAllowed(Request request) {
        if (SAFE_METHODS.contains(request.getHttpMethod().toUpperCase(Locale.ROOT))) {
            return true;
        }

        Optional<String> origin = request.getHeaders().get("Origin");
        if (origin.isPresent() && trustedOrigins.contains(origin.get().toLowerCase(Locale.ROOT))) {
            return true;
        }

        Optional<String> secFetchSite = request.getHeaders().get("Sec-Fetch-Site");
        if (secFetchSite.isPresent()) {
            return secFetchSite.get().equals("same-origin") || secFetchSite.get().equals("none");
        }

        if (origin.isEmpty()) {
            return true;
        }
        Optional<String> host = request.getHeaders().get("Host");
        return host.isPresent() && authorityOf(origin.get()).filter(host.get()::equalsIgnoreCase).isPresent();
    }

    /**
     * @return "example.com:8080" for "https://example.com:8080", empty for "null" (sent by sandboxed pages) and
     * other values that are no origin
     */
    private static Optional<String> authorityOf(String origin) {
        try {
            return Optional.ofNullable(new URI(origin).getRawAuthority());
        } catch (URISyntaxException notAnOrigin) {
            return Optional.empty();
        }
    }

    private static void requireValidOrigin(String origin) {
        try {
            URI uri = new URI(origin);
            boolean onlySchemeAndAuthority = uri.getScheme() != null && uri.getRawAuthority() != null
                    && (uri.getRawPath() == null || uri.getRawPath().isEmpty())
                    && uri.getRawQuery() == null && uri.getRawFragment() == null;
            if (onlySchemeAndAuthority) {
                return;
            }
        } catch (URISyntaxException invalid) {
            // reported below
        }
        throw new IllegalArgumentException(
                "Trusted origin must look like https://example.com (no path, no trailing slash), got: " + origin);
    }
}
