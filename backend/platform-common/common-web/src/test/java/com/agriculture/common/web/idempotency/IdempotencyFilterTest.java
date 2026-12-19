package com.agriculture.common.web.idempotency;

import com.agriculture.common.core.IdentityHeaders;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyFilterTest {

    private InMemoryIdempotencyStore store;
    private RequestMappingHandlerMapping handlerMapping;
    private IdempotencyFilter filter;

    @BeforeEach
    void setUp() throws Exception {
        store = new InMemoryIdempotencyStore();
        HandlerMethod handlerMethod = new HandlerMethod(
                new SampleEndpoint(),
                SampleEndpoint.class.getDeclaredMethod("createPlot")
        );
        handlerMapping = new RequestMappingHandlerMapping() {
            @Override
            protected HandlerMethod getHandlerInternal(HttpServletRequest request) {
                return handlerMethod;
            }
        };
        filter = new IdempotencyFilter(store, handlerMapping, "crop-service");
    }

    @Test
    void cachesFirstExecutionAndReplaysWithSameKeyAndBody() throws Exception {
        AtomicInteger executions = new AtomicInteger(0);
        FilterChain chain = (req, res) -> {
            executions.incrementAndGet();
            req.getInputStream().readAllBytes();
            ((HttpServletResponse) res).setStatus(201);
            res.setContentType("application/json");
            res.getWriter().write("{\"id\":10}");
        };

        MockHttpServletRequest firstReq = new MockHttpServletRequest("POST", "/api/crops/plots");
        firstReq.addHeader(IdentityHeaders.USER_ID, "42");
        firstReq.addHeader(IdentityHeaders.IDEMPOTENCY_KEY, "key-1");
        firstReq.setContent("{\"name\":\"Plot A\"}".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse firstRes = new MockHttpServletResponse();

        filter.doFilter(firstReq, firstRes, chain);

        assertThat(firstRes.getStatus()).isEqualTo(201);
        assertThat(firstRes.getContentAsString()).isEqualTo("{\"id\":10}");
        assertThat(executions.get()).isEqualTo(1);

        MockHttpServletRequest secondReq = new MockHttpServletRequest("POST", "/api/crops/plots");
        secondReq.addHeader(IdentityHeaders.USER_ID, "42");
        secondReq.addHeader(IdentityHeaders.IDEMPOTENCY_KEY, "key-1");
        secondReq.setContent("{\"name\":\"Plot A\"}".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse secondRes = new MockHttpServletResponse();

        filter.doFilter(secondReq, secondRes, chain);

        assertThat(secondRes.getStatus()).isEqualTo(201);
        assertThat(secondRes.getHeader("Idempotency-Replayed")).isEqualTo("true");
        assertThat(secondRes.getContentAsString()).isEqualTo("{\"id\":10}");
        assertThat(executions.get()).isEqualTo(1);
    }

    @Test
    void returns409WhenSameKeyReusedWithDifferentPayload() throws Exception {
        FilterChain chain = (req, res) -> {
            req.getInputStream().readAllBytes();
            ((HttpServletResponse) res).setStatus(201);
            res.getWriter().write("{\"id\":10}");
        };

        MockHttpServletRequest firstReq = new MockHttpServletRequest("POST", "/api/crops/plots");
        firstReq.addHeader(IdentityHeaders.USER_ID, "42");
        firstReq.addHeader(IdentityHeaders.IDEMPOTENCY_KEY, "key-2");
        firstReq.setContent("{\"name\":\"Plot A\"}".getBytes(StandardCharsets.UTF_8));
        filter.doFilter(firstReq, new MockHttpServletResponse(), chain);

        MockHttpServletRequest secondReq = new MockHttpServletRequest("POST", "/api/crops/plots");
        secondReq.addHeader(IdentityHeaders.USER_ID, "42");
        secondReq.addHeader(IdentityHeaders.IDEMPOTENCY_KEY, "key-2");
        secondReq.setContent("{\"name\":\"Plot B\"}".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse secondRes = new MockHttpServletResponse();

        filter.doFilter(secondReq, secondRes, chain);

        assertThat(secondRes.getStatus()).isEqualTo(409);
    }

    @Test
    void releasesLockWhenDownstreamReturns500() throws Exception {
        FilterChain failingChain = (req, res) -> {
            req.getInputStream().readAllBytes();
            ((HttpServletResponse) res).setStatus(500);
        };

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/crops/plots");
        req.addHeader(IdentityHeaders.USER_ID, "42");
        req.addHeader(IdentityHeaders.IDEMPOTENCY_KEY, "key-500");
        req.setContent("{}".getBytes(StandardCharsets.UTF_8));

        filter.doFilter(req, new MockHttpServletResponse(), failingChain);

        assertThat(store.find("idem:crop-service:42:POST:/api/crops/plots:key-500")).isEmpty();
    }

    static class SampleEndpoint {
        @Idempotent
        public void createPlot() {
        }
    }

    static class InMemoryIdempotencyStore implements IdempotencyStore {
        private final Map<String, IdempotencyRecord> map = new ConcurrentHashMap<>();

        @Override
        public boolean tryAcquire(String key, String requestHash, Duration ttl) {
            return map.putIfAbsent(key, new IdempotencyRecord(
                    IdempotencyStatus.IN_PROGRESS, requestHash, 0, null, null)) == null;
        }

        @Override
        public Optional<IdempotencyRecord> find(String key) {
            return Optional.ofNullable(map.get(key));
        }

        @Override
        public void saveCompleted(String key, IdempotencyRecord record, Duration ttl) {
            map.put(key, record);
        }

        @Override
        public void release(String key) {
            map.remove(key);
        }
    }
}
