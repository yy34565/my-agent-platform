package com.example.myagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.myagent.common.pojo.BaseEntity;
import lombok.*;

/**
 * RAG 知识库主表（对应 ai_knowledge）
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("ai_knowledge")
public class AiKnowledge extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String code;
    private String name;
    private String description;
    private Long embeddingModelId;
    private String embeddingModel;
    /** 单次召回段落数 */
    private Integer topK;
    /** 相似度阈值 */
    private Double similarityThreshold;
    private Integer status;
}
