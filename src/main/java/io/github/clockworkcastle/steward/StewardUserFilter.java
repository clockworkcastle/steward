package io.github.clockworkcastle.steward;

import java.io.IOException;
import java.security.Principal;

import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Runs each request for its signed-in user (Steward.as, with the principal's name), so a pooled allowance's per-user
 * limit applies to their calls. A request with no signed-in user runs as the pool's. Spring-only: on with
 * {@code steward.pooled.user-from-principal: true}. The principal's name should be an id, not personal data.
 */
public class StewardUserFilter extends OncePerRequestFilter {

    /** Carries a request's checked exception out of Steward.as. */
    private static final class Carried extends RuntimeException {
        Carried(Exception e) {
            super(e);
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Principal user = request.getUserPrincipal();
        if (user == null) {
            chain.doFilter(request, response);
            return;
        }
        try {
            Steward.as(user.getName(), () -> {
                try {
                    chain.doFilter(request, response);
                } catch (IOException | ServletException e) {
                    throw new Carried(e);
                }
                return null;
            });
        } catch (Carried c) {
            if (c.getCause() instanceof IOException io) {
                throw io;
            }
            throw (ServletException) c.getCause();
        }
    }
}
