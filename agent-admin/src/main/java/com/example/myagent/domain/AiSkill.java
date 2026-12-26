package com.example.myagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.myagent.common.pojo.BaseEntity;
import lombok.*;

/**
 * AI 动态可执行技能（对应 ai_skill）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("ai_skill")
public class AiSkill extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;
    private String displayName;
    private String description;
    /** GROOVY / JAVASCRIPT / PYTHON */
    private String scriptType;
    private String scriptCode;
    private String inputSchema;
    private Integer status;
}
