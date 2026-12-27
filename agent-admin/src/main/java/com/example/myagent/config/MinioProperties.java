package com.example.myagent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * S3 兼容对象存储配置（默认指向本机 Docker MinIO）。
 * 换阿里云 OSS / 腾讯云 COS 时只需修改 endpoint 与密钥，业务代码无需改动。
 */
@Data
@Component
@ConfigurationProperties(prefix = "my-agent.rag.minio")
public class MinioProperties {

    private boolean enabled = true;
    private String endpoint = "http://127.0.0.1:9000";
    private String accessKey = "minioadmin";
    private String secretKey = "minioadmin";
    private String bucket = "my-agent-knowledge";
}
