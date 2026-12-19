package com.agriculture.common.web.security;

import com.agriculture.common.core.AuthenticatedUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurrentUserArgumentResolverTest {

    private final CurrentUserArgumentResolver resolver = new CurrentUserArgumentResolver();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void supportsCurrentUserAnnotatedAuthenticatedUserParameter() throws Exception {
        Method method = DummyController.class.getDeclaredMethod("requiredUser", AuthenticatedUser.class);
        MethodParameter parameter = new MethodParameter(method, 0);

        assertThat(resolver.supportsParameter(parameter)).isTrue();
    }

    @Test
    void resolvesAuthenticatedUserFromSecurityContext() throws Exception {
        AuthenticatedUser expected = new AuthenticatedUser(7L, "farmer", Set.of("ROLE_USER"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(expected, null, List.of()));

        Method method = DummyController.class.getDeclaredMethod("requiredUser", AuthenticatedUser.class);
        MethodParameter parameter = new MethodParameter(method, 0);

        Object resolved = resolver.resolveArgument(parameter, null, null, null);
        assertThat(resolved).isEqualTo(expected);
    }

    @Test
    void throwsAccessDeniedWhenUnauthenticatedAndRequired() throws Exception {
        Method method = DummyController.class.getDeclaredMethod("requiredUser", AuthenticatedUser.class);
        MethodParameter parameter = new MethodParameter(method, 0);

        assertThatThrownBy(() -> resolver.resolveArgument(parameter, null, null, null))
                .isInstanceOf(AccessDeniedException.class);
    }

    static class DummyController {
        void requiredUser(@CurrentUser AuthenticatedUser user) {
        }
    }
}
