package com.apointy.auth_service.configs;
 
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
 
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
 
@Component
public class RateLimitFilter extends OncePerRequestFilter {
 
    private static final Set<String> LIMITED = Set.of(
            "POST /auth/login",
            "POST /auth/refresh",
            "POST /auth/password-email",
            "PUT /auth/password-code"
    );
 
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
 
    private Bucket newBucket() {
        Bandwidth limit = Bandwidth.builder()
                .capacity(20)
                .refillGreedy(1, Duration.ofMinutes(1))
                .build();
        return Bucket.builder().addLimit(limit).build();
    }
 
    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain)
            throws ServletException, IOException {
 
        String key = request.getMethod() + " " + request.getRequestURI();
        if (!LIMITED.contains(key)) {
            chain.doFilter(request, response);
            return;
        }
 
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isBlank()) {
            ip = request.getRemoteAddr();
        } else {
            ip = ip.split(",")[0].trim();
        }
 
        Bucket bucket = buckets.computeIfAbsent(ip + " " + key, k -> newBucket());
        if (bucket.tryConsume(1)) {
            chain.doFilter(request, response);
        } else {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"message\":\"Too many requests. Try again later.\"}");
        }
    }
}
