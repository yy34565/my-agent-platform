package com.example.myagent.service.impl;

import com.example.myagent.common.exception.ServiceException;
import com.example.myagent.config.MinioProperties;
import com.example.myagent.service.FileStorage;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;

/**
 * MinIO 对象存储实现：面向 S3 协议，保存知识库原始文件。
 * 容器未启动时只记录告警，不影响其余模块的启动与演示。
 */
@Slf4j
@Service
public class MinioFileStorage implements FileStorage {

    private final MinioProperties properties;
    private final MinioClient client;

    public MinioFileStorage(MinioProperties properties) {
        this.properties = properties;
        this.client = MinioClient.builder()
                .endpoint(properties.getEndpoint())
                .credentials(properties.getAccessKey(), properties.getSecretKey())
                .build();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void ensureBucketOnStartup() {
        if (!properties.isEnabled()) {
            return;
        }
        try {
            ensureBucket();
            log.info("MinIO 就绪: {} / bucket={}", properties.getEndpoint(), properties.getBucket());
        } catch (Exception e) {
            log.warn("MinIO 暂不可用（原件上传功能需先启动 Docker 容器）: {}", e.getMessage());
        }
    }

    @Override
    public String upload(String objectKey, byte[] content, String contentType) {
        ensureBucket();
        try {
            client.putObject(PutObjectArgs.builder()
                    .bucket(properties.getBucket())
                    .object(objectKey)
                    .stream(new ByteArrayInputStream(content), content.length, -1)
                    .contentType(contentType == null ? "application/octet-stream" : contentType)
                    .build());
            return objectKey;
        } catch (Exception e) {
            throw new ServiceException(500, "上传原件到 MinIO 失败: " + e.getMessage());
        }
    }

    @Override
    public byte[] download(String objectKey) {
        try (var response = client.getObject(GetObjectArgs.builder()
                .bucket(properties.getBucket())
                .object(objectKey)
                .build())) {
            return response.readAllBytes();
        } catch (Exception e) {
            throw new ServiceException(404, "读取 MinIO 原件失败: " + objectKey + "，原因: " + e.getMessage());
        }
    }

    @Override
    public void delete(String objectKey) {
        try {
            client.removeObject(RemoveObjectArgs.builder()
                    .bucket(properties.getBucket())
                    .object(objectKey)
                    .build());
        } catch (Exception e) {
            // 对象不存在或 MinIO 已关闭时仅记录告警，不阻断数据库与向量清理
            log.warn("删除 MinIO 原件失败: {}，原因: {}", objectKey, e.getMessage());
        }
    }

    @Override
    public boolean available() {
        if (!properties.isEnabled()) {
            return false;
        }
        try {
            return client.bucketExists(BucketExistsArgs.builder().bucket(properties.getBucket()).build());
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public String describe() {
        return "MinIO " + properties.getEndpoint() + " / " + properties.getBucket();
    }

    private void ensureBucket() {
        if (!properties.isEnabled()) {
            throw new ServiceException(503, "对象存储已在配置中关闭");
        }
        try {
            boolean exists = client.bucketExists(
                    BucketExistsArgs.builder().bucket(properties.getBucket()).build());
            if (!exists) {
                client.makeBucket(MakeBucketArgs.builder().bucket(properties.getBucket()).build());
                log.info("MinIO 创建存储桶: {}", properties.getBucket());
            }
        } catch (Exception e) {
            throw new ServiceException(503, "MinIO 不可用，请确认 Docker 容器已启动: " + e.getMessage());
        }
    }
}
