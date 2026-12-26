package com.example.myagent.core.plan;

import cn.hutool.core.util.StrUtil;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import com.example.myagent.common.enums.AiPlatformEnum;
import com.example.myagent.common.exception.ServiceException;
import com.example.myagent.config.ApiKeyProperties;
import com.example.myagent.core.AiModelFactory;
import com.example.myagent.domain.AiModel;
import com.example.myagent.mapper.AiModelMapper;
import com.example.myagent.service.SkillRegistry;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.deepseek.DeepSeekChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 单 Agent 自主任务执行器（对标原项目 AutonomousReActExecutor）：
 * 外层动态规划 Planner → 调度循环（内层 ReAct 由 Spring AI ToolCallingManager 驱动）
 * → 反思审查 Reflector → 事实账本汇总 Summarizer。
 * <p>
 * 三道安全护栏：全局最大迭代步数熔断、单步失败重试上限、前序事实压缩防爆上下文。
 * 所有 JDK / JDBC / SDK 阻塞调用通过 boundedElastic 隔离，不阻塞 Netty 事件循环。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AutonomousReActExecutor {

    private static final int MAX_STEP_RETRIES = 1;
    private static final int DEFAULT_MAX_ITERATIONS = 8;

    private final AiModelMapper aiModelMapper;
    private final ApiKeyProperties apiKeyProperties;
    private final AiModelFactory aiModelFactory;
    private final MethodToolCallbackProvider toolCallbackProvider;
    private final SkillRegistry skillRegistry;
    private final ObjectMapper objectMapper;

    private static final String PLANNER_PROMPT = """
            你是一位 AI 任务规划架构师（Planner）。
            请将用户的复杂目标拆解为 2 到 5 个逻辑严密、可按序执行的原子子任务。
            当前已挂载的可用工具集：
            %s

            【严格输出规范】：仅输出合法 JSON 数组，严禁包含 ```json 标记或多余解释，格式如下：
            [
              {"step": 1, "name": "清晰具体的单步执行目标", "toolName": "预期优先调用的工具名，纯推理填NONE", "acceptanceCriteria": "该步骤达标的验收标准"}
            ]
            """;

    private static final String REACT_EXECUTOR_PROMPT = """
            你是一位行动果断的 ReAct 执行官（Executor）。
            【用户全局目标】：%s
            【前序步骤已沉淀的核心事实】：
            %s

            请运用 ReAct（Thought 思考 -> Action 调用工具 -> Observation 观察结果）模式，
            专注完成以下【当前子任务】：
            - 步骤序号：Step %d
            - 任务内容：%s
            - 验收标准：%s
            请优先调用匹配的外部工具获取真实客观数据，严禁凭空捏造数值；
            先把简短思考写在回答开头，再给出本步结论。
            """;

    private static final String REFLECTOR_PROMPT = """
            你是一位严苛的质量审查专家（Reflector）。
            【用户全局目标】：%s
            【前序已完成事实】：%s
            【刚刚执行的子任务】：Step %d - %s（验收标准：%s）
            【内层 ReAct 实际产出】：%s
            【队列中剩余待办任务】：%s

            请严格以纯 JSON 对象输出审查结论（严禁包含 ```json 标记）：
            {
              "passed": true或false,
              "keyTakeaway": "提炼150字以内的核心事实摘要，保留关键数值与结论",
              "reason": "20字以内审查评语",
              "goalAchievedEarly": true或false（现有事实是否已足以回答全局目标）,
              "needReplan": true或false（是否需要替换剩余任务）,
              "newRemainingTasks": [当needReplan为true时给出替换后的任务数组，否则填[]]
            }
            """;

    private static final String SUMMARIZER_PROMPT = """
            你是一位报告总结官（Summarizer）。
            请严格基于以下自主执行过程中沉淀的客观事实账本，结构化、简洁地回答用户的初始目标，
            不要编造账本中不存在的数据：

            【全链路执行事实账本】：
            %s
            """;

    /** 执行自主任务，持续输出 Markdown 过程片段，最后一段为流式生成的最终报告 */
    public Flux<String> execute(String userGoal, Long modelId, Integer maxIterations, boolean useTools) {
        int limit = (maxIterations == null || maxIterations < 1 || maxIterations > 10)
                ? DEFAULT_MAX_ITERATIONS : maxIterations;
        return Flux.<String>create(sink -> {
            try {
                AiModel aiModel = resolveModel(modelId);
                ChatModel chatModel = aiModelFactory.getOrCreateChatModel(aiModel);
                ChatOptions baseOptions = buildOptions(aiModel, useTools);
                List<ToolCallback> tools = useTools ? collectTools() : List.of();
                String toolCatalog = formatToolCatalog(tools);

                ReActPlanState state = ReActPlanState.builder()
                        .userGoal(userGoal)
                        .maxIterations(limit)
                        .build();

                sink.next("> **[自主规划启动]** 正在结合已挂载工具拆解目标，制定全局执行计划…\n\n");
                List<PlanTask> initialTasks = doPlan(state, toolCatalog, chatModel);
                state.setTaskPool(initialTasks);
                sink.next(formatPlanView(initialTasks));

                while (state.hasPendingTasks()) {
                    state.setCurrentIteration(state.getCurrentIteration() + 1);
                    if (state.getCurrentIteration() > state.getMaxIterations()) {
                        sink.next(String.format("> **[安全护栏熔断]** 已达最大自主执行步数限制（%d 步），强制收敛并汇总已有结果…\n\n", limit));
                        break;
                    }
                    PlanTask current = state.nextPendingTask();
                    current.setStatus("RUNNING");
                    sink.next(String.format("> **[Step %d ReAct 启动]** %s\n\n", current.getStep(), current.getName()));

                    String raw = executeInnerReAct(state, current, chatModel, baseOptions);
                    current.setRawResult(raw);
                    sink.next(String.format("> **[Step %d 执行产出]** %s\n\n", current.getStep(),
                            StrUtil.maxLength(raw, 400)));

                    ReflectionResult reflection = doReflect(state, current, chatModel);
                    if (Boolean.TRUE.equals(reflection.getPassed())) {
                        current.setStatus("DONE");
                        current.setReflection(reflection.getReason());
                        current.setSummaryResult(StrUtil.blankToDefault(reflection.getKeyTakeaway(), raw));
                        sink.next(String.format("> **[Step %d 验收通过]** %s\n> 核心事实：%s\n\n",
                                current.getStep(), reflection.getReason(), current.getSummaryResult()));

                        if (Boolean.TRUE.equals(reflection.getGoalAchievedEarly())) {
                            sink.next("> **[目标提前达成]** 反思器确认现有事实已足够，跳过剩余冗余步骤。\n\n");
                            break;
                        }
                        if (Boolean.TRUE.equals(reflection.getNeedReplan())
                                && reflection.getNewRemainingTasks() != null
                                && !reflection.getNewRemainingTasks().isEmpty()) {
                            replaceRemainingTodoTasks(state.getTaskPool(), reflection.getNewRemainingTasks());
                            sink.next("> **[动态重规划触发]** 已基于新事实重构后续待办计划。\n\n");
                        }
                    } else {
                        int retries = current.getRetryCount() == null ? 0 : current.getRetryCount();
                        if (retries < MAX_STEP_RETRIES) {
                            current.setRetryCount(retries + 1);
                            current.setStatus("TODO");
                            sink.next(String.format("> **[Step %d 自愈重试]** 审查未通过（%s），发起第 %d 次修正…\n\n",
                                    current.getStep(), reflection.getReason(), current.getRetryCount()));
                        } else {
                            current.setStatus("FAILED");
                            current.setSummaryResult("执行失败已跳过：" + reflection.getReason());
                            sink.next(String.format("> **[Step %d 达到重试上限已跳过]** %s\n\n",
                                    current.getStep(), reflection.getReason()));
                        }
                    }
                }

                sink.next("---\n> **[全链路执行完毕]** 正在整合事实账本生成最终报告：\n\n");
                String summarySystem = String.format(SUMMARIZER_PROMPT, state.buildCompletedFactsSummary());
                Prompt summaryPrompt = new Prompt(List.of(
                        new SystemMessage(summarySystem),
                        new UserMessage(userGoal)
                ));
                chatModel.stream(summaryPrompt)
                        .doOnNext(resp -> {
                            if (resp.getResult() != null && resp.getResult().getOutput() != null) {
                                String chunk = resp.getResult().getOutput().getText();
                                if (StrUtil.isNotEmpty(chunk)) {
                                    sink.next(chunk);
                                }
                            }
                        })
                        .doOnComplete(sink::complete)
                        .doOnError(sink::error)
                        .subscribe();
            } catch (Exception e) {
                log.error("[AutonomousReActExecutor] 自主执行异常", e);
                sink.error(e);
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    // ==================== 四阶段子方法 ====================

    private List<PlanTask> doPlan(ReActPlanState state, String toolCatalog, ChatModel chatModel) {
        try {
            String rawJson = callText(chatModel, List.of(
                    new SystemMessage(String.format(PLANNER_PROMPT, toolCatalog)),
                    new UserMessage(state.getUserGoal())
            ), null);
            List<PlanTask> tasks = parseTaskList(cleanJson(rawJson));
            if (tasks.isEmpty()) {
                return fallbackSingleTask(state.getUserGoal());
            }
            int idx = 1;
            for (PlanTask t : tasks) {
                t.setStep(idx++);
                t.setStatus("TODO");
                t.setRetryCount(0);
            }
            return tasks;
        } catch (Exception e) {
            log.warn("[AutonomousReActExecutor] 规划 JSON 解析失败，降级为单步任务: {}", e.getMessage());
            return fallbackSingleTask(state.getUserGoal());
        }
    }

    private String executeInnerReAct(ReActPlanState state, PlanTask current,
                                     ChatModel chatModel, ChatOptions options) {
        try {
            String sysPrompt = String.format(REACT_EXECUTOR_PROMPT,
                    state.getUserGoal(),
                    state.buildCompletedFactsSummary(),
                    current.getStep(),
                    current.getName(),
                    StrUtil.blankToDefault(current.getAcceptanceCriteria(), "结果准确有效"));
            return callText(chatModel, List.of(
                    new SystemMessage(sysPrompt),
                    new UserMessage("请立即开始执行 Step " + current.getStep() + "：" + current.getName())
            ), options);
        } catch (Exception e) {
            log.warn("[AutonomousReActExecutor] Step {} 执行异常: {}", current.getStep(), e.getMessage());
            return "工具或模型调用异常：" + e.getMessage();
        }
    }

    private ReflectionResult doReflect(ReActPlanState state, PlanTask current, ChatModel chatModel) {
        try {
            List<PlanTask> remaining = state.getTaskPool().stream()
                    .filter(t -> "TODO".equalsIgnoreCase(t.getStatus()))
                    .toList();
            String sysPrompt = String.format(REFLECTOR_PROMPT,
                    state.getUserGoal(),
                    StrUtil.maxLength(state.buildCompletedFactsSummary(), 1200),
                    current.getStep(),
                    current.getName(),
                    StrUtil.blankToDefault(current.getAcceptanceCriteria(), "结果有效"),
                    StrUtil.maxLength(current.getRawResult(), 1500),
                    objectMapper.writeValueAsString(remaining));
            String rawJson = callText(chatModel, List.of(
                    new SystemMessage(sysPrompt),
                    new UserMessage("请仅输出审查结论 JSON。")
            ), null);
            ReflectionResult parsed = objectMapper.readValue(cleanJson(rawJson), ReflectionResult.class);
            if (parsed == null || parsed.getPassed() == null) {
                return defaultPassReflection(current);
            }
            return parsed;
        } catch (Exception e) {
            log.warn("[AutonomousReActExecutor] Step {} 反思解析失败，默认通过: {}", current.getStep(), e.getMessage());
            return defaultPassReflection(current);
        }
    }

    private ReflectionResult defaultPassReflection(PlanTask current) {
        return ReflectionResult.builder()
                .passed(true)
                .keyTakeaway(StrUtil.maxLength(current.getRawResult(), 180))
                .reason("执行完成")
                .goalAchievedEarly(false)
                .needReplan(false)
                .build();
    }

    private void replaceRemainingTodoTasks(List<PlanTask> pool, List<PlanTask> newTasks) {
        pool.removeIf(t -> "TODO".equalsIgnoreCase(t.getStatus()));
        int nextStep = pool.size() + 1;
        for (PlanTask nt : newTasks) {
            nt.setStep(nextStep++);
            nt.setStatus("TODO");
            nt.setRetryCount(0);
            pool.add(nt);
        }
    }

    // ==================== 基础设施 ====================

    private String callText(ChatModel chatModel, List<Message> messages, ChatOptions options) {
        Prompt prompt = options == null ? new Prompt(messages) : new Prompt(messages, options);
        return StrUtil.blankToDefault(
                chatModel.call(prompt).getResult().getOutput().getText(), "");
    }

    private List<ToolCallback> collectTools() {
        List<ToolCallback> callbacks = new ArrayList<>();
        callbacks.addAll(List.of(toolCallbackProvider.getToolCallbacks()));
        callbacks.addAll(skillRegistry.getToolCallbacks());
        return callbacks;
    }

    private ChatOptions buildOptions(AiModel aiModel, boolean useTools) {
        List<ToolCallback> callbacks = useTools ? collectTools() : List.of();
        return switch (AiPlatformEnum.validatePlatform(aiModel.getPlatform())) {
            case DASHSCOPE -> DashScopeChatOptions.builder()
                    .model(aiModel.getModel()).temperature(aiModel.getTemperature())
                    .toolCallbacks(callbacks).build();
            case DEEP_SEEK -> DeepSeekChatOptions.builder()
                    .model(aiModel.getModel()).temperature(aiModel.getTemperature())
                    .toolCallbacks(callbacks).build();
            default -> throw new ServiceException(400, "暂不支持的平台：" + aiModel.getPlatform());
        };
    }

    private AiModel resolveModel(Long modelId) {
        AiModel aiModel = aiModelMapper.selectById(modelId);
        if (aiModel == null) {
            throw new ServiceException(400, "模型不存在，id=" + modelId);
        }
        if (StrUtil.isNotBlank(aiModel.getApikey())) {
            return aiModel;
        }
        String key = switch (AiPlatformEnum.validatePlatform(aiModel.getPlatform())) {
            case DASHSCOPE -> apiKeyProperties.getDashscope();
            case DEEP_SEEK -> apiKeyProperties.getDeepseek();
            default -> null;
        };
        if (StrUtil.isBlank(key)) {
            throw new ServiceException(400, "未配置平台密钥：" + aiModel.getPlatform());
        }
        aiModel.setApikey(key);
        return aiModel;
    }

    private List<PlanTask> parseTaskList(String json) throws Exception {
        String clean = cleanJson(json);
        if (clean.startsWith("{") && clean.contains("\"tasks\"")) {
            var node = objectMapper.readTree(clean).get("tasks");
            return node == null ? List.of() : objectMapper.readValue(node.toString(), new TypeReference<List<PlanTask>>() {});
        }
        return objectMapper.readValue(clean, new TypeReference<List<PlanTask>>() {});
    }

    private List<PlanTask> fallbackSingleTask(String goal) {
        return List.of(PlanTask.builder()
                .step(1).name(goal).toolName("NONE")
                .acceptanceCriteria("结果准确有效").status("TODO").retryCount(0).build());
    }

    private String formatToolCatalog(List<ToolCallback> tools) {
        if (tools.isEmpty()) {
            return "（当前未挂载工具，请依靠模型自身推理）";
        }
        return tools.stream()
                .filter(t -> t != null && t.getToolDefinition() != null)
                .map(t -> "- " + t.getToolDefinition().name() + "：" + t.getToolDefinition().description())
                .collect(Collectors.joining("\n"));
    }

    private String formatPlanView(List<PlanTask> tasks) {
        StringBuilder sb = new StringBuilder("> **[已生成自主执行计划]** 共拆解为 " + tasks.size() + " 个原子步骤：\n");
        for (PlanTask t : tasks) {
            sb.append(String.format("> - Step %d [%s]：%s（拟调工具：%s | 验收标准：%s）\n",
                    t.getStep(), t.getStatus(), t.getName(),
                    StrUtil.blankToDefault(t.getToolName(), "模型推理"),
                    StrUtil.blankToDefault(t.getAcceptanceCriteria(), "结果准确有效")));
        }
        return sb.append("\n").toString();
    }

    private String cleanJson(String text) {
        if (StrUtil.isBlank(text)) {
            return "[]";
        }
        return text.replaceAll("(?s)^\\s*```(?:json)?\\s*", "")
                .replaceAll("(?s)\\s*```\\s*$", "")
                .trim();
    }
}
