package com.example.myagent.config;

import com.example.myagent.common.pojo.CommonResult;
import com.example.myagent.util.JwtTokenUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * WebFlux JWT 鉴权过滤器：
 * - 静态页面、登录接口与健康检查放行
 * - 其余 /api/** 必须携带 Authorization: Bearer <token> 或 ?token=<token>（兼容 EventSource）
 * - 校验签名、有效期，并查询 Redis 黑名单，通过后注入 user-id 请求头与 Reactor Context
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class JwtAuthWebFilter implements WebFilter {

    private static final Set<String> OPEN_API_PATHS = Set.of(
            "/api/health", "/api/auth/login", "/api/auth/status");

    private final JwtTokenUtil jwtTokenUtil;
    private final JwtProperties properties;
    private final ObjectMapper objectMapper;

    public JwtAuthWebFilter(JwtTokenUtil jwtTokenUtil, JwtProperties properties, ObjectMapper objectMapper) {
        this.jwtTokenUtil = jwtTokenUtil;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (!properties.isEnabled() || !path.startsWith("/api/") || OPEN_API_PATHS.contains(path)) {
            return chain.filter(exchange);
        }

        String token = extractToken(exchange);
        Long userId = jwtTokenUtil.parseUserId(token);
        if (userId == null) {
            return unauthorized(exchange, "未登录或登录已过期");
        }
        return jwtTokenUtil.isBlacklisted(token).flatMap(blacklisted -> {
            if (blacklisted) {
                return unauthorized(exchange, "令牌已失效，请重新登录");
            }
            ServerHttpRequest mutated = exchange.getRequest().mutate()
                    .header("user-id", String.valueOf(userId))
                    .header("X-User-Id", String.valueOf(userId))
                    .build();
            ServerWebExchange authed = exchange.mutate().request(mutated).build();
            return chain.filter(authed).contextWrite(ctx -> ctx.put("user-id", userId));
        });
    }

    private String extractToken(ServerWebExchange exchange) {
        String auth = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(auth) && auth.startsWith("Bearer ")) {
            return auth.substring(7).trim();
        }
        // EventSource 不支持自定义请求头，允许通过 token 查询参数传递
        return exchange.getRequest().getQueryParams().getFirst("token");
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String message) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        try {
            byte[] bytes = objectMapper.writeValueAsBytes(CommonResult.error(401, message));
            return exchange.getResponse().writeWith(
                    Mono.just(exchange.getResponse().bufferFactory().wrap(bytes)));
        } catch (Exception e) {
            byte[] fallback = ("{\"code\":401,\"msg\":\"" + message + "\"}")
                    .getBytes(StandardCharsets.UTF_8);
            return exchange.getResponse().writeWith(
                    Mono.just(exchange.getResponse().bufferFactory().wrap(fallback)));
        }
    }
}
