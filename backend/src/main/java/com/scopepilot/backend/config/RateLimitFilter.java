package com.scopepilot.backend.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Pattern RUN_START_PATH = Pattern.compile("^/api/v1/projects/[^/]+/runs$");
    private static final Pattern PDF_INGEST_PATH = Pattern.compile("^/api/v1/projects/[^/]+/agreements/ingest-pdf$");
    private static final String DEMO_RESET_PATH = "/api/v1/demo/reset";

    private final boolean enabled;
    private final int requestsPerMinute;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final ConcurrentHashMap<String, WindowCounter> counters = new ConcurrentHashMap<>();

    @Autowired
    public RateLimitFilter(
            @Value("${scopepilot.rate-limit.enabled:true}") boolean enabled,
            @Value("${scopepilot.rate-limit.requests-per-minute:15}") int requestsPerMinute,
            ObjectMapper objectMapper) {
        this(enabled, requestsPerMinute, objectMapper, Clock.systemUTC());
    }

    public RateLimitFilter(
            boolean enabled,
            int requestsPerMinute,
            ObjectMapper objectMapper,
            Clock clock) {
        this.enabled = enabled;
        this.requestsPerMinute = Math.max(1, requestsPerMinute);
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enabled || !"POST".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        return !DEMO_RESET_PATH.equals(path)
                && !RUN_START_PATH.matcher(path).matches()
                && !PDF_INGEST_PATH.matcher(path).matches();
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String key = resolveClientIp(request) + "|" + routeBucket(request.getRequestURI());
        long currentMinute = clock.millis() / 60_000L;

        WindowCounter counter = counters.compute(key, (ignored, existing) -> {
            if (existing == null || existing.minuteEpoch != currentMinute) {
                return new WindowCounter(currentMinute, 1);
            }
            return new WindowCounter(currentMinute, existing.count + 1);
        });

        if (counter.count > requestsPerMinute) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", "60");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            Map<String, Object> body = Map.of(
                    "timestamp", Instant.now(clock).toString(),
                    "status", HttpStatus.TOO_MANY_REQUESTS.value(),
                    "error", HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase(),
                    "message", "Rate limit exceeded for expensive demo endpoint; retry in 60s",
                    "path", request.getRequestURI());
            response.getWriter().write(objectMapper.writeValueAsString(body));
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String routeBucket(String path) {
        if (DEMO_RESET_PATH.equals(path)) {
            return "demo-reset";
        }
        if (RUN_START_PATH.matcher(path).matches()) {
            return "agent-run";
        }
        return "pdf-ingest";
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    }

    private record WindowCounter(long minuteEpoch, int count) {
    }
}
