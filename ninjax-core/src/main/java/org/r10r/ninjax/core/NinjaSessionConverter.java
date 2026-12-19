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

public class NinjaSessionConverter {

    private static final Logger logger = Logger.getLogger(NinjaSessionConverter.class.getName());

    public static final String NINJA_SESSION_COOKIE_NAME = "NINJA_SESSION";
    /**
     * The property with the Base64 encoded key that signs the session, e.g. created with 'mvn ninjax:generateSecret'.
     */
    public static final String APPLICATION_SECRET_KEY = "application.secret";
    private static final String NINJA_SESSION_PATH = "/";
    private static final int BROWSER_SESSION_COOKIE_MAX_AGE = -1;
    private static final String SESSION_COOKIE_SAME_SITE_KEY = "application.session.cookie.same_site";
    
    
    private final Optional<Long> sessionExpiryTimeInSeconds;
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

        this.sessionExpiryTimeInSeconds = ninjaProperties.get("application.session.expire_time_in_seconds").map(v -> Long.valueOf(v));
        this.sessionCookieSecure = ninjaProperties.get("application.session.cookie.secure")
                .map(v -> Boolean.parseBoolean(v))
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
            if (notBefore.isPresent() && now.isBefore(notBefore.get())) {
                return Optional.empty();
            }

            Optional<Instant> expiration = numericDateClaim(claims, "exp");
            if (expiration.isPresent() && now.isAfter(expiration.get())) {
                return Optional.empty();
            }

            Map<String, String> sessionMap = new HashMap<>();
            for (var e : claims.entrySet()) {
                sessionMap.put(e.getKey(), e.getValue().toString());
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
        int REMOVE_SESSION_MAX_AGE = 0;
        var cookie = new NinjaCookie(
                NINJA_SESSION_COOKIE_NAME,
                "",
                Optional.empty(),
                REMOVE_SESSION_MAX_AGE,
                Optional.of(NINJA_SESSION_PATH),
                sessionCookieSecure ? Secure.Yes : Secure.No,
                HttpOnly.Yes,
                Optional.of(sessionCookieSameSite));

        return cookie;
    }

    public NinjaCookie createCookieWithInformationOfNinjaSession(NinjaSession ninjaSession) {

        // some setup
        Instant now = Instant.now();

        Optional<Instant> expiryInstant = Optional.empty();

        if (ninjaSession.get("exp").isPresent()) {
            expiryInstant = Optional.of(Instant.ofEpochSecond(Long.parseLong(ninjaSession.get("exp").get())));
        }

        if (expiryInstant.isEmpty() && sessionExpiryTimeInSeconds.isPresent()) {
            expiryInstant = Optional.of(now.plusSeconds(sessionExpiryTimeInSeconds.get()));
        }

        // build jwt. Dates are stored as seconds since the epoch (JWT standard).
        Map<String, Object> claims = new HashMap<>(ninjaSession.keyValueStore());
        claims.put("nbf", now.getEpochSecond());
        claims.put("iat", now.getEpochSecond());
        expiryInstant.ifPresent(i -> claims.put("exp", i.getEpochSecond()));

        String jws = Jwt.sign(claims, secretKeyForSessionSigning);

        // Max-Age=0 tells the browser to delete the cookie right away, so a cookie without expiry
        // must use -1 (no Max-Age attribute at all). The browser then keeps it until it is closed.
        // An expiry that already passed becomes 0, so the stale cookie gets deleted.
        var maxAge = expiryInstant.map(i -> (int) Math.clamp(Duration.between(now, i).getSeconds(), 0, Integer.MAX_VALUE))
                .orElse(BROWSER_SESSION_COOKIE_MAX_AGE);

        //build cookie from jwt
        var cookie = new NinjaCookie(
                NINJA_SESSION_COOKIE_NAME,
                jws,
                Optional.empty(),
                maxAge,
                Optional.of(NINJA_SESSION_PATH),
                sessionCookieSecure ? Secure.Yes : Secure.No,
                HttpOnly.Yes,
                Optional.of(sessionCookieSameSite));

        return cookie;
    }

}
