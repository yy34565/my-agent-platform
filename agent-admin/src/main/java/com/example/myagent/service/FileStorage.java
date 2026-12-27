package com.example.myagent.service;

/**
 * 原始文件存储抽象：面向 S3 协议，具体实现可替换（MinIO / OSS / COS）。
 */
public interface FileStorage {

    /** 上传字节内容，返回对象 key */
    String upload(String objectKey, byte[] content, String contentType);

    /** 按对象 key 下载原始字节 */
    byte[] download(String objectKey);

    /** 删除对象，不存在时不报错 */
    void delete(String objectKey);

    /** 存储服务是否可用（用于前端状态展示与降级判断） */
    boolean available();

    /** 返回便于展示的描述，如 "MinIO http://127.0.0.1:9000 / my-agent-knowledge" */
    String describe();
}
