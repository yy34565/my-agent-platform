package com.example.myagent.config;

import com.example.myagent.core.AiModelFactory;
import com.example.myagent.core.AiModelFactoryImpl;
import com.example.myagent.core.provider.ChatModelProvider;
import com.example.myagent.tool.BaseTool;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * AI 核心组件装配：
 * 1. 把所有 ChatModelProvider 策略注入工厂（策略模式）
 * 2. 把所有 @Tool 的 BaseTool Bean 自动转成 Spring AI ToolCallback
 * 3. 注册 ToolCallingManager，由 ChatModel 层自动执行「模型发工具调用 → 执行 Java 方法 → 回填结果 → 二次调用模型」循环
 */
@Configuration
public class AiCoreConfiguration {

    @Bean
    public AiModelFactory aiModelFactory(List<ChatModelProvider> chatModelProviders) {
        return new AiModelFactoryImpl(chatModelProviders);
    }

    @Bean
    @ConditionalOnMissingBean
    public ToolCallingManager toolCallingManager() {
        return DefaultToolCallingManager.builder().build();
    }

    @Bean
    public MethodToolCallbackProvider methodToolCallbackProvider(List<BaseTool> tools) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(tools.toArray())
                .build();
    }
}
