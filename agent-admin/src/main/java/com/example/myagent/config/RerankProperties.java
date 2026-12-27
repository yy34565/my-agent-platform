package com.example.myagent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * RAG 重排配置：语义检索（召回）之后对 Top-K 候选做二次精排。
 * 关闭时直接按向量相似度输出，便于 A/B 对比重排效果。
 */
@Data
@Component
@ConfigurationProperties(prefix = "my-agent.rag.rerank")
public class RerankProperties {

    private boolean enabled = true;
    private double semanticWeight = 0.65;
    private double lexicalWeight = 0.35;
}
