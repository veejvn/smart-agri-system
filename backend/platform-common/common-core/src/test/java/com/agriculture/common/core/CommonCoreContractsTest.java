package com.agriculture.common.core;

import com.agriculture.common.core.exception.BusinessValidationException;
import com.agriculture.common.core.exception.ConflictException;
import com.agriculture.common.core.exception.ForbiddenException;
import com.agriculture.common.core.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CommonCoreContractsTest {

    @Test
    void authenticatedUserNormalizesRolesAndChecksAdmin() {
        AuthenticatedUser user = new AuthenticatedUser(42L, "alice", Set.of("USER", "ROLE_ADMIN"));

        assertThat(user.hasRole("USER")).isTrue();
        assertThat(user.hasRole("ROLE_USER")).isTrue();
        assertThat(user.hasRole("ADMIN")).isTrue();
        assertThat(user.isAdmin()).isTrue();
        assertThat(user.hasRole("EXPERT")).isFalse();
    }

    @Test
    void pageResponseClampsSizeAndComputesPaginationMetadata() {
        assertThat(PageResponse.clampPageSize(0)).isEqualTo(PageResponse.DEFAULT_PAGE_SIZE);
        assertThat(PageResponse.clampPageSize(500)).isEqualTo(PageResponse.MAX_PAGE_SIZE);
        assertThat(PageResponse.clampPageSize(15)).isEqualTo(15);

        PageResponse<String> page = PageResponse.of(List.of("a", "b"), 0, 2, 5);
        assertThat(page.totalPages()).isEqualTo(3);
        assertThat(page.hasNext()).isTrue();

        PageResponse<String> lastPage = PageResponse.of(List.of("e"), 2, 2, 5);
        assertThat(lastPage.hasNext()).isFalse();
    }

    @Test
    void domainEventGeneratesIdAndTimestamp() {
        DomainEvent<String> event = DomainEvent.create("CROP_LOG_CREATED", 1, "trace-123", "payload");

        assertThat(event.eventId()).isNotBlank();
        assertThat(event.eventType()).isEqualTo("CROP_LOG_CREATED");
        assertThat(event.schemaVersion()).isEqualTo(1);
        assertThat(event.traceId()).isEqualTo("trace-123");
        assertThat(event.occurredAt()).isNotNull();
        assertThat(event.payload()).isEqualTo("payload");
    }

    @Test
    void domainExceptionsCarryExpectedStatusAndCodes() {
        assertThat(new BusinessValidationException("bad input").getStatus()).isEqualTo(400);
        assertThat(new ForbiddenException("denied").getStatus()).isEqualTo(403);
        assertThat(new ResourceNotFoundException("missing").getStatus()).isEqualTo(404);
        assertThat(new ConflictException("stale").getStatus()).isEqualTo(409);
    }
}
