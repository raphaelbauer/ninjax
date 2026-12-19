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

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.r10r.ninjax.core.jwt.Jwt;
import org.r10r.ninjax.core.jwt.JwtException;
import org.r10r.ninjax.core.properties.NinjaProperties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Turns a NinjaSession into the signed NINJA_SESSION cookie and back.
 *
 * <p>Every session expires: after application.session.expire_time_in_seconds, or after 30 days if that is not
 * set. The expiry is sliding: each time a controller sends the session again (Result.withNinjaSession), it gets a
 * fresh expiry date.
 */
public class NinjaSessionConverter {

    private static final Logger logger = Logger.getLogger(NinjaSessionConverter.class.getName());

    public static final String NINJA_SESSION_COOKIE_NAME = "NINJA_SESSION";
    /**
     * The property with the Base64 encoded key that signs the session, e.g. created with 'mvn ninjax:generateSecret'.
     */
    public static final String APPLICATION_SECRET_KEY = "application.secret";
    private static final String NINJA_SESSION_PATH = "/";
    private static final String SESSION_COOKIE_SAME_SITE_KEY = "application.session.cookie.same_site";
    private static final String SESSION_EXPIRY_KEY = "application.session.expire_time_in_seconds";

    private static final Duration DEFAULT_SESSION_EXPIRY = Duration.ofDays(30);

    // Servers behind a load balancer never have exactly the same time. Without a tolerance, a session that one
    // server issued would be "not valid yet" on another server whose clock is a second behind.
    private static final Duration CLOCK_SKEW_TOLERANCE = Duration.ofSeconds(60);

    // Browsers drop cookies above about 4096 bytes (name, value and attributes together). A dropped session
    // cookie logs the user out without any error, so a session that big fails when it is created.
    private static final int MAX_SESSION_COOKIE_VALUE_CHARS = 3800;

    private final Duration sessionExpiry;
    private final boolean sessionCookieSecure;
    private final SameSite sessionCookieSameSite;
    
    // The session is signed (HMAC), not encrypted: clients can read its content, but can't change it.
    private final SecretKey secretKeyForSessionSigning;
    
    
    public NinjaSessionConverter(NinjaProperties ninjaProperties) {
        
        String encodedSecret = ninjaProperties.get(APPLICATION_SECRET_KEY).orElseThrow(() -> {
            return new RuntimeException(String.format("Missing key '%s' in 'conf/application.conf'. Can't start without a secret. Please create the secret using e.g. 'mvn ninjax:generateSecret'.", APPLICATION_SECRET_KEY));
        });

        byte[] decodedKey = Base64.getDecoder().decode(encodedSecret);

        // HS256 requires a key of at least 256 bits (32 bytes). A shorter key (e.g. the
        // 'changeme' demo default) would still "work" with our Jwt implementation but
        // produces weak, forgeable tokens. Fail fast at startup instead of silently accepting it.
        int MINIMUM_SECRET_LENGTH_IN_BYTES = 32;
        if (decodedKey.length < MINIMUM_SECRET_LENGTH_IN_BYTES) {
            throw new RuntimeException(String.format(
                    "The secret '%s' in 'conf/application.conf' is too weak. HS256 requires at least %d bytes (256 bits) after Base64-decoding, but the configured secret decodes to %d bytes. Please generate a strong secret using 'mvn ninjax:generateSecret'.",
                    APPLICATION_SECRET_KEY, MINIMUM_SECRET_LENGTH_IN_BYTES, decodedKey.length));
        }

        this.secretKeyForSessionSigning = new SecretKeySpec(decodedKey, 0, decodedKey.length, "HmacSHA256");

        this.sessionExpiry = ninjaProperties.getLong(SESSION_EXPIRY_KEY)
                .map(Duration::ofSeconds)
                .orElse(DEFAULT_SESSION_EXPIRY);
        if (!sessionExpiry.isPositive()) {
            throw new RuntimeException(String.format(
                    "'%s' in 'conf/application.conf' must be greater than 0, but is %d.",
                    SESSION_EXPIRY_KEY, sessionExpiry.getSeconds()));
        }
        this.sessionCookieSecure = ninjaProperties.getBoolean("application.session.cookie.secure")
                .orElse(true); // Default to true (secure) if not specified
        this.sessionCookieSameSite = extractSessionCookieSameSite(ninjaProperties, sessionCookieSecure);
    }

    private static SameSite extractSessionCookieSameSite(NinjaProperties ninjaProperties, boolean sessionCookieSecure) {
        // Lax keeps the session on normal top-level navigation, but not on cross-site POSTs (CSRF protection).
        SameSite sameSite = ninjaProperties.get(SESSION_COOKIE_SAME_SITE_KEY)
                .map(v -> SameSite.ofString(v).orElseThrow(() -> new RuntimeException(String.format(
                        "Invalid value '%s' for '%s' in 'conf/application.conf'. Allowed values are Strict, Lax or None.",
                        v, SESSION_COOKIE_SAME_SITE_KEY))))
                .orElse(SameSite.Lax);

        // Browsers reject cookies with SameSite=None that are not Secure. The session would silently not work.
        if (sameSite == SameSite.None && !sessionCookieSecure) {
            throw new RuntimeException(String.format(
                    "'%s=None' requires 'application.session.cookie.secure=true' in 'conf/application.conf'. Browsers reject SameSite=None cookies without the Secure flag.",
                    SESSION_COOKIE_SAME_SITE_KEY));
        }

        return sameSite;
    }

    public Optional<NinjaSession> extractSessionFromCookie(NinjaCookie ninjaSessionCookie) {

        try {
            Map<String, Object> claims = Jwt.verify(ninjaSessionCookie.value(), secretKeyForSessionSigning);
            Instant now = Instant.now();

            Optional<Instant> notBefore = numericDateClaim(claims, "nbf");
            if (notBefore.isPresent() && now.plus(CLOCK_SKEW_TOLERANCE).isBefore(notBefore.get())) {
                return Optional.empty();
            }

            // Sessions of NinjaX 0.7.0 and older have no "exp" if no expiry was configured. They expire after the
            // configured (or default) time since they were issued, instead of never.
            Optional<Instant> expiration = numericDateClaim(claims, "exp")
                    .or(() -> numericDateClaim(claims, "iat").map(issuedAt -> issuedAt.plus(sessionExpiry)));
            if (expiration.isEmpty() || now.isAfter(expiration.get())) {
                return Optional.empty();
            }

            // The dates belong to the cookie, not to the session. A session sent again gets fresh ones.
            Map<String, String> sessionMap = new HashMap<>();
            for (var e : claims.entrySet()) {
                if (!NinjaSession.RESERVED_KEYS.contains(e.getKey())) {
                    sessionMap.put(e.getKey(), e.getValue().toString());
                }
            }
            var ninjaSession = new NinjaSession(sessionMap);

            return Optional.of(ninjaSession);
        } catch (Exception e) {
            logger.log(Level.FINE, "Opsi. Error parsing Ninja Session. I am ignoring this session.", e);
            return Optional.empty();
        }

    }

    /**
     * JWT dates ("nbf", "exp") are whole seconds since the epoch (RFC 7519, 2).
     * Anything else (strings, fractions) is rejected instead of guessing what was meant.
     */
    private static Optional<Instant> numericDateClaim(Map<String, Object> claims, String name) {
        return switch (claims.get(name)) {
            case null -> Optional.empty();
            case Integer seconds -> Optional.of(Instant.ofEpochSecond(seconds));
            case Long seconds -> Optional.of(Instant.ofEpochSecond(seconds));
            default -> throw new JwtException("Claim '" + name + "' must be an integer number of seconds");
        };
    }

    public NinjaCookie createCookieToRemoveNinjaSession() {
        int removeSessionMaxAge = 0;
        return sessionCookie("", removeSessionMaxAge);
    }

    private NinjaCookie sessionCookie(String value, int maxAge) {
        return new NinjaCookie(
                NINJA_SESSION_COOKIE_NAME,
                value,
                Optional.empty(),
                maxAge,
                Optional.of(NINJA_SESSION_PATH),
                Secure.ofBoolean(sessionCookieSecure),
                HttpOnly.Yes,
                Optional.of(sessionCookieSameSite));
    }

    /**
     * @throws IllegalStateException if the session is too large to be stored in a cookie and read back
     */
    public NinjaCookie createCookieWithInformationOfNinjaSession(NinjaSession ninjaSession) {
        Instant now = Instant.now();

        // Dates are stored as seconds since the epoch (JWT standard). A fresh expiry every time: sliding expiry.
        Map<String, Object> claims = new HashMap<>(ninjaSession.keyValueStore());
        claims.put("nbf", now.getEpochSecond());
        claims.put("iat", now.getEpochSecond());
        claims.put("exp", now.plus(sessionExpiry).getEpochSecond());

        String jws = Jwt.sign(claims, secretKeyForSessionSigning);
        requireReadableAsCookie(jws);

        int maxAge = (int) Math.min(sessionExpiry.getSeconds(), Integer.MAX_VALUE);
        return sessionCookie(jws, maxAge);
    }

    /**
     * Fails right away if the browser would drop the cookie or the next request could not read it (e.g. a value
     * longer than the JWT parser accepts). Otherwise the user would silently lose the session.
     */
    private void requireReadableAsCookie(String jws) {
        if (jws.length() > MAX_SESSION_COOKIE_VALUE_CHARS) {
            throw new IllegalStateException("The session is too large for a cookie (" + jws.length()
                    + " characters, at most " + MAX_SESSION_COOKIE_VALUE_CHARS + "). Browsers drop larger cookies."
                    + " Store less in the session, e.g. an id instead of whole objects.");
        }
        try {
            Jwt.verify(jws, secretKeyForSessionSigning);
        } catch (JwtException e) {
            throw new IllegalStateException("The session could not be read back (" + e.getMessage()
                    + "). Store less in the session, e.g. shorter values.", e);
        }
    }

}
