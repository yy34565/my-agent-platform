package com.example.myagent.domain;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.myagent.common.pojo.BaseEntity;
import lombok.*;

import java.time.LocalDateTime;

/**
 * AI 对话会话（对应 ai_chat_conversation）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("ai_chat_conversation")
public class AiChatConversation extends BaseEntity {

    public static final String TITLE_DEFAULT = "新对话";

    @TableId(type = IdType.AUTO)
    private Long id;

    private String code;
    private Long userId;
    private String title;
    private Long roleId;
    private Boolean pinned;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime pinnedTime;

    private Long modelId;
    private String model;
    private String systemMessage;
    private Double temperature;
    private Integer maxTokens;
    private Integer maxContexts;
}
