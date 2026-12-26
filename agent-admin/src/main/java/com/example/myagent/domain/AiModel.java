package com.example.myagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.myagent.common.pojo.BaseEntity;
import lombok.*;

/**
 * AI 大模型基座配置（对应 ai_model）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("ai_model")
public class AiModel extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String apikey;
    private String name;
    /** 模型物理标志，如 qwen-plus */
    private String model;
    /** DashScope / DeepSeek / OpenAI / ZhipuAI 等 */
    private String platform;
    /** chat / embedding / rerank 等 */
    private String type;
    private Integer sort;
    /** 0 正常启用, 1 停用 */
    private Integer status;
    private Double temperature;
    private Integer maxTokens;
    private Integer maxContexts;
}
