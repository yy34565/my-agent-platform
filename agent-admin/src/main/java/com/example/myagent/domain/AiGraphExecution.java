package com.example.myagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.myagent.common.pojo.BaseEntity;
import lombok.*;

/**
 * 工作流运行实例（对应 ai_graph_execution）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("ai_graph_execution")
public class AiGraphExecution extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String code;
    private Long graphId;
    private Long userId;
    /** 0 运行中, 1 等待人工审批挂起, 2 成功结束, 3 执行失败 */
    private Integer status;
    private String currentNodeCode;
    /** 全局状态上下文 JSON 快照 */
    private String stateData;
}
