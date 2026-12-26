package com.example.myagent.core.plan;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 自主执行计划中的原子子任务
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlanTask {

    private Integer step;
    private String name;
    private String toolName;
    private String acceptanceCriteria;
    /** TODO / RUNNING / DONE / FAILED */
    private String status;
    private Integer retryCount;
    /** 内层 ReAct 的原始产出 */
    private String rawResult;
    /** 反思后提炼的核心事实摘要 */
    private String summaryResult;
    private String reflection;
}
