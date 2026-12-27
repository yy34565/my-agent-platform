package com.example.myagent.controller;

import com.example.myagent.common.pojo.CommonResult;
import com.example.myagent.config.JwtProperties;
import com.example.myagent.service.AuthService;
import com.example.myagent.util.JwtTokenUtil;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.Map;

/**
 * 登录认证入口：登录签发 JWT、登出写入 Redis 黑名单、查询当前用户
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final JwtTokenUtil jwtTokenUtil;
    private final JwtProperties properties;

    public AuthController(AuthService authService, JwtTokenUtil jwtTokenUtil, JwtProperties properties) {
        this.authService = authService;
        this.jwtTokenUtil = jwtTokenUtil;
        this.properties = properties;
    }

    @PostMapping("/login")
    public Mono<CommonResult<LoginResp>> login(@RequestBody LoginReq req) {
        return Mono.fromSupplier(() -> authService.login(req.username(), req.password()))
                .subscribeOn(Schedulers.boundedElastic())
                .map(CommonResult::success);
    }

    /** 登出：把当前 token 加入 Redis 黑名单，TTL 为令牌剩余有效期 */
    @PostMapping("/logout")
    public Mono<CommonResult<Boolean>> logout(ServerHttpRequest request) {
        return jwtTokenUtil.blacklist(extractToken(request)).map(CommonResult::success);
    }

    @GetMapping("/get-info")
    public Mono<CommonResult<UserInfoResp>> getInfo(ServerHttpRequest request) {
        String uid = request.getHeaders().getFirst("user-id");
        Long userId = null;
        if (uid != null) {
            try {
                userId = Long.valueOf(uid);
            } catch (NumberFormatException ignored) {
            }
        }
        Long finalUserId = userId;
        return Mono.fromSupplier(() -> authService.getUserInfo(finalUserId))
                .subscribeOn(Schedulers.boundedElastic())
                .map(CommonResult::success);
    }

    @GetMapping("/status")
    public Mono<CommonResult<Map<String, Object>>> status() {
        return Mono.just(CommonResult.success(Map.of("enabled", properties.isEnabled())));
    }

    private String extractToken(ServerHttpRequest request) {
        String auth = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (auth != null && auth.startsWith("Bearer ")) {
            return auth.substring(7).trim();
        }
        return request.getQueryParams().getFirst("token");
    }

    public record LoginReq(String username, String password) {
    }

    public record LoginResp(String token, Long userId, String username, String nickname) {
    }

    public record UserInfoResp(Long userId, String username, String nickname) {
    }
}
