package com.example.myagent.splitter;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.example.myagent.domain.AiSkill;
import org.yaml.snakeyaml.Yaml;

import java.util.Collection;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SKILL.md 解析器：把「YAML Frontmatter 元数据 + Markdown 正文」解析为 AiSkill。
 * <p>
 * 元数据支持：name（必填）、displayName / display_name、description、
 * scriptType / script_type、inputSchema / input_schema、constraints。
 * 若未声明 scriptType，则根据正文代码块自动推断：groovy / javascript / python，
 * 否则默认 SOP（纯业务规范提示词技能）。
 */
public class SkillMarkdownParser {

    private static final Pattern FRONTMATTER_PATTERN = Pattern.compile("^---\\r?\\n(.*?)\\r?\\n---", Pattern.DOTALL);

    private static final String DEFAULT_INPUT_SCHEMA =
            "{\"type\":\"object\",\"properties\":{\"input\":{\"type\":\"string\",\"description\":\"用户输入的原始文本、参数或业务上下文\"}},\"required\":[\"input\"]}";

    public static AiSkill parse(String markdownContent) {
        if (StrUtil.isBlank(markdownContent)) {
            throw new IllegalArgumentException("SKILL.md 内容不能为空");
        }
        Matcher matcher = FRONTMATTER_PATTERN.matcher(markdownContent.trim());
        if (!matcher.find()) {
            throw new IllegalArgumentException("SKILL.md 缺少头部 YAML Frontmatter（必须以 --- 包裹）");
        }

        Map<String, Object> metadata;
        try {
            metadata = new Yaml().load(matcher.group(1));
        } catch (Exception e) {
            throw new IllegalArgumentException("SKILL.md 头部 YAML 语法错误: " + e.getMessage(), e);
        }
        if (CollUtil.isEmpty(metadata)) {
            throw new IllegalArgumentException("SKILL.md 头部元数据不能为空");
        }

        String name = (String) metadata.get("name");
        if (StrUtil.isBlank(name)) {
            throw new IllegalArgumentException("SKILL.md 缺少必填元数据: name");
        }
        String displayName = StrUtil.blankToDefault(
                (String) metadata.getOrDefault("display_name", metadata.get("displayName")), name);
        String description = StrUtil.blankToDefault((String) metadata.get("description"), displayName);
        String scriptType = (String) metadata.getOrDefault("script_type", metadata.get("scriptType"));
        String inputSchema = StrUtil.blankToDefault(
                (String) metadata.getOrDefault("input_schema", metadata.get("inputSchema")), DEFAULT_INPUT_SCHEMA);

        String body = markdownContent.trim().substring(matcher.end()).trim();

        // 将 constraints 约束规则注入正文顶部
        StringBuilder scriptCode = new StringBuilder();
        Object constraints = metadata.get("constraints");
        if (constraints != null) {
            scriptCode.append("【核心约束与红线规则】：\n");
            if (constraints instanceof Collection<?> items) {
                for (Object item : items) {
                    scriptCode.append("- ").append(item).append("\n");
                }
            } else {
                scriptCode.append(constraints).append("\n");
            }
            scriptCode.append("\n");
        }
        scriptCode.append(body);

        if (StrUtil.isBlank(scriptType)) {
            if (body.contains("```groovy")) {
                scriptType = "GROOVY";
            } else if (body.contains("```javascript") || body.contains("```js")) {
                scriptType = "JAVASCRIPT";
            } else if (body.contains("```python")) {
                scriptType = "PYTHON";
            } else {
                scriptType = "SOP";
            }
        }

        return AiSkill.builder()
                .name(name.trim())
                .displayName(displayName.trim())
                .description(description.trim())
                .scriptType(scriptType.trim().toUpperCase())
                .scriptCode(scriptCode.toString().trim())
                .inputSchema(inputSchema.trim())
                .status(0)
                .build();
    }
}
