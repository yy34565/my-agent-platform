package com.example.myagent.config;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RAG 轻量版向量库装配：
 * 面向 Spring AI 的 VectorStore 接口编程，当前用内存版 SimpleVectorStore。
 * 后续切换 Qdrant 时只需替换此 Bean 的实现类，业务代码无需改动。
 */
@Configuration
public class RagConfiguration {

    @Bean
    public VectorStore vectorStore(EmbeddingModel embeddingModel) {
        return SimpleVectorStore.builder(embeddingModel).build();
    }
}
