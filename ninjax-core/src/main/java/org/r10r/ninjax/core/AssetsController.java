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

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.zip.CRC32;

/**
 * Serves the files in the "assets" folder of the classpath, e.g. src/main/resources/assets.
 *
 * <pre>
 * router.GET("/assets/{fileName: .*}").with(assetsController::serveStatic);
 * router.GET("/favicon.ico").with(assetsController::serveStatic);
 * </pre>
 *
 * Only files inside the assets folder are served: paths with "..", backslashes or NUL characters are answered
 * with 404, and so are folders.
 *
 * Every file gets an ETag computed from its content and "Cache-Control: no-cache": browsers keep the file, but ask
 * on every use whether it changed. If it did not, the answer is a 304 without body. The ETag of a file in a folder
 * (exec:java, ninjax:run, IDE) is computed again when the file changes; files in a JAR can't change.
 */
public class AssetsController {

    private static final Logger logger = Logger.getLogger(AssetsController.class.getName());

    private static final String FILENAME_PATH_PARAM = "fileName";
    private static final String BASE_DIR = "assets";

    private static final String CACHE_CONTROL = "no-cache";

    // File types the JDK does not know: URLConnection.guessContentTypeFromName returns null for them.
    private static final Map<String, String> MIME_TYPES_UNKNOWN_TO_THE_JDK = Map.of(
            "mjs", "text/javascript",
            "map", "application/json",
            "webmanifest", "application/manifest+json",
            "ico", "image/x-icon",
            "avif", "image/avif",
            "woff", "font/woff",
            "woff2", "font/woff2",
            "ttf", "font/ttf",
            "otf", "font/otf");

    // ETag per resource name, together with the last modified time of the file it was computed from.
    // Only existing resources are added, so the map can't grow beyond the number of asset files.
    private final Map<String, CachedEtag> etagCache = new ConcurrentHashMap<>();

    private record CachedEtag(long lastModified, String etag) {
    }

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

        Optional<URL> resource = Optional.ofNullable(getClass().getResource(resourceName.get()));
        if (resource.isEmpty() || isFolder(resource.get())) {
            logger.log(Level.FINE, "Static resource not found: {0}", resourceName.get());
            return Result.builder().notFound().build();
        }

        String etag = etagOf(resourceName.get(), resource.get());
        String mimeType = mimeTypeOf(resourceName.get());

        if (matchesIfNoneMatch(request.getHeaders().getAll("If-None-Match"), etag)) {
            return Result.builder()
                    .status(Result.SC_304_NOT_MODIFIED)
                    .contentType(mimeType)
                    .addHeader("ETag", etag)
                    .addHeader("Cache-Control", CACHE_CONTROL)
                    .build();
        }

        return Result.builder()
                .ok()
                .contentType(mimeType)
                .addHeader("ETag", etag)
                .addHeader("Cache-Control", CACHE_CONTROL)
                .stream(out -> {
                    try (InputStream in = resource.get().openStream()) {
                        in.transferTo(out);
                    }
                })
                .build();
    }

    /**
     * The classloader returns folders as well: in a folder of the classpath as a listing of the file names, in a
     * JAR as an empty entry.
     */
    static boolean isFolder(URL resource) {
        Optional<Path> file = fileOf(resource);
        if (file.isPresent()) {
            return Files.isDirectory(file.get());
        }
        try {
            return resource.openConnection() instanceof JarURLConnection jar && jar.getJarEntry().isDirectory();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read static resource " + resource, e);
        }
    }

    /**
     * @return the file of a resource in a folder of the classpath, empty for a resource in a JAR
     */
    private static Optional<Path> fileOf(URL resource) {
        if (!"file".equals(resource.getProtocol())) {
            return Optional.empty();
        }
        try {
            return Optional.of(Path.of(resource.toURI()));
        } catch (URISyntaxException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private String etagOf(String resourceName, URL resource) {
        Optional<Path> file = fileOf(resource);
        try {
            // 0 for a JAR: its content can't change while the app runs, so the ETag is computed once
            long lastModified = file.isPresent() ? Files.getLastModifiedTime(file.get()).toMillis() : 0;
            Optional<CachedEtag> cached = Optional.ofNullable(etagCache.get(resourceName))
                    .filter(entry -> entry.lastModified() == lastModified);
            if (cached.isPresent()) {
                return cached.get().etag();
            }
            String etag = computeEtag(resource);
            etagCache.put(resourceName, new CachedEtag(lastModified, etag));
            return etag;
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read static resource " + resourceName, e);
        }
    }

    /**
     * The ETag is the length and CRC32 of the content, e.g. "1f-4a17b156". It only depends on the content, so it is
     * the same on every server instance and after a redeploy without changes.
     */
    static String computeEtag(URL resource) throws IOException {
        CRC32 crc = new CRC32();
        long length = 0;
        byte[] buffer = new byte[8192];
        try (InputStream in = resource.openStream()) {
            for (int read = in.read(buffer); read != -1; read = in.read(buffer)) {
                crc.update(buffer, 0, read);
                length += read;
            }
        }
        return "\"" + Long.toHexString(length) + "-" + Long.toHexString(crc.getValue()) + "\"";
    }

    /**
     * True if one of the If-None-Match headers contains the ETag, or is "*". Values are comma separated lists and
     * are compared weakly (RFC 9110), so W/"1f-4a17b156" matches "1f-4a17b156".
     */
    static boolean matchesIfNoneMatch(List<String> ifNoneMatchHeaders, String etag) {
        for (String header : ifNoneMatchHeaders) {
            for (String value : header.split(",")) {
                String tag = value.trim();
                if (tag.startsWith("W/")) {
                    tag = tag.substring(2);
                }
                if (tag.equals("*") || tag.equals(etag)) {
                    return true;
                }
            }
        }
        return false;
    }

    static String mimeTypeOf(String resourceName) {
        String fileName = resourceName.substring(resourceName.lastIndexOf('/') + 1);
        int dot = fileName.lastIndexOf('.');
        String extension = dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        return Optional.ofNullable(MIME_TYPES_UNKNOWN_TO_THE_JDK.get(extension))
                .or(() -> Optional.ofNullable(URLConnection.guessContentTypeFromName(fileName)))
                .orElse("application/octet-stream");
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
