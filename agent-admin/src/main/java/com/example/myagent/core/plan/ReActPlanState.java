package com.example.myagent.core.plan;

import lombok.Builder;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 单 Agent 自主执行全局状态账本：
 * 保存用户目标、任务池与迭代计数，并把已完成步骤压缩成高密度事实摘要，
 * 避免把每步原始长报文堆积进后续 Prompt 造成上下文爆舱。
 */
@Data
@Builder
public class ReActPlanState {

    private String userGoal;
    private String memoryContext;
    @Builder.Default
    private List<PlanTask> taskPool = new ArrayList<>();
    @Builder.Default
    private int maxIterations = 8;
    @Builder.Default
    private int currentIteration = 0;

    public boolean hasPendingTasks() {
        return taskPool != null && taskPool.stream().anyMatch(t -> "TODO".equalsIgnoreCase(t.getStatus()));
    }

    public PlanTask nextPendingTask() {
        if (taskPool == null) {
            return null;
        }
        return taskPool.stream()
                .filter(t -> "TODO".equalsIgnoreCase(t.getStatus()))
                .findFirst().orElse(null);
    }

    /** 把所有已完成步骤的结论压缩成 150 字/步的事实账本 */
    public String buildCompletedFactsSummary() {
        if (taskPool == null) {
            return "（尚无前序事实）";
        }
        String facts = taskPool.stream()
                .filter(t -> "DONE".equalsIgnoreCase(t.getStatus()))
                .map(t -> String.format("Step %d [%s]：%s", t.getStep(), t.getName(), t.getSummaryResult()))
                .collect(Collectors.joining("\n"));
        return facts.isBlank() ? "（当前为第 1 步，尚无前序事实）" : facts;
    }
}
