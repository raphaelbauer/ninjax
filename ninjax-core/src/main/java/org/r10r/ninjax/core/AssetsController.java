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

import java.io.InputStream;
import java.net.URLConnection;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Serves the files in the "assets" folder of the classpath, e.g. src/main/resources/assets.
 *
 * <pre>
 * router.GET("/assets/{fileName: .*}").with(assetsController::serveStatic);
 * router.GET("/favicon.ico").with(assetsController::serveStatic);
 * </pre>
 *
 * Only files inside the assets folder are served: paths with "..", backslashes or NUL characters are answered
 * with 404.
 */
public class AssetsController {

    private static final Logger logger = Logger.getLogger(AssetsController.class.getName());

    private static final String FILENAME_PATH_PARAM = "fileName";
    private static final String BASE_DIR = "assets";

    public Result serveStatic(Request request) {
        String requestedPath = request.getPathParameter(FILENAME_PATH_PARAM)
                .or(() -> Request.decodePath(request.getRequestPath()))
                .orElse("");

        Optional<String> resourceName = toResourceName(requestedPath);
        if (resourceName.isEmpty()) {
            // a client error, logged at FINE only, so such requests can't flood the logs
            logger.log(Level.FINE, "Rejected static file request: {0}", requestedPath);
            return Result.builder().notFound().build();
        }

        InputStream resourceStream = getClass().getResourceAsStream(resourceName.get());
        if (resourceStream == null) {
            logger.log(Level.FINE, "Static resource not found: {0}", resourceName.get());
            return Result.builder().notFound().build();
        }

        String fileName = resourceName.get().substring(resourceName.get().lastIndexOf('/') + 1);
        String mimeType = Optional.ofNullable(URLConnection.guessContentTypeFromName(fileName))
                .orElse("application/octet-stream");

        return Result.builder()
                .ok()
                .contentType(mimeType)
                .stream(out -> {
                    try (InputStream in = resourceStream) {
                        in.transferTo(out);
                    }
                })
                .build();
    }

    /**
     * Turns a decoded request path like "/assets/css/app.css" or "css/app.css" into the classpath resource
     * "/assets/css/app.css".
     *
     * Works on the path as a string, not with java.nio.file.Path, so the result is the same on every OS.
     *
     * @return empty if the path is empty or could point outside the assets folder
     */
    static Optional<String> toResourceName(String requestedPath) {
        String path = requestedPath.startsWith("/") ? requestedPath.substring(1) : requestedPath;
        if (path.startsWith(BASE_DIR + "/")) {
            path = path.substring(BASE_DIR.length() + 1);
        }

        List<String> segments = new ArrayList<>();
        for (String segment : path.split("/")) {
            if (segment.isEmpty() || segment.equals(".")) {
                continue;
            }
            // ".." leaves the folder. A backslash must be rejected as well: the classloader may treat it as a
            // separator, so "..\conf\application.conf" would read conf/application.conf with application.secret.
            // NUL is never part of a valid file name.
            if (segment.equals("..") || segment.indexOf('\\') >= 0 || segment.indexOf('\0') >= 0) {
                return Optional.empty();
            }
            segments.add(segment);
        }

        if (segments.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of("/" + BASE_DIR + "/" + String.join("/", segments));
    }
}
