package com.example.myagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.myagent.common.pojo.BaseEntity;
import lombok.*;

/**
 * 工作流节点配置（对应 ai_graph_node）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("ai_graph_node")
public class AiGraphNode extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long graphId;
    private String nodeCode;
    private String name;
    /** AGENT / CODE / ROUTER */
    private String type;
    private Long roleId;
    /** 节点专有配置 JSON */
    private String configData;
}
