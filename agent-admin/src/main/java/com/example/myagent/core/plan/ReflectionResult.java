package com.example.myagent.core.plan;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Reflector 对单个子任务产出的审查结论
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReflectionResult {

    private Boolean passed;
    private String keyTakeaway;
    private String reason;
    /** 已有事实是否已足以回答全局目标，触发提前终止 */
    private Boolean goalAchievedEarly;
    /** 是否需要基于新发现动态重规划剩余任务 */
    private Boolean needReplan;
    private List<PlanTask> newRemainingTasks;
}
