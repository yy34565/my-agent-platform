package com.example.myagent.common.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * AI 模型平台枚举（对应 ai_model.platform 字段）
 * 新增厂商时只需在此加枚举 + 一个 ChatModelProvider 实现，符合开闭原则
 */
@Getter
@AllArgsConstructor
public enum AiPlatformEnum {

    DASHSCOPE("DashScope", "通义千问"),
    DEEP_SEEK("DeepSeek", "DeepSeek"),
    ZHI_PU("ZhiPu", "智谱"),
    OPENAI("OpenAI", "OpenAI"),
    OLLAMA("Ollama", "本地模型");

    private final String platform;
    private final String name;

    public static AiPlatformEnum validatePlatform(String platform) {
        for (AiPlatformEnum value : values()) {
            if (value.platform.equalsIgnoreCase(platform)) {
                return value;
            }
        }
        throw new IllegalArgumentException("不支持的模型平台：" + platform);
    }
}
