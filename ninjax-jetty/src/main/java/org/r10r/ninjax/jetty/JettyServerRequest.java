package org.r10r.ninjax.jetty;

import jakarta.servlet.MultipartConfigElement;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.r10r.ninjax.core.FileItem;
import org.r10r.ninjax.core.NinjaCookie;
import org.r10r.ninjax.core.PayloadTooLargeException;
import org.r10r.ninjax.core.Request;
import org.r10r.ninjax.core.server.LimitedInputStream;
import org.r10r.ninjax.core.server.ServerRequest;
import org.r10r.ninjax.jetty.NinjaJetty.NinjaJettyHelper;

/**
 * A request of Jetty, as the NinjaRequestHandler sees it.
 */
final class JettyServerRequest implements ServerRequest {

    private final HttpServletRequest httpServletRequest;
    private final long maxUploadBytes;

    // created on first use, then the same stream for every call, so its byte count is never reset
    private Optional<InputStream> limitedBody = Optional.empty();

    JettyServerRequest(HttpServletRequest httpServletRequest, long maxUploadBytes) {
        this.httpServletRequest = httpServletRequest;
        this.maxUploadBytes = maxUploadBytes;
    }

    @Override
    public String httpMethod() {
        return httpServletRequest.getMethod();
    }

    @Override
    public String rawPath() {
        return httpServletRequest.getRequestURI();
    }

    @Override
    public Request.Headers headers() {
        return NinjaJettyHelper.extractHeaders(httpServletRequest);
    }

    @Override
    public List<NinjaCookie> cookies() {
        if (httpServletRequest.getCookies() == null) {
            return List.of();
        }
        return Arrays.stream(httpServletRequest.getCookies())
                .map(NinjaJettyHelper::convertServletCookieToNinjaCookie)
                .toList();
    }

    @Override
    public Body readBody() throws IOException {
        if (httpServletRequest.getContentLengthLong() > maxUploadBytes) {
            throw new PayloadTooLargeException("Content-Length " + httpServletRequest.getContentLengthLong()
                    + " exceeds maxUploadBytes=" + maxUploadBytes);
        }
        if (isMultipart()) {
            // Must be set before the parameters are read. Without explicit limits Jetty accepts uploads of any
            // size, which lets a client fill up the temp directory. These limits also cover chunked uploads that
            // don't send a Content-Length.
            httpServletRequest.setAttribute("org.eclipse.jetty.multipartConfig", new MultipartConfigElement(
                    System.getProperty("java.io.tmpdir"), maxUploadBytes, maxUploadBytes, 0));
        }
        return new Body(
                NinjaJettyHelper.toParameters(httpServletRequest.getParameterMap()),
                this::limitedBody,
                this::files);
    }

    private boolean isMultipart() {
        String contentType = httpServletRequest.getContentType();
        return contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("multipart/");
    }

    private InputStream limitedBody() {
        if (limitedBody.isEmpty()) {
            try {
                limitedBody = Optional.of(new LimitedInputStream(httpServletRequest.getInputStream(), maxUploadBytes));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return limitedBody.get();
    }

    private List<FileItem> files(String fieldName) {
        if (!isMultipart()) {
            return List.of();
        }
        try {
            List<FileItem> files = new ArrayList<>();
            for (Part part : httpServletRequest.getParts()) {
                if (part.getName().equals(fieldName)) {
                    files.add(new FileItem(
                            part.getSubmittedFileName(), part.getContentType(), part.getSize(), part.getInputStream()));
                }
            }
            return files;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (ServletException e) {
            throw new IllegalStateException("Could not read the uploaded files", e);
        }
    }
}
