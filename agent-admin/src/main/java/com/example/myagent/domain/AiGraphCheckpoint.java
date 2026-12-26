package com.example.myagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 工作流状态历史检查点（对应 ai_graph_checkpoint，不继承 BaseEntity）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("ai_graph_checkpoint")
public class AiGraphCheckpoint {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long executionId;
    private String nodeCode;
    /** 该节点执行后的全局状态 JSON 快照 */
    private String stateSnapshot;
    private String creator;
    private LocalDateTime createTime;
}
