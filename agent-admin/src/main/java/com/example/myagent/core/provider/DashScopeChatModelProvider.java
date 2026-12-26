package com.example.myagent.core.provider;

import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import com.example.myagent.common.enums.AiPlatformEnum;
import com.example.myagent.domain.AiModel;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * 阿里通义千问 (DashScope) 模型策略
 */
@Component
public class DashScopeChatModelProvider implements ChatModelProvider {

    private final WebClient.Builder webClientBuilder;
    private final ToolCallingManager toolCallingManager;

    public DashScopeChatModelProvider(WebClient.Builder webClientBuilder, ToolCallingManager toolCallingManager) {
        this.webClientBuilder = webClientBuilder;
        this.toolCallingManager = toolCallingManager;
    }

    @Override
    public boolean supports(AiPlatformEnum platform) {
        return platform == AiPlatformEnum.DASHSCOPE;
    }

    @Override
    public ChatModel buildChatModel(AiModel aiModel) {
        DashScopeApi api = DashScopeApi.builder()
                .apiKey(aiModel.getApikey())
                .webClientBuilder(webClientBuilder)
                .build();
        DashScopeChatOptions options = DashScopeChatOptions.builder()
                .model(aiModel.getModel())
                .temperature(aiModel.getTemperature())
                .build();
        return DashScopeChatModel.builder()
                .dashScopeApi(api)
                .defaultOptions(options)
                .toolCallingManager(toolCallingManager)
                .build();
    }
}
