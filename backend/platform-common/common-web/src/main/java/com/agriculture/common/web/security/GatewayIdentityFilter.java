package com.agriculture.common.web.security;

import com.agriculture.common.core.AuthenticatedUser;
import com.agriculture.common.core.IdentityHeaders;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Populates Spring SecurityContext from verified identity headers injected by API Gateway.
 */
public class GatewayIdentityFilter extends OncePerRequestFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(GatewayIdentityFilter.class);

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            String userIdHeader = request.getHeader(IdentityHeaders.USER_ID);
            if (userIdHeader != null && !userIdHeader.isBlank()) {
                try {
                    Long userId = Long.parseLong(userIdHeader.trim());
                    String username = request.getHeader(IdentityHeaders.USERNAME);
                    String rolesHeader = request.getHeader(IdentityHeaders.ROLES);

                    Set<String> roles = parseRoles(rolesHeader);
                    AuthenticatedUser principal = new AuthenticatedUser(
                            userId,
                            username != null ? username.trim() : "",
                            roles
                    );

                    var authorities = principal.roles().stream()
                            .map(SimpleGrantedAuthority::new)
                            .toList();

                    var authentication = new UsernamePasswordAuthenticationToken(principal, null, authorities);
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                } catch (NumberFormatException ex) {
                    LOGGER.warn("Ignoring invalid {} header value: {}", IdentityHeaders.USER_ID, userIdHeader);
                }
            }
        }

        filterChain.doFilter(request, response);
    }

    private static Set<String> parseRoles(String rolesHeader) {
        if (rolesHeader == null || rolesHeader.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(rolesHeader.split(","))
                .map(String::trim)
                .filter(role -> !role.isEmpty())
                .map(AuthenticatedUser::normalizeRole)
                .collect(Collectors.toUnmodifiableSet());
    }
}
