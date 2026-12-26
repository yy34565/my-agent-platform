package com.example.myagent.skill;

import cn.hutool.core.util.StrUtil;
import com.example.myagent.domain.AiSkill;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.function.BiFunction;

/**
 * 把动态加载的 AiSkill 包装成 Spring AI 的 ToolCallback。
 * <p>
 * 与 @Tool 生成的 MethodToolCallback 不同，它的工具定义（name / description / inputSchema）
 * 直接来自 SKILL.md 的 YAML 头部，因此新增技能无需改 Java 代码、无需重启。
 */
@Slf4j
public class DynamicSkillToolCallback implements ToolCallback {

    private final ToolDefinition toolDefinition;
    @Getter
    private final AiSkill skill;
    private final BiFunction<AiSkill, String, String> executor;

    public DynamicSkillToolCallback(AiSkill skill, BiFunction<AiSkill, String, String> executor) {
        this.skill = skill;
        this.executor = executor;
        this.toolDefinition = ToolDefinition.builder()
                .name(skill.getName())
                .description(StrUtil.nullToDefault(skill.getDescription(), skill.getDisplayName()))
                .inputSchema(StrUtil.blankToDefault(skill.getInputSchema(), "{\"type\":\"object\",\"properties\":{}}"))
                .build();
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return toolDefinition;
    }

    @Override
    public String call(String arguments) {
        log.info("[DynamicSkillToolCallback] 触发动态技能, name={}, arguments={}", skill.getName(), arguments);
        try {
            return executor.apply(skill, arguments);
        } catch (Exception e) {
            log.error("[DynamicSkillToolCallback] 技能执行失败, name={}", skill.getName(), e);
            return "技能执行发生错误: " + e.getMessage();
        }
    }
}
