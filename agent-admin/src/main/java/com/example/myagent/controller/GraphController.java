package com.example.myagent.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.myagent.common.exception.enums.GlobalErrorCodeConstants;
import com.example.myagent.common.pojo.CommonResult;
import com.example.myagent.core.graph.AiGraphEngine;
import com.example.myagent.domain.*;
import com.example.myagent.mapper.AiGraphEdgeMapper;
import com.example.myagent.mapper.AiGraphExecutionMapper;
import com.example.myagent.mapper.AiGraphNodeMapper;
import com.example.myagent.mapper.AiGraphTemplateMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.*;

/**
 * 工作流图引擎接口：模版、运行实例、单步推进、人工审批唤醒与检查点回溯
 * <p>
 * WebFlux 下引擎内部包含 JDBC 与同步 ChatModel.call()，必须整体隔离到
 * Schedulers.boundedElastic()，否则会触发 block()/blockFirst() are blocking 异常。
 */
@RestController
@RequestMapping("/api/graph")
@RequiredArgsConstructor
@Slf4j
public class GraphController {

    private final AiGraphEngine engine;
    private final AiGraphTemplateMapper templateMapper;
    private final AiGraphNodeMapper nodeMapper;
    private final AiGraphEdgeMapper edgeMapper;
    private final AiGraphExecutionMapper executionMapper;

    @GetMapping("/templates")
    public Mono<CommonResult<List<AiGraphTemplate>>> templates() {
        return bounded(() -> CommonResult.success(templateMapper.selectList(
                Wrappers.<AiGraphTemplate>lambdaQuery().orderByAsc(AiGraphTemplate::getId))));
    }

    /** 幂等初始化演示工作流：TOOL + AGENT + SpEL 条件分支 + 人工审批 + 有环回边 */
    @PostMapping("/seed")
    public Mono<CommonResult<Map<String, Object>>> seed() {
        return bounded(() -> {
            AiGraphTemplate template = templateMapper.selectOne(Wrappers.<AiGraphTemplate>lambdaQuery()
                    .eq(AiGraphTemplate::getCode, "demo_loan_audit_graph"));
            boolean created = false;
            if (template == null) {
                template = AiGraphTemplate.builder()
                        .code("demo_loan_audit_graph")
                        .name("贷款收益与风险审核工作流")
                        .description("TOOL 查天气与算利息 → AGENT 风控审核（人工审批挂起）→ SpEL 条件分流大额复核 → 汇总报告；支持 needRecalc 有环回边")
                        .status(0)
                        .build();
                templateMapper.insert(template);
                seedGraph(template.getId());
                created = true;
                log.info("[GraphController] 已初始化演示工作流: templateId={}", template.getId());
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("created", created);
            result.put("templateId", template.getId());
            result.put("code", template.getCode());
            return CommonResult.success(result);
        });
    }

    private void seedGraph(Long gid) {
        saveNode(gid, "weather_check", "实时天气查询", "TOOL", cfg(
                "toolName", "weather_query",
                "toolInput", "{\"location\":\"{{city}}\"}",
                "outputKey", "weather_result"));
        saveNode(gid, "interest_calc", "单利利息计算", "TOOL", cfg(
                "toolName", "simple_interest_calculator",
                "toolInput", "{\"principal\":{{principal}},\"annualRatePercent\":{{annualRatePercent}},\"years\":{{years}}}",
                "outputKey", "interest_result"));
        saveNode(gid, "risk_audit", "风控初审（人工审批点）", "AGENT", cfg(
                "systemPrompt", "你是银行贷款风控初审员。基于共享工作区数据，用不超过 80 字给出一句风险结论，并明确写出利息金额。",
                "outputKey", "risk_summary",
                "pauseForHuman", true,
                "modelId", 3));
        saveNode(gid, "high_value_review", "大额利息主管复核", "AGENT", cfg(
                "systemPrompt", "你是高级风控主管。该笔业务利息超过 500 元，请结合工作区数据给出一句复核放行意见。",
                "outputKey", "review_opinion",
                "modelId", 3));
        saveNode(gid, "final_summary", "最终报告生成", "AGENT", cfg(
                "systemPrompt", "你是业务报告撰写人。请合并天气、利息、风控与复核结论，输出不超过 100 字的最终报告，禁止编造未出现的数据。",
                "outputKey", "final_report",
                "modelId", 3));

        saveEdge(gid, "START", "weather_check", "DEFAULT", null);
        saveEdge(gid, "weather_check", "interest_calc", "DEFAULT", null);
        saveEdge(gid, "interest_calc", "risk_audit", "DEFAULT", null);
        saveEdge(gid, "risk_audit", "high_value_review", "CONDITIONAL", "#interest > 500");
        saveEdge(gid, "risk_audit", "final_summary", "DEFAULT", null);
        saveEdge(gid, "high_value_review", "final_summary", "DEFAULT", null);
        saveEdge(gid, "final_summary", "END", "DEFAULT", null);
        saveEdge(gid, "final_summary", "interest_calc", "CONDITIONAL", "#needRecalc == true");
    }

    private void saveNode(Long gid, String code, String name, String type, String configData) {
        nodeMapper.insert(AiGraphNode.builder()
                .graphId(gid).nodeCode(code).name(name).type(type).configData(configData).build());
    }

    private void saveEdge(Long gid, String from, String to, String conditionType, String expression) {
        edgeMapper.insert(AiGraphEdge.builder()
                .graphId(gid).fromNodeCode(from).toNodeCode(to)
                .conditionType(conditionType).conditionExpression(expression).build());
    }

    private String cfg(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return engine.mapToJson(map);
    }

    @GetMapping("/templates/{id}")
    public Mono<CommonResult<Map<String, Object>>> templateDetail(@PathVariable Long id) {
        return bounded(() -> {
            AiGraphTemplate template = templateMapper.selectById(id);
            if (template == null) {
                return CommonResult.error(GlobalErrorCodeConstants.BAD_REQUEST.getCode(), "工作流模版不存在: " + id);
            }
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("template", template);
            data.put("nodes", engine.listNodes(id));
            data.put("edges", engine.listEdges(id));
            return CommonResult.success(data);
        });
    }

    @PostMapping("/executions")
    public Mono<CommonResult<AiGraphExecution>> createExecution(@RequestBody(required = false) Map<String, Object> body) {
        return bounded(() -> {
            Long graphId = body == null || body.get("graphId") == null
                    ? templateMapper.selectList(Wrappers.<AiGraphTemplate>lambdaQuery().orderByAsc(AiGraphTemplate::getId))
                            .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("请先初始化演示工作流")).getId()
                    : Long.valueOf(String.valueOf(body.get("graphId")));
            String initialState = body == null || body.get("initialState") == null ? null : String.valueOf(body.get("initialState"));
            return CommonResult.success(engine.createExecution(graphId, initialState));
        });
    }

    @GetMapping("/executions")
    public Mono<CommonResult<List<AiGraphExecution>>> executions() {
        return bounded(() -> CommonResult.success(executionMapper.selectList(
                Wrappers.<AiGraphExecution>lambdaQuery()
                        .orderByDesc(AiGraphExecution::getId)
                        .last("LIMIT 20"))));
    }

    @GetMapping("/executions/{id}")
    public Mono<CommonResult<Map<String, Object>>> executionDetail(@PathVariable Long id) {
        return bounded(() -> {
            AiGraphExecution execution = executionMapper.selectById(id);
            if (execution == null) {
                return CommonResult.error(GlobalErrorCodeConstants.BAD_REQUEST.getCode(), "执行实例不存在: " + id);
            }
            Map<String, Object> data = executionSnapshot(execution);
            data.put("nodes", engine.listNodes(execution.getGraphId()));
            data.put("edges", engine.listEdges(execution.getGraphId()));
            data.put("template", templateMapper.selectById(execution.getGraphId()));
            return CommonResult.success(data);
        });
    }

    /** 单步推进 */
    @PostMapping("/executions/{id}/step")
    public Mono<CommonResult<Map<String, Object>>> step(@PathVariable Long id) {
        return bounded(() -> CommonResult.success(executionSnapshot(engine.executeStep(id))));
    }

    /** 自动运行至终态或人工审批挂起 */
    @PostMapping("/executions/{id}/run")
    public Mono<CommonResult<Map<String, Object>>> run(@PathVariable Long id,
                                                       @RequestParam(defaultValue = "12") int maxSteps) {
        return bounded(() -> CommonResult.success(executionSnapshot(engine.runUntilEndOrPause(id, maxSteps))));
    }

    /** 人工审批通过后唤醒挂起的实例 */
    @PostMapping("/executions/{id}/resume")
    public Mono<CommonResult<Map<String, Object>>> resume(@PathVariable Long id) {
        return bounded(() -> {
            AiGraphExecution current = executionMapper.selectById(id);
            if (current == null) {
                return CommonResult.error(GlobalErrorCodeConstants.BAD_REQUEST.getCode(), "执行实例不存在: " + id);
            }
            if (!Objects.equals(current.getStatus(), 1)) {
                return CommonResult.error(GlobalErrorCodeConstants.BAD_REQUEST.getCode(),
                        "当前实例不处于人工审批挂起状态（status=" + current.getStatus() + "）");
            }
            return CommonResult.success(executionSnapshot(engine.executeStep(id)));
        });
    }

    /** 时间旅行：回溯到指定检查点 */
    @PostMapping("/executions/{id}/rewind")
    public Mono<CommonResult<Map<String, Object>>> rewind(@PathVariable Long id,
                                                          @RequestBody Map<String, Object> body) {
        return bounded(() -> {
            Long checkpointId = Long.valueOf(String.valueOf(body.get("checkpointId")));
            return CommonResult.success(executionSnapshot(engine.rewindToCheckpoint(id, checkpointId)));
        });
    }

    private Map<String, Object> executionSnapshot(AiGraphExecution execution) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("execution", execution);
        data.put("checkpoints", engine.listCheckpoints(execution.getId()));
        data.put("workspace", engine.parseJsonToMap(execution.getStateData()));
        return data;
    }

    private <T> Mono<T> bounded(java.util.function.Supplier<T> supplier) {
        return Mono.fromSupplier(supplier).subscribeOn(Schedulers.boundedElastic());
    }
}
