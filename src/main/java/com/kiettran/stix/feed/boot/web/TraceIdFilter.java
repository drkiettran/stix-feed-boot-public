package com.kiettran.stix.feed.boot.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Generates a per-request trace id, binds it to MDC for log correlation,
 * and emits it as the {@code X-Trace-Id} response header.
 *
 * <p>This is one of the few places where the boot variant mirrors the
 * framework-free variant closely. Spring's built-in tracing options —
 * Micrometer Tracing, Sleuth (legacy) — are full distributed-tracing
 * solutions with span propagation and exporter pipelines. They would be
 * the right answer in a production deployment with an APM backend, but
 * for the purpose of producing one correlation id per request, they are
 * substantially heavier than the problem requires.
 *
 * <p>Inbound trace ids are honored: if the client sets {@code X-Trace-Id}
 * on the request, that value is propagated into MDC and onto the
 * response. Otherwise a fresh UUID is generated. This pattern lets a
 * caller correlate a chain of calls across services with a single id.
 *
 * <p>{@code @Order(HIGHEST_PRECEDENCE)} places this filter ahead of
 * Spring Security's filter chain so that even unauthenticated 401
 * responses carry a trace id that can be correlated with server logs.
 * The {@code finally} block clears the MDC slot to prevent the trace id
 * from leaking into other requests handled by the same Tomcat worker
 * thread.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    public static final String TRACE_HEADER = "X-Trace-Id";
    public static final String TRACE_MDC_KEY = "traceId";

    @Override
    protected void doFilterInternal(HttpServletRequest req,
                                    HttpServletResponse res,
                                    FilterChain chain) throws ServletException, IOException {
        String traceId = req.getHeader(TRACE_HEADER);
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString();
        }
        MDC.put(TRACE_MDC_KEY, traceId);
        try {
            res.setHeader(TRACE_HEADER, traceId);
            chain.doFilter(req, res);
        } finally {
            MDC.remove(TRACE_MDC_KEY);
        }
    }
}
