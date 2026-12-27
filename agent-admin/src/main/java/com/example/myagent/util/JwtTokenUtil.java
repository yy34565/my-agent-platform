package com.example.myagent.util;

import cn.hutool.jwt.JWT;
import cn.hutool.jwt.JWTPayload;
import cn.hutool.jwt.JWTUtil;
import com.example.myagent.config.JwtProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * JWT 生成、校验与 Redis 登出黑名单。
 * 登出时把 token 写入 blacklist:<token>，TTL 等于令牌剩余有效期，
 * 无需等待 natural expiry 即可让令牌立即失效（对齐原项目 AdminAuthController 设计）。
 */
@Slf4j
@Component
public class JwtTokenUtil {

    private static final String BLACKLIST_PREFIX = "blacklist:";

    private final JwtProperties properties;
    private final ReactiveStringRedisTemplate reactiveRedisTemplate;

    public JwtTokenUtil(JwtProperties properties,
                        @Qualifier("reactiveStringRedisTemplate") ReactiveStringRedisTemplate reactiveRedisTemplate) {
        this.properties = properties;
        this.reactiveRedisTemplate = reactiveRedisTemplate;
    }

    public String generateToken(Long userId, String username) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("userId", userId);
        payload.put("username", username);
        payload.put(JWTPayload.ISSUED_AT, new Date());
        payload.put(JWTPayload.EXPIRES_AT, new Date(System.currentTimeMillis() + properties.getExpirationMs()));
        return JWTUtil.createToken(payload, properties.secretBytes());
    }

    public Long parseUserId(String token) {
        JWT jwt = parseAndVerify(token);
        if (jwt == null) {
            return null;
        }
        Object value = jwt.getPayload("userId");
        return value instanceof Number number ? number.longValue() : null;
    }

    public String parseUsername(String token) {
        JWT jwt = parseAndVerify(token);
        return jwt == null ? null : (String) jwt.getPayload("username");
    }

    /** 令牌剩余毫秒数，过期或无效返回 0 */
    public long remainingMillis(String token) {
        JWT jwt = parseAndVerify(token);
        if (jwt == null) {
            return 0L;
        }
        Object exp = jwt.getPayload(JWTPayload.EXPIRES_AT);
        if (!(exp instanceof Number number)) {
            return 0L;
        }
        return Math.max(0L, number.longValue() * 1000L - System.currentTimeMillis());
    }

    public Mono<Boolean> isBlacklisted(String token) {
        return reactiveRedisTemplate.hasKey(BLACKLIST_PREFIX + token)
                .defaultIfEmpty(false)
                .onErrorResume(e -> {
                    log.warn("[JWT] 查询 Redis 黑名单失败，降级为未命中: {}", e.getMessage());
                    return Mono.just(false);
                });
    }

    /** 把 token 加入黑名单；Redis 异常时返回 false，不影响登出主流程 */
    public Mono<Boolean> blacklist(String token) {
        long remaining = remainingMillis(token);
        if (remaining <= 0) {
            return Mono.just(false);
        }
        return reactiveRedisTemplate.opsForValue()
                .set(BLACKLIST_PREFIX + token, "1", Duration.ofMillis(remaining))
                .thenReturn(true)
                .onErrorResume(e -> {
                    log.warn("[JWT] 写入 Redis 黑名单失败: {}", e.getMessage());
                    return Mono.just(false);
                });
    }

    private JWT parseAndVerify(String token) {
        if (!StringUtils.hasText(token)) {
            return null;
        }
        try {
            JWT jwt = JWTUtil.parseToken(token);
            if (jwt.setKey(properties.secretBytes()).verify() && jwt.validate(0)) {
                return jwt;
            }
        } catch (Exception e) {
            log.debug("[JWT] 令牌解析失败: {}", e.getMessage());
        }
        return null;
    }
}
