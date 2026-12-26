package com.example.myagent.core.provider;

import com.example.myagent.common.enums.AiPlatformEnum;
import com.example.myagent.domain.AiModel;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.deepseek.DeepSeekChatModel;
import org.springframework.ai.deepseek.DeepSeekChatOptions;
import org.springframework.ai.deepseek.api.DeepSeekApi;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * DeepSeek 模型策略
 */
@Component
public class DeepSeekChatModelProvider implements ChatModelProvider {

    private final WebClient.Builder webClientBuilder;
    private final ToolCallingManager toolCallingManager;

    public DeepSeekChatModelProvider(WebClient.Builder webClientBuilder, ToolCallingManager toolCallingManager) {
        this.webClientBuilder = webClientBuilder;
        this.toolCallingManager = toolCallingManager;
    }

    @Override
    public boolean supports(AiPlatformEnum platform) {
        return platform == AiPlatformEnum.DEEP_SEEK;
    }

    @Override
    public ChatModel buildChatModel(AiModel aiModel) {
        DeepSeekApi api = DeepSeekApi.builder()
                .apiKey(aiModel.getApikey())
                .webClientBuilder(webClientBuilder)
                .build();
        DeepSeekChatOptions options = DeepSeekChatOptions.builder()
                .model(aiModel.getModel())
                .temperature(aiModel.getTemperature())
                .build();
        return DeepSeekChatModel.builder()
                .deepSeekApi(api)
                .defaultOptions(options)
                .toolCallingManager(toolCallingManager)
                .build();
    }
}
