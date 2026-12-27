package com.example.myagent.service.impl;

import cn.hutool.core.util.StrUtil;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import com.example.myagent.common.enums.AiPlatformEnum;
import com.example.myagent.common.exception.enums.GlobalErrorCodeConstants;
import com.example.myagent.common.exception.ServiceException;
import com.example.myagent.config.ApiKeyProperties;
import com.example.myagent.controller.dto.ChatStreamEvent;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.myagent.core.AiModelFactory;
import com.example.myagent.core.mcp.McpClientManager;
import com.example.myagent.domain.AiChatConversation;
import com.example.myagent.domain.AiChatMessage;
import com.example.myagent.domain.AiMcpServer;
import com.example.myagent.domain.AiModel;
import com.example.myagent.mapper.AiChatConversationMapper;
import com.example.myagent.mapper.AiMcpServerMapper;
import com.example.myagent.mapper.AiModelMapper;
import com.example.myagent.service.ChatConversationService;
import com.example.myagent.service.ChatHistoryCache;
import com.example.myagent.service.ChatService;
import com.example.myagent.service.RagService;
import com.example.myagent.service.SkillRegistry;
import com.example.myagent.util.ReactiveStreamUtils;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.deepseek.DeepSeekChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 对话服务实现：
 * 1. 从 ai_model 表读取模型配置（数据库驱动，可运行时切换模型）
 * 2. 若数据库未配置 apikey，则从本地密钥文件按平台自动补齐
 * 3. 通过 ChatOptions 挂载所有 @Tool 工具回调与 Markdown 动态技能，由 ToolCallingManager 自动执行工具循环
 * 4. 会话级多轮上下文：短期记忆优先读 Redis 缓存（未命中回源 MySQL 并回填），流式结束后把问答双方落库
 * 5. chat() 一次性返回；stream() SSE 逐字推送 + 15s 心跳保活
 * 6. 可选 RAG：指定 knowledgeId 时先检索 Top-K 片段注入 SystemMessage，并推送 rag 帧展示引用
 * <p>
 * 关键：Spring AI 的 SDK 与 JDBC 调用在 WebFlux 的 Netty 事件循环线程执行会触发
 * "block() is not supported in thread reactor-http-nio" 异常，
 * 因此必须用 subscribeOn(Schedulers.boundedElastic()) 隔离。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService {

    /** 心跳间隔，默认 15 秒，可通过 my-agent.heartbeat-interval 覆盖（便于本地验证） */
    @Value("${my-agent.heartbeat-interval:15s}")
    private Duration heartbeatInterval;

    private final AiModelMapper aiModelMapper;
    private final AiChatConversationMapper conversationMapper;
    private final ChatConversationService conversationService;
    private final ChatHistoryCache chatHistoryCache;
    private final AiModelFactory aiModelFactory;
    private final ApiKeyProperties apiKeyProperties;
    private final ObjectMapper objectMapper;
    private final MethodToolCallbackProvider toolCallbackProvider;
    private final SkillRegistry skillRegistry;
    private final McpClientManager mcpClientManager;
    private final AiMcpServerMapper mcpServerMapper;
    private final RagService ragService;

    @Override
    public Mono<String> chat(Long modelId, String message, boolean useTools, Long conversationId, Long knowledgeId) {
        return Mono.fromCallable(() -> {
            AiModel aiModel = resolveModel(modelId, message);
            ChatOptions options = buildChatOptions(aiModel, useTools);
            PromptContext ctx = buildPromptContext(aiModel, message, conversationId, knowledgeId);
            long start = System.currentTimeMillis();
            ChatModel chatModel = aiModelFactory.getOrCreateChatModel(aiModel);
            String answer = chatModel.call(new Prompt(ctx.messages(), options))
                    .getResult().getOutput().getText();
            saveAssistantReply(conversationId, ctx.userMessageId(), aiModel, answer);
            log.info("[chat] model={}, platform={}, tools={}, ragHits={}, cost={}ms",
                    aiModel.getModel(), aiModel.getPlatform(), useTools, ctx.hits().size(),
                    System.currentTimeMillis() - start);
            return answer;
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Flux<ServerSentEvent<String>> stream(Long modelId, String message, boolean useTools,
                                                Long conversationId, Long knowledgeId) {
        AtomicReference<AiModel> modelRef = new AtomicReference<>();

        // 业务流：先推一帧 rag 命中片段（供前端展示引用），再逐字推 token，结束后补 done 并落库
        Flux<ServerSentEvent<String>> contentFlux = Flux.defer(() -> {
            AiModel aiModel = resolveModel(modelId, message);
            modelRef.set(aiModel);
            ChatOptions options = buildChatOptions(aiModel, useTools);
            PromptContext ctx = buildPromptContext(aiModel, message, conversationId, knowledgeId);
            ChatModel chatModel = aiModelFactory.getOrCreateChatModel(aiModel);
            StringBuilder answerBuffer = new StringBuilder();
            Flux<ServerSentEvent<String>> ragFlux = ctx.hits().isEmpty()
                    ? Flux.empty()
                    : Flux.just(sse("rag", serializeHits(ctx.hits())));
            return Flux.concat(ragFlux, chatModel.stream(new Prompt(ctx.messages(), options))
                    .map(resp -> resp.getResult() == null || resp.getResult().getOutput() == null
                            ? "" : StrUtil.blankToDefault(resp.getResult().getOutput().getText(), ""))
                    .filter(StrUtil::isNotEmpty)
                    .doOnNext(answerBuffer::append)
                    .map(text -> sse("message", text)))
                    .concatWith(Mono.just(sse("done", "")))
                    .doOnComplete(() -> saveAssistantReply(conversationId, ctx.userMessageId(), aiModel, answerBuffer.toString()));
        }).subscribeOn(Schedulers.boundedElastic());

        // 挂载 15s 心跳保活，业务流结束后心跳自动停止
        return ReactiveStreamUtils.attachKeepAlivePing(contentFlux, heartbeatInterval, () -> sse("heartbeat", ""))
                .onErrorResume(error -> {
                    AiModel aiModel = modelRef.get();
                    log.error("[stream] 生成失败: model={}", aiModel == null ? "unknown" : aiModel.getModel(), error);
                    return Flux.just(sse("error", StrUtil.blankToDefault(error.getMessage(), error.toString())));
                })
                .doOnCancel(() -> log.info("[stream] 客户端断开，中断生成: conversationId={}", conversationId));
    }

    /** 组装多轮上下文 + RAG 召回：存本轮 user 消息、按 maxContexts 截取历史、注入 Top-K 参考资料 */
    private PromptContext buildPromptContext(AiModel aiModel, String message, Long conversationId, Long knowledgeId) {
        // 阻塞式向量检索：调用方已在 boundedElastic 线程
        List<RagService.SearchHit> hits = knowledgeId == null
                ? List.of()
                : ragService.search(knowledgeId, message, null, null);
        List<Message> messages = new ArrayList<>();
        Long userMessageId = null;
        if (conversationId == null) {
            messages.add(new UserMessage(message));
        } else {
            AiChatConversation conversation = conversationMapper.selectById(conversationId);
            if (conversation == null) {
                throw new ServiceException(GlobalErrorCodeConstants.BAD_REQUEST.getCode(),
                        "会话不存在，id=" + conversationId);
            }
            AiChatMessage userMessage = conversationService.saveMessage(
                    conversationId, aiModel.getId(), aiModel.getModel(), "user", message, null);
            userMessageId = userMessage.getId();

            int maxContexts = conversation.getMaxContexts() == null ? 20 : conversation.getMaxContexts();
            // 短期记忆优先读 Redis 缓存，未命中回源 MySQL 并回填（Redis 不可用时自动降级）
            List<AiChatMessage> history = chatHistoryCache.load(
                    conversationId, maxContexts, () -> conversationService.listMessages(conversationId));
            int from = Math.max(0, history.size() - maxContexts);
            for (AiChatMessage item : history.subList(from, history.size())) {
                if ("assistant".equals(item.getType())) {
                    messages.add(new AssistantMessage(StrUtil.blankToDefault(item.getContent(), "")));
                } else if ("user".equals(item.getType())) {
                    messages.add(new UserMessage(StrUtil.blankToDefault(item.getContent(), "")));
                }
            }
            if (StrUtil.isNotBlank(conversation.getSystemMessage())) {
                messages.add(0, new SystemMessage(conversation.getSystemMessage()));
            }
            // 首条用户问答后自动用问题摘要命名，避免新建多了全叫「新对话」无法区分
            long userCount = history.stream().filter(m -> "user".equals(m.getType())).count();
            if (userCount == 1 && AiChatConversation.TITLE_DEFAULT.equals(conversation.getTitle())) {
                AiChatConversation update = new AiChatConversation();
                update.setId(conversationId);
                update.setTitle(message.length() > 30 ? message.substring(0, 30) + "…" : message);
                conversationMapper.updateById(update);
            }
        }
        if (!hits.isEmpty()) {
            messages.add(0, new SystemMessage(buildRagSystemPrompt(hits)));
        }
        return new PromptContext(messages, userMessageId, hits);
    }

    /** 把召回片段拼成参考资料 SystemMessage，要求模型基于资料作答并标注引用编号 */
    private String buildRagSystemPrompt(List<RagService.SearchHit> hits) {
        StringBuilder sb = new StringBuilder();
        sb.append("以下是从本地知识库检索到的参考资料，请优先依据这些资料回答用户问题。\n")
                .append("若资料中没有依据，请明确说明“知识库中未找到相关信息”，不要编造。\n")
                .append("回答时在对应结论后标注引用编号，如 [1]、[2]。\n\n")
                .append("【参考资料】\n");
        for (int i = 0; i < hits.size(); i++) {
            RagService.SearchHit hit = hits.get(i);
            sb.append('[').append(i + 1).append("] (重排分 ")
                    .append(String.format("%.2f", hit.rerankScore())).append(") ")
                    .append(hit.content()).append('\n');
        }
        return sb.toString();
    }

    private String serializeHits(List<RagService.SearchHit> hits) {
        try {
            return objectMapper.writeValueAsString(hits);
        } catch (JsonProcessingException e) {
            return "[]";
        }
    }

    /** 把 assistant 回复落库，replyId 指向本轮 user 消息，形成问答配对 */
    private void saveAssistantReply(Long conversationId, Long userMessageId, AiModel aiModel, String content) {
        if (conversationId == null || StrUtil.isBlank(content)) {
            return;
        }
        try {
            conversationService.saveMessage(conversationId, aiModel.getId(), aiModel.getModel(),
                    "assistant", content, userMessageId);
        } catch (Exception e) {
            log.error("[chat] 回复落库失败: conversationId={}", conversationId, e);
        }
    }

    /** 按平台构建 ChatOptions，按需挂载 @Tool 工具 + Markdown 动态技能回调 */
    private ChatOptions buildChatOptions(AiModel aiModel, boolean useTools) {
        List<ToolCallback> callbacks = new ArrayList<>();
        if (useTools) {
            callbacks.addAll(List.of(toolCallbackProvider.getToolCallbacks()));
            callbacks.addAll(skillRegistry.getToolCallbacks());
            try {
                List<AiMcpServer> mcpServers = mcpServerMapper.selectList(
                        Wrappers.<AiMcpServer>lambdaQuery().eq(AiMcpServer::getStatus, "connected"));
                callbacks.addAll(mcpClientManager.getToolCallbacks(mcpServers));
            } catch (Exception e) {
                log.warn("[buildChatOptions] 挂载 MCP 工具异常，已跳过: {}", e.getMessage());
            }
        }
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(aiModel.getPlatform());
        log.info("[buildChatOptions] platform={}, tools={}", platform.getPlatform(),
                callbacks.stream().map(c -> c.getToolDefinition().name()).toList());
        return switch (platform) {
            case DASHSCOPE -> DashScopeChatOptions.builder()
                    .model(aiModel.getModel())
                    .temperature(aiModel.getTemperature())
                    .toolCallbacks(callbacks)
                    .build();
            case DEEP_SEEK -> DeepSeekChatOptions.builder()
                    .model(aiModel.getModel())
                    .temperature(aiModel.getTemperature())
                    .toolCallbacks(callbacks)
                    .build();
            default -> throw new ServiceException(GlobalErrorCodeConstants.BAD_REQUEST.getCode(),
                    "暂不支持的平台：" + platform.getPlatform());
        };
    }

    /** 参数校验 + 读取模型 + 本地密钥回退 */
    private AiModel resolveModel(Long modelId, String message) {
        if (StrUtil.isBlank(message)) {
            throw new ServiceException(GlobalErrorCodeConstants.BAD_REQUEST.getCode(), "消息不能为空");
        }
        AiModel aiModel = aiModelMapper.selectById(modelId);
        if (aiModel == null) {
            throw new ServiceException(GlobalErrorCodeConstants.BAD_REQUEST.getCode(), "模型不存在，id=" + modelId);
        }
        if (Integer.valueOf(1).equals(aiModel.getStatus())) {
            throw new ServiceException(GlobalErrorCodeConstants.BAD_REQUEST.getCode(), "模型已停用：" + aiModel.getName());
        }
        fillApiKeyIfAbsent(aiModel);
        return aiModel;
    }

    /** 本地开发便捷回退：数据库 apikey 为空时从用户主目录密钥文件读取，不落库 */
    private void fillApiKeyIfAbsent(AiModel aiModel) {
        if (StrUtil.isNotBlank(aiModel.getApikey())) {
            return;
        }
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(aiModel.getPlatform());
        String key = switch (platform) {
            case DASHSCOPE -> apiKeyProperties.getDashscope();
            case DEEP_SEEK -> apiKeyProperties.getDeepseek();
            default -> null;
        };
        if (StrUtil.isBlank(key)) {
            throw new ServiceException(GlobalErrorCodeConstants.BAD_REQUEST.getCode(),
                    "未配置平台密钥：" + platform.getPlatform());
        }
        aiModel.setApikey(key);
    }

    private ServerSentEvent<String> sse(String type, String content) {
        String data;
        try {
            data = objectMapper.writeValueAsString(new ChatStreamEvent(type, content));
        } catch (JsonProcessingException e) {
            data = "{\"type\":\"error\",\"content\":\"JSON 序列化失败\"}";
        }
        // 统一使用 event:message，前端单个监听器即可覆盖 message/done/error/heartbeat，
        // 避免 EventSource 未监听自定义事件名导致连接不关闭、自动重连重复生成
        return ServerSentEvent.<String>builder().event("message").data(data).build();
    }

    private record PromptContext(List<Message> messages, Long userMessageId,
                                 List<RagService.SearchHit> hits) {
    }
}
