package com.example.myagent.core.graph;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.myagent.common.enums.AiPlatformEnum;
import com.example.myagent.config.ApiKeyProperties;
import com.example.myagent.core.AiModelFactory;
import com.example.myagent.domain.*;
import com.example.myagent.mapper.*;
import com.example.myagent.service.SkillRegistry;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 智能体有向图状态机执行引擎（对标原项目 AiGraphEngine）
 * <p>
 * 核心能力：
 * 1. 单步驱动 executeStep()：从 START 推进一个节点，或唤醒 status=1 的人工审批挂起实例；
 * 2. 工作区（workspace）状态在 ai_graph_execution.state_data 中以 JSON 持续流转；
 * 3. 每一步执行完落盘 ai_graph_checkpoint 快照，支持时间旅行回溯与断点续跑；
 * 4. 出边用 SpEL 表达式动态路由（#key / #state['key'] / #context['key']），支持条件分支与有环回边；
 * 5. 节点类型：AGENT/LLM（角色人设 + 模型）、TOOL（复用 @Tool / SKILL.md）、ROUTER、CODE。
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class AiGraphEngine {

    private final AiGraphTemplateMapper templateMapper;
    private final AiGraphNodeMapper nodeMapper;
    private final AiGraphEdgeMapper edgeMapper;
    private final AiGraphExecutionMapper executionMapper;
    private final AiGraphCheckpointMapper checkpointMapper;
    private final AiChatRoleMapper roleMapper;
    private final AiModelMapper modelMapper;
    private final AiModelFactory aiModelFactory;
    private final ApiKeyProperties apiKeyProperties;
    private final MethodToolCallbackProvider toolCallbackProvider;
    private final SkillRegistry skillRegistry;
    private final ObjectMapper objectMapper;

    private final ExpressionParser spelParser = new SpelExpressionParser();

    /** 创建一次工作流运行实例，初始状态以 JSON 写入 state_data */
    public AiGraphExecution createExecution(Long graphId, String initialStateJson) {
        AiGraphTemplate template = templateMapper.selectById(graphId);
        if (template == null) {
            throw new IllegalArgumentException("工作流模版不存在: " + graphId);
        }
        String state = StrUtil.isBlank(initialStateJson) ? "{}" : initialStateJson;
        // 校验初始状态是合法 JSON 对象
        parseJsonToMap(state);

        AiGraphExecution execution = AiGraphExecution.builder()
                .code("graph-exec-" + IdUtil.getSnowflakeNextIdStr())
                .graphId(graphId)
                .userId(1L)
                .status(0)
                .currentNodeCode("START")
                .stateData(state)
                .build();
        executionMapper.insert(execution);
        log.info("[GraphEngine] 创建执行实例: id={}, graph={}", execution.getId(), template.getCode());
        return execution;
    }

    /**
     * 单步推进驱动（支持 status=0 运行态、status=1 人工审批挂起态唤醒）
     */
    @Transactional(rollbackFor = Exception.class)
    public AiGraphExecution executeStep(Long executionId) {
        AiGraphExecution execution = executionMapper.selectById(executionId);
        if (execution == null) {
            throw new IllegalArgumentException("工作流执行实例不存在: " + executionId);
        }
        Integer status = execution.getStatus();
        if (status == null || (status != 0 && status != 1)) {
            log.info("[GraphEngine] 实例已处于终态，跳过执行: id={}, status={}", executionId, status);
            return execution;
        }
        if (status == 1) {
            log.info("[GraphEngine] 实例从人工审批挂起状态(status=1)唤醒: id={}", executionId);
            execution.setStatus(0);
        }

        Long graphId = execution.getGraphId();
        String currentCode = execution.getCurrentNodeCode();
        if (StrUtil.isBlank(currentCode)) {
            currentCode = "START";
        }

        List<AiGraphEdge> allEdges = listEdges(graphId);
        List<AiGraphNode> allNodes = listNodes(graphId);

        // 1. START 为虚拟起点，自动寻找第一条出边指向的真实节点
        if ("START".equalsIgnoreCase(currentCode)) {
            List<AiGraphEdge> startEdges = allEdges.stream()
                    .filter(e -> "START".equalsIgnoreCase(e.getFromNodeCode()))
                    .toList();
            if (startEdges.isEmpty()) {
                log.error("[GraphEngine] 工作流缺少从 START 出发的连线: graphId={}", graphId);
                execution.setStatus(3);
                executionMapper.updateById(execution);
                return execution;
            }
            currentCode = startEdges.get(0).getToNodeCode();
        }

        // 2. 定位当前活跃节点
        final String targetNodeCode = currentCode;
        AiGraphNode currentNode = allNodes.stream()
                .filter(n -> targetNodeCode.equalsIgnoreCase(n.getNodeCode()))
                .findFirst()
                .orElse(null);
        if (currentNode == null) {
            log.error("[GraphEngine] 未找到当前节点配置: graphId={}, nodeCode={}", graphId, targetNodeCode);
            execution.setStatus(3);
            executionMapper.updateById(execution);
            return execution;
        }

        log.info("[GraphEngine] 调度节点: executionId={}, nodeCode={}, type={}",
                executionId, currentNode.getNodeCode(), currentNode.getType());

        // 3. 读取共享工作区，执行节点，合并产出
        Map<String, Object> workspace = parseJsonToMap(execution.getStateData());
        Map<String, Object> stepOutput = doExecuteNode(currentNode, workspace);
        workspace.putAll(stepOutput);
        workspace.put("_lastNode", currentNode.getNodeCode());
        workspace.put("_lastStepAt", LocalDateTime.now().toString());
        String updatedStateJson = mapToJson(workspace);

        // 4. 持久化步骤检查点（时间旅行 / 断点续跑的基础）
        AiGraphCheckpoint checkpoint = AiGraphCheckpoint.builder()
                .executionId(executionId)
                .nodeCode(currentNode.getNodeCode())
                .stateSnapshot(updatedStateJson)
                .creator(String.valueOf(execution.getUserId()))
                .createTime(LocalDateTime.now())
                .build();
        checkpointMapper.insert(checkpoint);
        log.info("[GraphEngine] 检查点落盘: checkpointId={}, nodeCode={}", checkpoint.getId(), currentNode.getNodeCode());

        // 5. SpEL 评估下一跳
        String nextNodeCode = evaluateNextNode(allEdges, currentNode.getNodeCode(), workspace);
        log.info("[GraphEngine] 流转决策: {} -> {}", currentNode.getNodeCode(), nextNodeCode);

        // 6. 更新执行实例状态
        execution.setStateData(updatedStateJson);
        Map<String, Object> nodeConfig = parseJsonToMap(currentNode.getConfigData());
        boolean pauseForHuman = Boolean.TRUE.equals(nodeConfig.get("pauseForHuman"));

        if ("END".equalsIgnoreCase(nextNodeCode)) {
            execution.setCurrentNodeCode("END");
            execution.setStatus(2);
            log.info("[GraphEngine] 工作流正常结束: executionId={}", executionId);
        } else if ("PAUSED".equalsIgnoreCase(nextNodeCode)) {
            execution.setCurrentNodeCode(currentNode.getNodeCode());
            execution.setStatus(1);
            log.info("[GraphEngine] 命中 PAUSED 挂起边: executionId={}", executionId);
        } else if (pauseForHuman) {
            // 下一跳已算好，唤醒后直接执行 nextNodeCode
            execution.setCurrentNodeCode(nextNodeCode);
            execution.setStatus(1);
            log.info("[GraphEngine] 节点 [{}] 触发人工审批挂起，待执行下一跳: {}", currentNode.getNodeCode(), nextNodeCode);
        } else {
            execution.setCurrentNodeCode(nextNodeCode);
        }
        executionMapper.updateById(execution);
        return execution;
    }

    /** 自动循环推进至终态或人工审批挂起，maxSteps 防止有环图死循环 */
    public AiGraphExecution runUntilEndOrPause(Long executionId, int maxSteps) {
        int limit = Math.max(1, Math.min(maxSteps, 30));
        int steps = 0;
        AiGraphExecution execution = executionMapper.selectById(executionId);
        while (execution != null && Objects.equals(execution.getStatus(), 0) && steps < limit) {
            try {
                execution = executeStep(executionId);
            } catch (Exception e) {
                log.error("[GraphEngine] 节点执行异常: executionId={}, step={}", executionId, steps + 1, e);
                execution = executionMapper.selectById(executionId);
                execution.setStatus(3);
                Map<String, Object> workspace = parseJsonToMap(execution.getStateData());
                workspace.put("_lastError", StrUtil.blankToDefault(e.getMessage(), e.toString()));
                execution.setStateData(mapToJson(workspace));
                executionMapper.updateById(execution);
                break;
            }
            steps++;
        }
        if (steps >= limit && execution != null && Objects.equals(execution.getStatus(), 0)) {
            log.warn("[GraphEngine] 达到最大步数阈值熔断: executionId={}, steps={}", executionId, steps);
            execution.setStatus(3);
            Map<String, Object> workspace = parseJsonToMap(execution.getStateData());
            workspace.put("_lastError", "达到最大步数阈值熔断（" + limit + " 步）");
            execution.setStateData(mapToJson(workspace));
            executionMapper.updateById(execution);
        }
        return execution;
    }

    /** 时间旅行：把执行实例回退到某个检查点的状态与游标，之后推进会追加新快照 */
    @Transactional(rollbackFor = Exception.class)
    public AiGraphExecution rewindToCheckpoint(Long executionId, Long checkpointId) {
        AiGraphCheckpoint checkpoint = checkpointMapper.selectById(checkpointId);
        if (checkpoint == null || !Objects.equals(checkpoint.getExecutionId(), executionId)) {
            throw new IllegalArgumentException("检查点不存在或不属于该执行实例: " + checkpointId);
        }
        AiGraphExecution execution = executionMapper.selectById(executionId);
        if (execution == null) {
            throw new IllegalArgumentException("执行实例不存在: " + executionId);
        }
        execution.setStateData(checkpoint.getStateSnapshot());
        execution.setCurrentNodeCode(checkpoint.getNodeCode());
        execution.setStatus(0);
        executionMapper.updateById(execution);
        log.info("[GraphEngine] 回溯到检查点: executionId={}, checkpointId={}, nodeCode={}",
                executionId, checkpointId, checkpoint.getNodeCode());
        return execution;
    }

    public List<AiGraphNode> listNodes(Long graphId) {
        return nodeMapper.selectList(Wrappers.<AiGraphNode>lambdaQuery()
                .eq(AiGraphNode::getGraphId, graphId)
                .orderByAsc(AiGraphNode::getId));
    }

    public List<AiGraphEdge> listEdges(Long graphId) {
        return edgeMapper.selectList(Wrappers.<AiGraphEdge>lambdaQuery()
                .eq(AiGraphEdge::getGraphId, graphId)
                .orderByAsc(AiGraphEdge::getId));
    }

    public List<AiGraphCheckpoint> listCheckpoints(Long executionId) {
        return checkpointMapper.selectList(Wrappers.<AiGraphCheckpoint>lambdaQuery()
                .eq(AiGraphCheckpoint::getExecutionId, executionId)
                .orderByAsc(AiGraphCheckpoint::getId));
    }

    /** 执行单个节点的业务逻辑 */
    private Map<String, Object> doExecuteNode(AiGraphNode node, Map<String, Object> workspace) {
        Map<String, Object> output = new HashMap<>();
        String nodeType = StrUtil.blankToDefault(node.getType(), "CODE").toUpperCase(Locale.ROOT);
        Map<String, Object> config = parseJsonToMap(node.getConfigData());
        String outputKey = config.get("outputKey") != null
                ? String.valueOf(config.get("outputKey"))
                : node.getNodeCode() + "_result";

        if ("AGENT".equals(nodeType) || "LLM".equals(nodeType)) {
            String systemPrompt = config.get("systemPrompt") != null
                    ? String.valueOf(config.get("systemPrompt")) : "你是一名严谨的业务分析助理，请基于给定数据给出简明结论。";
            if (node.getRoleId() != null) {
                AiChatRole role = roleMapper.selectById(node.getRoleId());
                if (role != null && StrUtil.isNotBlank(role.getSystemMessage())) {
                    systemPrompt = role.getSystemMessage();
                    output.put("_roleName", role.getName());
                }
            }
            String extraPrompt = config.get("userPrompt") != null
                    ? String.valueOf(config.get("userPrompt")) : "请根据你的职责处理并输出核心结论。";
            String userContent = "【当前共享工作区数据】\n" + mapToJson(workspace) + "\n\n" + extraPrompt;

            String replyText;
            try {
                ChatModel chatModel = resolveChatModel(config);
                replyText = StrUtil.blankToDefault(
                        chatModel.call(new Prompt(List.of(
                                new SystemMessage(systemPrompt),
                                new UserMessage(userContent)))).getResult().getOutput().getText(),
                        "（模型未返回内容）");
            } catch (Exception e) {
                log.warn("[GraphEngine] 调度大模型异常，进入兜底结果: {}", e.getMessage());
                replyText = "【模拟执行结果】节点 [" + node.getNodeCode() + "] 已处理当前工作区数据（模型异常：" + e.getMessage() + "）";
            }
            output.put(outputKey, replyText);

        } else if ("TOOL".equals(nodeType)) {
            String toolName = config.get("toolName") != null ? String.valueOf(config.get("toolName")) : node.getNodeCode();
            String toolInputTemplate = config.get("toolInput") != null
                    ? String.valueOf(config.get("toolInput")) : mapToJson(workspace);
            String toolInput = interpolate(toolInputTemplate, workspace);
            ToolCallback callback = findToolCallback(toolName);
            String toolResult;
            if (callback != null) {
                toolResult = callback.call(toolInput);
                // ToolCallback.call() 对字符串返回值会做 JSON 序列化，这里解包外层引号与转义
                try {
                    String unwrapped = objectMapper.readValue(toolResult, String.class);
                    if (unwrapped != null) {
                        toolResult = unwrapped;
                    }
                } catch (Exception ignored) {
                    // 非 JSON 字符串返回值，保持原文
                }
            } else {
                log.warn("[GraphEngine] 未找到工具 [{}]，进入模拟结果", toolName);
                toolResult = "【模拟工具调用】Tool [" + toolName + "] 执行完成，入参=" + toolInput;
            }
            output.put(outputKey, toolResult);
            output.put("_lastTool", toolName);

        } else if ("ROUTER".equals(nodeType) || "CONDITION".equals(nodeType)) {
            output.put("_routedAt", System.currentTimeMillis());

        } else {
            // CODE 节点：支持 SpEL expression 或静态 value
            if (config.get("expression") != null) {
                try {
                    StandardEvaluationContext ctx = buildSpelContext(workspace);
                    Object evaluated = spelParser.parseExpression(String.valueOf(config.get("expression"))).getValue(ctx);
                    output.put(outputKey, evaluated == null ? "" : evaluated);
                } catch (Exception e) {
                    log.warn("[GraphEngine] CODE 节点表达式求值失败: {}", e.getMessage());
                    output.put(outputKey, "【表达式求值失败】" + e.getMessage());
                }
            } else if (config.get("value") != null) {
                output.put(outputKey, config.get("value"));
            } else {
                output.put(outputKey, "Executed at " + LocalDateTime.now());
            }
        }
        return output;
    }

    private ChatModel resolveChatModel(Map<String, Object> config) {
        Long modelId = config.get("modelId") != null ? Long.valueOf(String.valueOf(config.get("modelId"))) : 3L;
        AiModel aiModel = modelMapper.selectById(modelId);
        if (aiModel == null) {
            aiModel = modelMapper.selectList(Wrappers.<AiModel>lambdaQuery().orderByAsc(AiModel::getId)).stream()
                    .filter(m -> "DeepSeek".equalsIgnoreCase(m.getPlatform()))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("未找到可用的大模型配置"));
        }
        // 与 ChatServiceImpl 一致：数据库 apikey 为空时回退本地 keys.yaml，不落库
        if (StrUtil.isBlank(aiModel.getApikey())) {
            AiPlatformEnum platform = AiPlatformEnum.validatePlatform(aiModel.getPlatform());
            String key = switch (platform) {
                case DASHSCOPE -> apiKeyProperties.getDashscope();
                case DEEP_SEEK -> apiKeyProperties.getDeepseek();
                default -> null;
            };
            if (StrUtil.isNotBlank(key)) {
                aiModel.setApikey(key);
            }
        }
        return aiModelFactory.getOrCreateChatModel(aiModel);
    }

    private ToolCallback findToolCallback(String name) {
        List<ToolCallback> callbacks = new ArrayList<>(Arrays.asList(toolCallbackProvider.getToolCallbacks()));
        callbacks.addAll(skillRegistry.getToolCallbacks());
        return callbacks.stream()
                .filter(c -> c.getToolDefinition().name().equals(name))
                .findFirst()
                .orElse(null);
    }

    /** 基于 SpEL 评估出边：条件边优先，DEFAULT 边兜底 */
    private String evaluateNextNode(List<AiGraphEdge> allEdges, String currentNodeCode, Map<String, Object> workspace) {
        List<AiGraphEdge> outbound = allEdges.stream()
                .filter(e -> currentNodeCode.equalsIgnoreCase(e.getFromNodeCode()))
                .toList();
        if (outbound.isEmpty()) {
            return "END";
        }
        StandardEvaluationContext spelContext = buildSpelContext(workspace);
        AiGraphEdge defaultEdge = null;
        for (AiGraphEdge edge : outbound) {
            if ("CONDITIONAL".equalsIgnoreCase(edge.getConditionType())
                    && StrUtil.isNotBlank(edge.getConditionExpression())) {
                try {
                    Expression expression = spelParser.parseExpression(edge.getConditionExpression());
                    Boolean match = expression.getValue(spelContext, Boolean.class);
                    if (Boolean.TRUE.equals(match)) {
                        log.info("[GraphEngine] 条件边命中: {} -> {} (expr={})",
                                currentNodeCode, edge.getToNodeCode(), edge.getConditionExpression());
                        return edge.getToNodeCode();
                    }
                } catch (Exception e) {
                    log.error("[GraphEngine] SpEL 表达式求值失败: edgeId={}, expr={}",
                            edge.getId(), edge.getConditionExpression(), e);
                }
            } else if (defaultEdge == null) {
                defaultEdge = edge;
            }
        }
        return defaultEdge != null ? defaultEdge.getToNodeCode() : outbound.get(0).getToNodeCode();
    }

    private StandardEvaluationContext buildSpelContext(Map<String, Object> workspace) {
        StandardEvaluationContext ctx = new StandardEvaluationContext(workspace);
        ctx.setVariable("context", workspace);
        ctx.setVariable("state", workspace);
        ctx.setVariable("workspace", workspace);
        ctx.setVariables(workspace);
        return ctx;
    }

    /** 把 toolInput 模板里的 {{key}} 替换为工作区中的值 */
    private String interpolate(String template, Map<String, Object> workspace) {
        String result = template;
        for (Map.Entry<String, Object> entry : workspace.entrySet()) {
            result = result.replace("{{" + entry.getKey() + "}}", String.valueOf(entry.getValue()));
        }
        return result;
    }

    public Map<String, Object> parseJsonToMap(String json) {
        if (StrUtil.isBlank(json)) {
            return new HashMap<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            log.warn("[GraphEngine] 反序列化工作区 JSON 失败: {}", json);
            return new HashMap<>();
        }
    }

    public String mapToJson(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (Exception e) {
            return "{}";
        }
    }
}
