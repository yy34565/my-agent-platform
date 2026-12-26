package com.example.myagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.example.myagent.common.pojo.BaseEntity;
import com.example.myagent.common.type.LongListTypeHandler;
import com.example.myagent.common.type.StringListTypeHandler;
import com.example.myagent.websearch.dto.AiWebSearchResponse;
import lombok.*;

import java.util.List;

/**
 * AI 对话历史消息（对应 ai_chat_message）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName(value = "ai_chat_message", autoResultMap = true)
public class AiChatMessage extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String code;
    private Long conversationId;
    /** 问答配对：指向对应的回复消息 ID */
    private Long replyId;
    private String model;
    private Long modelId;
    private Long roleId;
    /** user / assistant / system / tool */
    private String type;
    private Long userId;
    private String content;
    /** 深度思考推理链 */
    private String reasoningContent;
    private Boolean useContext;

    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> segmentIds;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<AiWebSearchResponse.WebPage> webSearchPages;
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> attachmentUrls;
}
