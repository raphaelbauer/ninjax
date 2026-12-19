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


import java.security.SecureRandom;
import java.util.Base64;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.r10r.ninjax.core.NinjaSessionConverter;

@Mojo(name = "generateSecret", defaultPhase = LifecyclePhase.NONE, threadSafe = true)
public class NinjaGenerateSecret extends AbstractMojo {

    @Override
    public void execute() {
        try {
            byte[] keyBytes = new byte[32]; // 32 bytes = 256-bit for HS256
            new SecureRandom().nextBytes(keyBytes);

            String secretString = Base64.getEncoder().encodeToString(keyBytes);

            getLog().info("Generated HS256 secret that is useful as '" + NinjaSessionConverter.APPLICATION_SECRET_KEY + "':");
            getLog().info(secretString);
        } catch (Exception e) {
            getLog().error("Failed to generate HS256 secret", e);
        }
    }
}