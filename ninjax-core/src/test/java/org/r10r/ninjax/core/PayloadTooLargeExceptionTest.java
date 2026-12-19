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

import java.io.IOException;
import java.io.UncheckedIOException;
import org.junit.jupiter.api.Test;

class PayloadTooLargeExceptionTest {

    @Test
    void isCauseOf_theExceptionItself_returnsTrue() {
        // given
        var tooLarge = new PayloadTooLargeException("too large");

        // when / then
        assertThat(PayloadTooLargeException.isCauseOf(tooLarge)).isTrue();
    }

    @Test
    void isCauseOf_wrappedException_returnsTrue() {
        // given the exception wrapped the way a controller has to (unchecked, several levels deep)
        var wrapped = new RuntimeException("controller failed",
                new UncheckedIOException(new PayloadTooLargeException("too large")));

        // when / then
        assertThat(PayloadTooLargeException.isCauseOf(wrapped)).isTrue();
    }

    @Test
    void isCauseOf_unrelatedExceptionOrNull_returnsFalse() {
        // given
        var unrelated = new IllegalStateException("boom", new IOException("disk full"));

        // when / then
        assertThat(PayloadTooLargeException.isCauseOf(unrelated)).isFalse();
        assertThat(PayloadTooLargeException.isCauseOf(null)).isFalse();
    }

    @Test
    void isCauseOf_cyclicCauseChain_terminates() {
        // given two exceptions that are each other's cause
        var first = new RuntimeException("first");
        var second = new RuntimeException("second", first);
        first.initCause(second);

        // when / then it does not loop forever
        assertThat(PayloadTooLargeException.isCauseOf(first)).isFalse();
    }
}
