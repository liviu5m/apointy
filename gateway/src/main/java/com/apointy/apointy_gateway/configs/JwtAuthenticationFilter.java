package com.apointy.apointy_gateway.configs;

import com.apointy.apointy_gateway.services.JwtService;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
 
@Component
public class JwtAuthenticationFilter implements GlobalFilter {
 
    private static final String BEARER_PREFIX = "Bearer ";
 
    private final JwtService jwtService;
 
    public JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }
 
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if ((path.startsWith("/auth/")
                || path.startsWith("/oauth2/")
                || path.startsWith("/error")
                || path.startsWith("/api/payment/webhook")) && !path.startsWith("/auth/jwt")) {
            return chain.filter(exchange);
        }
 
        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return exchange.getResponse().setComplete();
        }
 
        String jwt = authHeader.substring(BEARER_PREFIX.length()).trim();
        if (jwt.isEmpty()) {
            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return exchange.getResponse().setComplete();
        }
 
        try {
            String userId = jwtService.extractUserId(jwt, "access");
            if (userId != null) {
                ServerHttpRequest modifiedRequest = exchange.getRequest().mutate()
                        .header("X-User-Id", userId)
                        .build();
 
                return chain.filter(exchange.mutate().request(modifiedRequest).build());
            }
            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return exchange.getResponse().setComplete();
        } catch (Exception e) {
            System.out.println(e.getMessage());
            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return exchange.getResponse().setComplete();
        }
    }
}
