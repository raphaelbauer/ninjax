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
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.common.collect.Range;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.r10r.ninjax.core.jwt.Jwt;
import org.r10r.ninjax.core.jwt.JwtTest;
import org.r10r.ninjax.core.properties.NinjaProperties;

public class NinjaSessionConverterTest {

    private static String base64SecretOfLength(int numberOfBytes) {
        return Base64.getEncoder().encodeToString(new byte[numberOfBytes]);
    }

    @Test
    public void shouldRejectSecretShorterThan32Bytes() {
        // given
        NinjaProperties properties = new NinjaProperties(
                Map.of(NinjaSessionConverter.APPLICATION_SECRET_KEY, base64SecretOfLength(31)));

        // when
        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> new NinjaSessionConverter(properties));

        // then
        assertThat(exception.getMessage()).contains("too weak");
        assertThat(exception.getMessage()).contains("'mvn ninjax:generateSecret'");
    }

    @Test
    public void shouldRejectWeakChangemeDemoDefault() {
        // given
        NinjaProperties properties = new NinjaProperties(
                Map.of(NinjaSessionConverter.APPLICATION_SECRET_KEY, "changeme"));

        // when
        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> new NinjaSessionConverter(properties));

        // then
        assertThat(exception.getMessage()).contains("too weak");
    }

    @Test
    public void shouldAcceptSecretOfAtLeast32Bytes() {
        // given
        NinjaProperties properties = new NinjaProperties(
                Map.of(NinjaSessionConverter.APPLICATION_SECRET_KEY, base64SecretOfLength(32)));

        // when
        NinjaSessionConverter converter = new NinjaSessionConverter(properties);

        // then
        assertThat(converter).isNotNull();
    }

    @Test
    public void shouldFailWhenSecretIsMissing() {
        // given
        NinjaProperties properties = new NinjaProperties(Map.of());

        // when
        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> new NinjaSessionConverter(properties));

        // then
        assertThat(exception.getMessage()).contains("Missing key");
        assertThat(exception.getMessage()).contains("'mvn ninjax:generateSecret'");
    }

    @Test
    public void shouldExpireSessionAfter30DaysWhenNoExpiryIsConfigured() {
        // given
        NinjaSessionConverter converter = converterWithOldImplementationSecret();
        long thirtyDays = 30L * 24 * 60 * 60;

        // when
        NinjaCookie cookie = converter.createCookieWithInformationOfNinjaSession(new NinjaSession(Map.of("user", "bob")));

        // then the token itself expires, not only the cookie in the browser
        assertThat(cookie.maxAge()).isEqualTo((int) thirtyDays);
        long exp = ((Number) Jwt.verify(cookie.value(), oldImplementationKey()).get("exp")).longValue();
        long now = Instant.now().getEpochSecond();
        assertThat(exp).isIn(Range.closed(now + thirtyDays - 5, now + thirtyDays));
        assertThat(converter.extractSessionFromCookie(cookie).orElseThrow().get("user")).hasValue("bob");
    }

    @Test
    public void shouldRejectExpiryOfZeroSeconds() {
        // given
        NinjaProperties properties = propertiesWithValidSecretAnd(Map.of(
                "application.session.expire_time_in_seconds", "0"));

        // when
        RuntimeException exception = assertThrows(RuntimeException.class, () -> new NinjaSessionConverter(properties));

        // then
        assertThat(exception).hasMessageThat().contains("application.session.expire_time_in_seconds");
    }

    @Test
    public void shouldSetMaxAgeFromConfiguredExpiry() {
        // given
        NinjaSessionConverter converter = new NinjaSessionConverter(new NinjaProperties(Map.of(
                NinjaSessionConverter.APPLICATION_SECRET_KEY, base64SecretOfLength(32),
                "application.session.expire_time_in_seconds", "3600")));

        // when
        NinjaCookie cookie = converter.createCookieWithInformationOfNinjaSession(new NinjaSession(Map.of("user", "bob")));

        // then
        assertThat(cookie.maxAge()).isEqualTo(3600);
    }

    private static NinjaProperties propertiesWithValidSecretAnd(Map<String, String> additionalValues) {
        Map<String, String> values = new HashMap<>(additionalValues);
        values.put(NinjaSessionConverter.APPLICATION_SECRET_KEY, base64SecretOfLength(32));
        return new NinjaProperties(values);
    }

    @Test
    public void shouldDefaultSessionCookieToSameSiteLax() {
        // given
        NinjaSessionConverter converter = new NinjaSessionConverter(propertiesWithValidSecretAnd(Map.of()));

        // when
        NinjaCookie sessionCookie = converter.createCookieWithInformationOfNinjaSession(new NinjaSession(Map.of()));
        NinjaCookie removeSessionCookie = converter.createCookieToRemoveNinjaSession();

        // then
        assertThat(sessionCookie.sameSite()).hasValue(SameSite.Lax);
        assertThat(removeSessionCookie.sameSite()).hasValue(SameSite.Lax);
    }

    @Test
    public void shouldUseConfiguredSameSiteCaseInsensitively() {
        // given
        NinjaProperties properties = propertiesWithValidSecretAnd(
                Map.of("application.session.cookie.same_site", "strict"));
        NinjaSessionConverter converter = new NinjaSessionConverter(properties);

        // when
        NinjaCookie sessionCookie = converter.createCookieWithInformationOfNinjaSession(new NinjaSession(Map.of()));
        NinjaCookie removeSessionCookie = converter.createCookieToRemoveNinjaSession();

        // then
        assertThat(sessionCookie.sameSite()).hasValue(SameSite.Strict);
        assertThat(removeSessionCookie.sameSite()).hasValue(SameSite.Strict);
    }

    @Test
    public void shouldAllowSameSiteNoneWhenCookieIsSecure() {
        // given
        NinjaProperties properties = propertiesWithValidSecretAnd(Map.of(
                "application.session.cookie.same_site", "None",
                "application.session.cookie.secure", "true"));
        NinjaSessionConverter converter = new NinjaSessionConverter(properties);

        // when
        NinjaCookie sessionCookie = converter.createCookieWithInformationOfNinjaSession(new NinjaSession(Map.of()));

        // then
        assertThat(sessionCookie.sameSite()).hasValue(SameSite.None);
        assertThat(sessionCookie.secure()).isEqualTo(Secure.Yes);
    }

    @Test
    public void shouldRejectInvalidSameSiteValue() {
        // given
        NinjaProperties properties = propertiesWithValidSecretAnd(
                Map.of("application.session.cookie.same_site", "sometimes"));

        // when
        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> new NinjaSessionConverter(properties));

        // then
        assertThat(exception.getMessage()).contains("Invalid value 'sometimes'");
        assertThat(exception.getMessage()).contains("application.session.cookie.same_site");
    }

    @Test
    public void shouldRejectSameSiteNoneWithoutSecureCookie() {
        // given
        NinjaProperties properties = propertiesWithValidSecretAnd(Map.of(
                "application.session.cookie.same_site", "none",
                "application.session.cookie.secure", "false"));

        // when
        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> new NinjaSessionConverter(properties));

        // then
        assertThat(exception.getMessage()).contains("requires 'application.session.cookie.secure=true'");
    }

    private static NinjaSessionConverter converterWithOldImplementationSecret() {
        return new NinjaSessionConverter(new NinjaProperties(
                Map.of(NinjaSessionConverter.APPLICATION_SECRET_KEY, JwtTest.OLD_IMPLEMENTATION_SECRET)));
    }

    private static SecretKey oldImplementationKey() {
        return new SecretKeySpec(Base64.getDecoder().decode(JwtTest.OLD_IMPLEMENTATION_SECRET), "HmacSHA256");
    }

    private static NinjaCookie sessionCookie(String value) {
        return NinjaCookie.builder(NinjaSessionConverter.NINJA_SESSION_COOKIE_NAME, value).build();
    }

    @Test
    public void shouldRoundTripSession() {
        // given
        NinjaSessionConverter converter = converterWithOldImplementationSecret();
        NinjaSession session = new NinjaSession(Map.of("username", "alice"));

        // when
        NinjaCookie cookie = converter.createCookieWithInformationOfNinjaSession(session);
        Optional<NinjaSession> extracted = converter.extractSessionFromCookie(cookie);

        // then
        assertThat(extracted.isPresent()).isTrue();
        assertThat(extracted.get().keyValueStore()).containsExactly("username", "alice");
    }

    @Test
    public void shouldGiveSessionAFreshExpiryWhenItIsSentAgain() {
        // given a session that expires in one minute
        NinjaSessionConverter converter = new NinjaSessionConverter(new NinjaProperties(Map.of(
                NinjaSessionConverter.APPLICATION_SECRET_KEY, JwtTest.OLD_IMPLEMENTATION_SECRET,
                "application.session.expire_time_in_seconds", "3600")));
        long now = Instant.now().getEpochSecond();
        String token = Jwt.sign(Map.of("username", "alice", "exp", now + 60), oldImplementationKey());
        NinjaSession session = converter.extractSessionFromCookie(sessionCookie(token)).orElseThrow();

        // when a controller sends it again
        NinjaCookie cookie = converter.createCookieWithInformationOfNinjaSession(session.withValue("page", "2"));

        // then it expires one hour from now (sliding expiry)
        long exp = ((Number) Jwt.verify(cookie.value(), oldImplementationKey()).get("exp")).longValue();
        assertThat(exp).isIn(Range.closed(now + 3600, now + 3605));
    }

    @Test
    public void shouldAcceptSessionCookieCreatedByOldImplementation() {
        // given
        NinjaSessionConverter converter = converterWithOldImplementationSecret();

        // when
        Optional<NinjaSession> session = converter.extractSessionFromCookie(
                sessionCookie(JwtTest.OLD_IMPLEMENTATION_TOKEN));

        // then
        assertThat(session.isPresent()).isTrue();
        assertThat(session.get().get("username")).hasValue("alice");
        assertThat(session.get().get("note")).hasValue("say \"hi\"\nüñ");
        assertThat(session.get().get("exp")).isEmpty();
    }

    @Test
    public void shouldIgnoreSessionWithInvalidSignature() {
        // given
        NinjaSessionConverter converter = converterWithOldImplementationSecret();
        SecretKey otherKey = new SecretKeySpec("another-secret-of-32-bytes-long!".getBytes(), "HmacSHA256");
        String token = Jwt.sign(Map.of("username", "mallory"), otherKey);

        // when
        Optional<NinjaSession> session = converter.extractSessionFromCookie(sessionCookie(token));

        // then
        assertThat(session.isPresent()).isFalse();
    }

    @Test
    public void shouldIgnoreGarbageCookie() {
        // given
        NinjaSessionConverter converter = converterWithOldImplementationSecret();

        // when
        Optional<NinjaSession> session = converter.extractSessionFromCookie(sessionCookie("not-a-jwt"));

        // then
        assertThat(session.isPresent()).isFalse();
    }

    @Test
    public void shouldIgnoreExpiredSession() {
        // given
        NinjaSessionConverter converter = converterWithOldImplementationSecret();
        long oneMinuteAgo = Instant.now().minusSeconds(60).getEpochSecond();
        String token = Jwt.sign(Map.of("username", "alice", "exp", oneMinuteAgo), oldImplementationKey());

        // when
        Optional<NinjaSession> session = converter.extractSessionFromCookie(sessionCookie(token));

        // then
        assertThat(session.isPresent()).isFalse();
    }

    @Test
    public void shouldIgnoreSessionThatIsNotValidYet() {
        // given a session that becomes valid in two minutes, more than the clock skew tolerance
        NinjaSessionConverter converter = converterWithOldImplementationSecret();
        long inTwoMinutes = Instant.now().plusSeconds(120).getEpochSecond();
        String token = Jwt.sign(Map.of("username", "alice", "nbf", inTwoMinutes, "exp", 4102444800L), oldImplementationKey());

        // when
        Optional<NinjaSession> session = converter.extractSessionFromCookie(sessionCookie(token));

        // then
        assertThat(session.isPresent()).isFalse();
    }

    @Test
    public void shouldIgnoreSessionWithNonNumericExpiry() {
        // given
        NinjaSessionConverter converter = converterWithOldImplementationSecret();
        String token = Jwt.sign(Map.of("username", "alice", "exp", "4102444800"), oldImplementationKey());

        // when
        Optional<NinjaSession> session = converter.extractSessionFromCookie(sessionCookie(token));

        // then
        assertThat(session.isPresent()).isFalse();
    }

    @Test
    public void shouldIgnoreSessionWithNonIntegerExpiry() {
        // given
        NinjaSessionConverter converter = converterWithOldImplementationSecret();
        String token = Jwt.sign(Map.of("username", "alice", "exp", 4102444800.5), oldImplementationKey());

        // when
        Optional<NinjaSession> session = converter.extractSessionFromCookie(sessionCookie(token));

        // then
        assertThat(session.isPresent()).isFalse();
    }

    @Test
    public void shouldIgnoreSessionWithNonNumericNotBefore() {
        // given
        NinjaSessionConverter converter = converterWithOldImplementationSecret();
        String token = Jwt.sign(Map.of("username", "alice", "nbf", true, "exp", 4102444800L), oldImplementationKey());

        // when
        Optional<NinjaSession> session = converter.extractSessionFromCookie(sessionCookie(token));

        // then
        assertThat(session.isPresent()).isFalse();
    }

    @Test
    public void shouldAcceptSessionFromServerWhoseClockIsAhead() {
        // given a session issued by a server whose clock is 30 seconds ahead
        NinjaSessionConverter converter = converterWithOldImplementationSecret();
        long now = Instant.now().getEpochSecond();
        String token = Jwt.sign(Map.of("username", "alice", "nbf", now + 30, "iat", now + 30, "exp", now + 3600),
                oldImplementationKey());

        // when
        Optional<NinjaSession> session = converter.extractSessionFromCookie(sessionCookie(token));

        // then
        assertThat(session.isPresent()).isTrue();
    }

    @Test
    public void shouldExpireSessionWithoutExpiryOfOlderVersions_afterTheConfiguredTimeSinceIssuedAt() {
        // given sessions of NinjaX 0.7.0 without "exp", issued 31 days and 1 day ago
        NinjaSessionConverter converter = converterWithOldImplementationSecret();
        long now = Instant.now().getEpochSecond();
        long day = 24 * 60 * 60;
        String old = Jwt.sign(Map.of("username", "alice", "iat", now - 31 * day, "nbf", now - 31 * day),
                oldImplementationKey());
        String recent = Jwt.sign(Map.of("username", "alice", "iat", now - day, "nbf", now - day),
                oldImplementationKey());

        // when / then the default lifetime is 30 days
        assertThat(converter.extractSessionFromCookie(sessionCookie(old)).isPresent()).isFalse();
        assertThat(converter.extractSessionFromCookie(sessionCookie(recent)).isPresent()).isTrue();
    }

    @Test
    public void shouldIgnoreSessionWithoutAnyDate() {
        // given a token whose age can't be told
        NinjaSessionConverter converter = converterWithOldImplementationSecret();
        String token = Jwt.sign(Map.of("username", "alice"), oldImplementationKey());

        // when
        Optional<NinjaSession> session = converter.extractSessionFromCookie(sessionCookie(token));

        // then
        assertThat(session.isPresent()).isFalse();
    }

    @Test
    public void shouldFailWhenSessionIsTooLargeForACookie() {
        // given
        NinjaSessionConverter converter = converterWithOldImplementationSecret();
        NinjaSession session = new NinjaSession(Map.of("a", "x".repeat(1500), "b", "y".repeat(1500)));

        // when
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> converter.createCookieWithInformationOfNinjaSession(session));

        // then
        assertThat(exception).hasMessageThat().contains("too large for a cookie");
    }

    @Test
    public void shouldFailWhenSessionCouldNotBeReadBack() {
        // given a value that fits into a cookie, but is longer than the JWT parser accepts (2048 characters)
        NinjaSessionConverter converter = converterWithOldImplementationSecret();
        NinjaSession session = new NinjaSession(Map.of("a", "x".repeat(2100)));

        // when
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> converter.createCookieWithInformationOfNinjaSession(session));

        // then
        assertThat(exception).hasMessageThat().contains("could not be read back");
    }
}
