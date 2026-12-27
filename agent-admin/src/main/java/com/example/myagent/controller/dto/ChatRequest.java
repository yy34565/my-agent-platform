package com.example.myagent.controller.dto;

import lombok.Data;

/**
 * 对话请求
 */
@Data
public class ChatRequest {

    /** ai_model 表主键 */
    private Long modelId;

    /** 用户输入 */
    private String message;

    /** 是否启用 @Tool 工具调用，默认开启 */
    private Boolean useTools = true;

    /** 会话 ID，传入后启用多轮上下文与消息落库 */
    private Long conversationId;

    /** 知识库 ID，传入后先检索 Top-K 片段并拼进 Prompt（RAG） */
    private Long knowledgeId;
}
