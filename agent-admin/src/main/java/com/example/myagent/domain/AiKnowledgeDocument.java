package com.example.myagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.myagent.common.pojo.BaseEntity;
import lombok.*;

/**
 * RAG 知识库-文档（对应 ai_knowledge_document）
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("ai_knowledge_document")
public class AiKnowledgeDocument extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String code;
    private Long knowledgeId;
    private String name;
    private String url;
    private String content;
    private Integer contentLength;
    private Integer tokens;
    private Integer segmentMaxTokens;
    private String splitStrategy;
    private Integer retrievalCount;
    /** 0 成功, 1 解析中, 2 失败 */
    private Integer status;
}
