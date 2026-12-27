package com.example.myagent.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.myagent.domain.AiChatConversation;
import com.example.myagent.domain.AiChatMessage;
import com.example.myagent.mapper.AiChatConversationMapper;
import com.example.myagent.mapper.AiChatMessageMapper;
import com.example.myagent.service.ChatConversationService;
import com.example.myagent.service.ChatHistoryCache;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * 会话与历史消息服务实现：
 * 会话表 ai_chat_conversation 与消息表 ai_chat_message 通过 conversation_id 关联，
 * 删除会话时连同消息一起逻辑删除，保证数据一致。
 */
@Service
@RequiredArgsConstructor
public class ChatConversationServiceImpl implements ChatConversationService {

    private final AiChatConversationMapper conversationMapper;
    private final AiChatMessageMapper messageMapper;
    private final ChatHistoryCache chatHistoryCache;

    @Override
    public List<AiChatConversation> listConversations() {
        return conversationMapper.selectList(Wrappers.<AiChatConversation>lambdaQuery()
                .orderByDesc(AiChatConversation::getUpdateTime));
    }

    @Override
    public AiChatConversation createConversation(String title, Long modelId) {
        String finalTitle = (title == null || title.isBlank()) ? AiChatConversation.TITLE_DEFAULT : title.trim();
        AiChatConversation conversation = AiChatConversation.builder()
                .code(UUID.randomUUID().toString().replace("-", ""))
                .userId(1L)
                .title(finalTitle)
                .pinned(false)
                .modelId(modelId)
                .maxContexts(20)
                .build();
        conversationMapper.insert(conversation);
        return conversation;
    }

    @Override
    public AiChatConversation getConversation(Long id) {
        return conversationMapper.selectById(id);
    }

    @Override
    public List<AiChatMessage> listMessages(Long conversationId) {
        return messageMapper.selectList(Wrappers.<AiChatMessage>lambdaQuery()
                .eq(AiChatMessage::getConversationId, conversationId)
                .orderByAsc(AiChatMessage::getId));
    }

    @Override
    public void renameConversation(Long id, String title) {
        if (title == null || title.isBlank()) {
            return;
        }
        AiChatConversation update = new AiChatConversation();
        update.setId(id);
        update.setTitle(title.trim().length() > 50 ? title.trim().substring(0, 50) : title.trim());
        conversationMapper.updateById(update);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteConversation(Long id) {
        messageMapper.delete(Wrappers.<AiChatMessage>lambdaQuery()
                .eq(AiChatMessage::getConversationId, id));
        conversationMapper.deleteById(id);
        chatHistoryCache.evict(id);
    }

    @Override
    public AiChatMessage saveMessage(Long conversationId, Long modelId, String model,
                                     String type, String content, Long replyId) {
        AiChatMessage message = AiChatMessage.builder()
                .code(UUID.randomUUID().toString().replace("-", ""))
                .conversationId(conversationId)
                .modelId(modelId)
                .model(model)
                .type(type)
                .content(content)
                .userId(1L)
                .useContext(true)
                .replyId(replyId)
                .build();
        messageMapper.insert(message);
        AiChatConversation conversation = conversationMapper.selectById(conversationId);
        int maxContexts = conversation != null && conversation.getMaxContexts() != null
                ? conversation.getMaxContexts() : 20;
        chatHistoryCache.append(conversationId, maxContexts, message, () -> listMessages(conversationId));
        return message;
    }
}
