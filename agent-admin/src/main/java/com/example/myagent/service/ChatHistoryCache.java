package com.example.myagent.service;

import com.example.myagent.domain.AiChatMessage;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 会话短期记忆缓存（Redis）：
 * - key：chat:history:<conversationId>，TTL 1 小时
 * - 读：先查 Redis，命中直接反序列化；未命中回源 MySQL 并回填缓存
 * - 写：保存消息时追加到缓存，保持与 MySQL 同步
 * - 降级：Redis 不可用时自动回源 MySQL，不影响对话主流程
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatHistoryCache {

    private static final String KEY_PREFIX = "chat:history:";
    private static final Duration TTL = Duration.ofHours(1);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public List<AiChatMessage> load(Long conversationId, int maxContexts,
                                    Supplier<List<AiChatMessage>> dbLoader) {
        String key = keyOf(conversationId);
        try {
            String json = redisTemplate.opsForValue().get(key);
            if (json != null && !json.isBlank()) {
                List<AiChatMessage> cached = deserialize(json);
                log.info("[Redis] 命中短期记忆缓存, key={}, 消息数量={}", key, cached.size());
                return cached;
            }
            log.info("[Redis] 短期记忆未命中，从 MySQL 加载历史对话, conversationId={}", conversationId);
            List<AiChatMessage> messages = trim(dbLoader.get(), maxContexts);
            redisTemplate.opsForValue().set(key, serialize(messages), TTL);
            return messages;
        } catch (DataAccessException e) {
            log.warn("[Redis] 不可用，降级直读 MySQL: {}", e.getMessage());
            return trim(dbLoader.get(), maxContexts);
        }
    }

    public void append(Long conversationId, int maxContexts, AiChatMessage message,
                       Supplier<List<AiChatMessage>> dbLoader) {
        String key = keyOf(conversationId);
        try {
            String json = redisTemplate.opsForValue().get(key);
            List<AiChatMessage> messages = (json != null && !json.isBlank())
                    ? deserialize(json)
                    : trim(dbLoader.get(), maxContexts);
            // saveMessage 已先落库再调用 append，缓存未命中时 dbLoader 返回的列表已包含当前消息，
            // 需要按 id 去重，否则首条消息会被重复追加到缓存并导致首轮上下文重复、自动命名失效
            boolean exists = message.getId() != null && messages.stream()
                    .anyMatch(m -> message.getId().equals(m.getId()));
            if (!exists) {
                messages.add(message);
            }
            List<AiChatMessage> trimmed = trim(messages, maxContexts);
            redisTemplate.opsForValue().set(key, serialize(trimmed), TTL);
            log.debug("[Redis] 追加短期记忆缓存成功, key={}, 当前数量={}", key, trimmed.size());
        } catch (DataAccessException e) {
            log.warn("[Redis] 追加缓存失败，降级跳过: {}", e.getMessage());
        }
    }

    public void evict(Long conversationId) {
        try {
            redisTemplate.delete(keyOf(conversationId));
        } catch (DataAccessException e) {
            log.warn("[Redis] 删除缓存失败: {}", e.getMessage());
        }
    }

    private String keyOf(Long conversationId) {
        return KEY_PREFIX + conversationId;
    }

    /** 与 MySQL 历史截取保持一致：最多保留 maxContexts * 2 条（问答各半） */
    private List<AiChatMessage> trim(List<AiChatMessage> list, int maxContexts) {
        if (list == null || list.isEmpty()) {
            return new ArrayList<>();
        }
        int limit = Math.max(1, maxContexts) * 2;
        return list.size() > limit
                ? new ArrayList<>(list.subList(list.size() - limit, list.size()))
                : new ArrayList<>(list);
    }

    private String serialize(List<AiChatMessage> messages) {
        try {
            return objectMapper.writeValueAsString(messages);
        } catch (JsonProcessingException e) {
            log.warn("[Redis] 序列化消息失败", e);
            return "[]";
        }
    }

    private List<AiChatMessage> deserialize(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<List<AiChatMessage>>() {
            });
        } catch (JsonProcessingException e) {
            log.warn("[Redis] 反序列化消息失败，回源 MySQL", e);
            return new ArrayList<>();
        }
    }
}
