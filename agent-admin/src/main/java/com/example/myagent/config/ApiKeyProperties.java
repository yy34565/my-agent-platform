package com.example.myagent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 本地 API Key 配置，来自 ${user.home}/.my-agent/keys.yaml，不进入源码与数据库
 */
@Data
@Component
@ConfigurationProperties(prefix = "my-agent.api-keys")
public class ApiKeyProperties {

    /** 通义千问 DashScope */
    private String dashscope;

    /** DeepSeek */
    private String deepseek;
}
