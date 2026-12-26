package com.example.myagent.core;

import cn.hutool.core.util.StrUtil;
import com.example.myagent.common.enums.AiPlatformEnum;
import com.example.myagent.core.provider.ChatModelProvider;
import com.example.myagent.domain.AiModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 多模型工厂实现
 * <p>
 * 1. cacheKey 由 模型ID + 名称 + 模型标志 + 平台 + API Key 后缀 组成，任一配置变化会自动重建客户端；
 * 2. 通过 Spring 注入所有 {@link ChatModelProvider} 策略实现，新增厂商无需修改工厂代码（OCP）；
 * 3. computeIfAbsent 保证同一配置只构建一个底层 HTTP 客户端，避免连接池爆炸。
 */
@Slf4j
public class AiModelFactoryImpl implements AiModelFactory {

    private final Map<String, Object> modelCacheMap = new ConcurrentHashMap<>();
    private final List<ChatModelProvider> chatModelProviders;

    public AiModelFactoryImpl(List<ChatModelProvider> chatModelProviders) {
        this.chatModelProviders = chatModelProviders;
    }

    @Override
    public ChatModel getOrCreateChatModel(AiModel aiModel) {
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(aiModel.getPlatform());
        String cacheKey = buildClientCacheKey(aiModel, platform);
        return (ChatModel) modelCacheMap.computeIfAbsent(cacheKey, key -> {
            log.info("[getOrCreateChatModel] 构建新客户端: id={}, platform={}, model={}",
                    aiModel.getId(), platform.getPlatform(), aiModel.getModel());
            return chatModelProviders.stream()
                    .filter(provider -> provider.supports(platform))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("暂不支持该平台的 ChatModel：" + platform.getPlatform()))
                    .buildChatModel(aiModel);
        });
    }

    @Override
    public void evictModelCache(Long modelId) {
        if (modelId == null) {
            return;
        }
        modelCacheMap.keySet().removeIf(key -> key.startsWith(ChatModel.class.getName() + "#" + modelId + "_"));
        log.info("[evictModelCache] 已清理模型(id={})的客户端缓存", modelId);
    }

    /** 缓存键包含 apiKey 末 6 位，key 变更时自动失效，且日志/缓存键不泄漏完整密钥 */
    private static String buildClientCacheKey(AiModel aiModel, AiPlatformEnum platform) {
        String keyTail = StrUtil.isBlank(aiModel.getApikey()) || aiModel.getApikey().length() < 6
                ? "none"
                : aiModel.getApikey().substring(aiModel.getApikey().length() - 6);
        return StrUtil.format("{}#{}_{}_{}_{}_{}",
                ChatModel.class.getName(), aiModel.getId(), aiModel.getName(),
                aiModel.getModel(), platform.getPlatform(), keyTail);
    }
}
