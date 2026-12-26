package com.example.myagent.core.provider;

import com.example.myagent.common.enums.AiPlatformEnum;
import com.example.myagent.domain.AiModel;
import org.springframework.ai.chat.model.ChatModel;

/**
 * ChatModel 策略构建接口：用策略模式消灭 switch-case，新增平台零修改工厂
 */
public interface ChatModelProvider {

    /** 是否支持指定平台 */
    boolean supports(AiPlatformEnum platform);

    /** 根据模型配置构建 Spring AI ChatModel 客户端 */
    ChatModel buildChatModel(AiModel aiModel);
}
