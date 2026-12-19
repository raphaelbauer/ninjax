package org.r10r.ninjax.core;

/**
 * Runs before a controller method. Call chain.doFilter(request) to continue, or return a Result
 * to answer right away (e.g. a redirect to the login page).
 */
@FunctionalInterface
public interface NinjaFilter {
    Result doFilter(Request request, FilterChain chain);
}