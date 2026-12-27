package com.example.myagent.service;

import com.example.myagent.domain.AiChatConversation;
import com.example.myagent.domain.AiChatMessage;

import java.util.List;

/**
 * 会话与历史消息管理
 */
public interface ChatConversationService {

    /** 会话列表，按最后更新时间倒序 */
    List<AiChatConversation> listConversations();

    /** 新建会话 */
    AiChatConversation createConversation(String title, Long modelId);

    /** 查询会话详情，不存在返回 null */
    AiChatConversation getConversation(Long id);

    /** 按时间正序读取会话内的历史消息 */
    List<AiChatMessage> listMessages(Long conversationId);

    /** 重命名会话 */
    void renameConversation(Long id, String title);

    /** 删除会话及其全部消息 */
    void deleteConversation(Long id);

    /** 保存一条消息（user / assistant） */
    AiChatMessage saveMessage(Long conversationId, Long modelId, String model, String type, String content, Long replyId);
}
