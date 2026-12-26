package com.example.myagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.myagent.common.pojo.BaseEntity;
import lombok.*;

/**
 * AI 原生工具配置（对应 ai_tool）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("ai_tool")
public class AiTool extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 对应 Spring Bean 名称，如 weather_query */
    private String name;
    private String description;
    private Integer status;
}
