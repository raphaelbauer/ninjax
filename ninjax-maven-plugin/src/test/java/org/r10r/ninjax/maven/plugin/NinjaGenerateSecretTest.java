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
package org.r10r.ninjax.maven.plugin;

import static com.google.common.truth.Truth.assertThat;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.apache.maven.plugin.logging.Log;
import org.junit.jupiter.api.Test;

/**
 * Tests for NinjaGenerateSecret mojo.
 * Given a mojo, when executed, then it should log a generated secret key line.
 */
class NinjaGenerateSecretTest {

    @Test
    void givenSecretGeneration_whenExecute_thenLogsTwoLines() {
        // given
        List<String> captured = new ArrayList<>();
        Log logProxy = (Log) Proxy.newProxyInstance(
            Log.class.getClassLoader(),
            new Class<?>[]{Log.class},
            new InvocationHandler() {
                @Override public Object invoke(Object proxy, Method method, Object[] args) {
                    if (method.getName().equals("info") && args.length >= 1) {
                        captured.add(args[0] != null ? args[0].toString() : "null");
                    }
                    return null;
                }
            }
        );
        NinjaGenerateSecret mojo = new TestNinjaGenerateSecret(logProxy);

        // when
        mojo.execute();

        // then
        assertThat(captured).hasSize(2);
        assertThat(captured.get(0)).startsWith("Generated HS256 secret that is useful as '");
        assertThat(captured.get(1)).isNotEmpty();
    }

    /** Test subclass to inject a custom log instance. */
    private static class TestNinjaGenerateSecret extends NinjaGenerateSecret {
        private final Log log;
        TestNinjaGenerateSecret(Log log) { this.log = log; }
        @Override
        public Log getLog() { return log; }
    }
}
