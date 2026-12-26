package com.example.myagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.myagent.common.pojo.BaseEntity;
import lombok.*;

/**
 * RAG 知识库-文档分段（对应 ai_knowledge_segment）
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("ai_knowledge_segment")
public class AiKnowledgeSegment extends BaseEntity {

    public static final String VECTOR_ID_EMPTY = "";

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long knowledgeId;
    private Long documentId;
    private String content;
    private Integer contentLength;
    /** 向量数据库 Point 编号 */
    private String vectorId;
    private Integer tokens;
    private Integer retrievalCount;
    private Integer status;
}
