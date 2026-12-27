package com.example.myagent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * JWT 鉴权配置。密钥与有效期通过外部配置注入，避免硬编码到源码。
 */
@Data
@Component
@ConfigurationProperties(prefix = "my-agent.security.jwt")
public class JwtProperties {

    /** 是否启用鉴权（默认开启；本地调试可临时关闭） */
    private boolean enabled = true;

    /** 签名密钥，至少 32 字节（256 位），部署时务必用 JWT_SECRET 环境变量覆盖 */
    private String secret = "my_agent_platform_jwt_secret_key_2026";

    /** 令牌有效期（毫秒），默认 12 小时 */
    private long expirationMs = 12 * 60 * 60 * 1000L;

    public byte[] secretBytes() {
        return secret.getBytes(StandardCharsets.UTF_8);
    }
}
