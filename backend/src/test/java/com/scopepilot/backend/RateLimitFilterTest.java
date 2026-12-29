package com.scopepilot.backend;

import com.scopepilot.backend.config.RateLimitFilter;
import com.scopepilot.backend.exceptions.GlobalExceptionHandler;
import com.scopepilot.backend.exceptions.ResourceNotFoundException;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class RateLimitAndErrorSafetyTest {

    @Test
    void rateLimiterBlocksExcessiveExpensiveCallsWith429AndSkipsCheapGets() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        Clock fixed = Clock.fixed(Instant.parse("2026-12-29T12:00:00Z"), ZoneId.of("UTC"));
        RateLimitFilter filter = new RateLimitFilter(true, 2, mapper, fixed);
        FilterChain chain = mock(FilterChain.class);

        MockHttpServletRequest runReq1 = new MockHttpServletRequest("POST", "/api/v1/projects/1/runs");
        runReq1.setRemoteAddr("203.0.113.10");
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        filter.doFilter(runReq1, res1, chain);

        MockHttpServletRequest runReq2 = new MockHttpServletRequest("POST", "/api/v1/projects/1/runs");
        runReq2.setRemoteAddr("203.0.113.10");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilter(runReq2, res2, chain);

        MockHttpServletRequest runReq3 = new MockHttpServletRequest("POST", "/api/v1/projects/1/runs");
        runReq3.setRemoteAddr("203.0.113.10");
        MockHttpServletResponse res3 = new MockHttpServletResponse();
        filter.doFilter(runReq3, res3, chain);

        verify(chain, times(2)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        assertThat(res3.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(res3.getHeader("Retry-After")).isEqualTo("60");
        var body = mapper.readTree(res3.getContentAsString());
        assertThat(body.path("status").asInt()).isEqualTo(429);
        assertThat(body.path("path").asText()).isEqualTo("/api/v1/projects/1/runs");

        // GET requests are not rate-limited
        MockHttpServletRequest getReq = new MockHttpServletRequest("GET", "/api/v1/projects");
        MockHttpServletResponse getRes = new MockHttpServletResponse();
        filter.doFilter(getReq, getRes, chain);
        verify(chain, times(3)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void globalExceptionHandlerReturnsConsistentSafeJsonWithoutStackTraces() {
        var handler = new GlobalExceptionHandler();
        var req = new MockHttpServletRequest("GET", "/api/v1/projects/999");

        var notFound = handler.handleNotFound(new ResourceNotFoundException("Project not found: 999"), req);
        assertThat(notFound.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(notFound.getBody().status()).isEqualTo(404);
        assertThat(notFound.getBody().error()).isEqualTo("Not Found");
        assertThat(notFound.getBody().message()).isEqualTo("Project not found: 999");
        assertThat(notFound.getBody().path()).isEqualTo("/api/v1/projects/999");
        assertThat(notFound.getBody().timestamp()).isNotNull();

        var internal = handler.handleUnexpected(new RuntimeException("SQL syntax at secret_table"), req);
        assertThat(internal.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(internal.getBody().message()).isEqualTo("An unexpected error occurred");
    }
}
