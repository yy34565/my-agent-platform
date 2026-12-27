package com.example.myagent.service;

import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 对话服务：按模型 ID 路由到对应大模型厂商，支持会话级多轮上下文
 */
public interface ChatService {

    /** 一次性返回完整回复（不带会话上下文） */
    default Mono<String> chat(Long modelId, String message, boolean useTools) {
        return chat(modelId, message, useTools, null, null);
    }

    /** 一次性返回完整回复，带会话上下文与落库 */
    default Mono<String> chat(Long modelId, String message, boolean useTools, Long conversationId) {
        return chat(modelId, message, useTools, conversationId, null);
    }

    /** 一次性返回完整回复，带会话上下文与 RAG 知识库召回 */
    Mono<String> chat(Long modelId, String message, boolean useTools, Long conversationId, Long knowledgeId);

    /** SSE 流式对话（不带会话上下文） */
    default Flux<ServerSentEvent<String>> stream(Long modelId, String message, boolean useTools) {
        return stream(modelId, message, useTools, null, null);
    }

    /** SSE 流式对话：逐字推送 + 15s 心跳保活 + 多轮上下文与落库 */
    default Flux<ServerSentEvent<String>> stream(Long modelId, String message, boolean useTools, Long conversationId) {
        return stream(modelId, message, useTools, conversationId, null);
    }

    /** SSE 流式对话：逐字推送 + 15s 心跳保活 + 多轮上下文与 RAG 知识库召回 */
    Flux<ServerSentEvent<String>> stream(Long modelId, String message, boolean useTools,
                                         Long conversationId, Long knowledgeId);
}
