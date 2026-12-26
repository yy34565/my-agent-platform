package com.example.myagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.myagent.common.pojo.BaseEntity;
import com.example.myagent.common.type.LongListTypeHandler;
import com.example.myagent.common.type.StringListTypeHandler;
import lombok.*;

import java.util.List;

/**
 * AI 智能体角色定义（对应 ai_chat_role）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName(value = "ai_chat_role", autoResultMap = true)
public class AiChatRole extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String code;
    private String name;
    private String avatar;
    private String category;
    private String description;
    /** 系统人设与提示词 */
    private String systemMessage;
    private Long userId;
    private Long modelId;

    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> knowledgeIds;
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> toolIds;
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> skillIds;
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> mcpClientNames;
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> mcpServerIds;

    /** 是否公开：false 私有，true 公开 */
    private Boolean publicStatus;
    private Integer sort;
    private Integer status;
}
