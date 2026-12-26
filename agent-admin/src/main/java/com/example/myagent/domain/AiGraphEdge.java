package com.example.myagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.myagent.common.pojo.BaseEntity;
import lombok.*;

/**
 * 工作流连线与路由配置（对应 ai_graph_edge）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("ai_graph_edge")
public class AiGraphEdge extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long graphId;
    private String fromNodeCode;
    private String toNodeCode;
    /** DEFAULT / CONDITIONAL */
    private String conditionType;
    /** SpEL 条件表达式 */
    private String conditionExpression;
}
