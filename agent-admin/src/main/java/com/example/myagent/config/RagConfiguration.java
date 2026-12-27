package com.example.myagent.config;

import io.qdrant.client.QdrantClient;
import io.qdrant.client.QdrantGrpcClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.qdrant.QdrantVectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RAG 向量库装配：统一面向 Spring AI 的 VectorStore 接口编程。
 * - my-agent.rag.vector-store=qdrant（默认）：Docker Qdrant 持久化向量库，gRPC 6334
 * - my-agent.rag.vector-store=simple：内存 SimpleVectorStore，便于无 Docker 环境回退
 * <p>
 * 业务层 RagServiceImpl 与 ChatServiceImpl 只依赖 VectorStore 接口，切换实现零代码改动。
 */
@Slf4j
@Configuration
public class RagConfiguration {

    @Value("${my-agent.rag.vector-store:qdrant}")
    private String vectorStoreType;

    @Value("${my-agent.rag.qdrant.host:localhost}")
    private String qdrantHost;

    @Value("${my-agent.rag.qdrant.port:6334}")
    private int qdrantPort;

    @Value("${my-agent.rag.qdrant.collection:my_agent_knowledge}")
    private String qdrantCollection;

    @Bean(destroyMethod = "close")
    public QdrantClient qdrantClient() {
        // 第三个参数 useTls=false：本地 Docker Qdrant 的 gRPC 是明文，默认 true 会报 NotSslRecordException
        return new QdrantClient(QdrantGrpcClient.newBuilder(qdrantHost, qdrantPort, false).build());
    }

    @Bean
    public VectorStore vectorStore(EmbeddingModel embeddingModel, QdrantClient qdrantClient) {
        if ("simple".equalsIgnoreCase(vectorStoreType)) {
            log.info("[RAG] 使用内存向量库 SimpleVectorStore");
            return SimpleVectorStore.builder(embeddingModel).build();
        }
        log.info("[RAG] 使用 Qdrant 向量库: {}:{}, collection={}", qdrantHost, qdrantPort, qdrantCollection);
        return QdrantVectorStore.builder(qdrantClient, embeddingModel)
                .collectionName(qdrantCollection)
                .initializeSchema(true)
                .build();
    }
}
