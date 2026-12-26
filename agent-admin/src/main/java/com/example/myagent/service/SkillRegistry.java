package com.example.myagent.service;

import com.example.myagent.domain.AiSkill;
import com.example.myagent.skill.DynamicSkillToolCallback;
import com.example.myagent.skill.SkillScriptExecutor;
import com.example.myagent.splitter.SkillMarkdownParser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * 动态技能热加载注册中心。
 * <p>
 * 每 2 秒扫描 skills-dir 下的 .md 文件：
 * - 新增或修改（按 lastModifiedTime + size 判断）→ 重新解析并替换缓存
 * - 删除 → 从缓存移除
 * 每次对话构建 ChatOptions 时，把缓存里的技能包装成 DynamicSkillToolCallback 挂进工具列表，
 * 因此「丢一个 .md 文件 → 立即能被模型调用」，无需改 Java、无需重启服务。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SkillRegistry {

    private final SkillScriptExecutor scriptExecutor;

    @Value("${my-agent.skills-dir:D:/my-agent/skills}")
    private String skillsDir;

    /** 技能名 -> 解析后的 AiSkill */
    private final Map<String, AiSkill> skills = new ConcurrentHashMap<>();
    /** 文件名 -> 文件指纹（lastModified:size）与对应的技能名，用于增量热加载 */
    private final Map<String, String> fingerprints = new ConcurrentHashMap<>();
    private final Map<String, String> keyToSkillName = new ConcurrentHashMap<>();

    @Scheduled(initialDelay = 0, fixedDelay = 2000)
    public void refresh() {
        Path dir = Path.of(skillsDir);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            log.warn("[SkillRegistry] 无法创建技能目录 {}: {}", dir, e.getMessage());
            return;
        }

        Map<String, Boolean> seen = new ConcurrentHashMap<>();
        try (Stream<Path> stream = Files.list(dir)) {
            List<Path> files = stream.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase().endsWith(".md"))
                    .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                    .toList();

            for (Path file : files) {
                String key = file.getFileName().toString();
                try {
                    String fp = Files.getLastModifiedTime(file).toMillis() + ":" + Files.size(file);
                    seen.put(key, true);
                    if (fp.equals(fingerprints.get(key))) {
                        continue;
                    }
                    AiSkill skill = SkillMarkdownParser.parse(Files.readString(file, StandardCharsets.UTF_8));
                    skills.put(skill.getName(), skill);
                    fingerprints.put(key, fp);
                    keyToSkillName.put(key, skill.getName());
                    log.info("[SkillRegistry] 热加载技能: file={}, name={}, type={}", key, skill.getName(), skill.getScriptType());
                } catch (Exception e) {
                    log.warn("[SkillRegistry] 跳过无效技能文件 {}: {}", key, e.getMessage());
                }
            }
        } catch (IOException e) {
            log.warn("[SkillRegistry] 扫描技能目录失败: {}", e.getMessage());
            return;
        }

        // 清理已被删除或改名的文件对应的技能
        fingerprints.keySet().removeIf(key -> {
            if (!seen.containsKey(key)) {
                String oldName = keyToSkillName.get(key);
                if (oldName != null) {
                    skills.remove(oldName);
                }
                log.info("[SkillRegistry] 移除技能文件: {}", key);
                return true;
            }
            return false;
        });
        keyToSkillName.keySet().removeIf(key -> !seen.containsKey(key));
    }

    /** 返回全部已加载的动态技能 ToolCallback */
    public List<ToolCallback> getToolCallbacks() {
        List<ToolCallback> callbacks = new ArrayList<>();
        for (AiSkill skill : skills.values()) {
            callbacks.add(new DynamicSkillToolCallback(skill, scriptExecutor::execute));
        }
        return callbacks;
    }

    /** 返回技能清单，供 /api/skills 展示 */
    public List<AiSkill> listSkills() {
        return skills.values().stream()
                .sorted(Comparator.comparing(AiSkill::getName))
                .toList();
    }

    public String getSkillsDir() {
        return skillsDir;
    }
}
