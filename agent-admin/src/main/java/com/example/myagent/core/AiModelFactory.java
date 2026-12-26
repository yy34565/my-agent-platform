package com.example.myagent.core;

import com.example.myagent.domain.AiModel;
import org.springframework.ai.chat.model.ChatModel;

/**
 * 多模型统一接入工厂：根据数据库里的模型配置，按需构建并缓存 ChatModel 客户端
 */
public interface AiModelFactory {

    /** 获取（或创建）指定模型的 ChatModel 客户端 */
    ChatModel getOrCreateChatModel(AiModel aiModel);

    /** 模型配置变更时，主动淘汰该模型的客户端缓存 */
    void evictModelCache(Long modelId);
}
