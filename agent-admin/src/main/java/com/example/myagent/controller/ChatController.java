package com.example.myagent.controller;

import com.example.myagent.common.pojo.CommonResult;
import com.example.myagent.controller.dto.ChatRequest;
import com.example.myagent.service.ChatService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 对话入口：一次性返回 + SSE 流式返回，均支持 @Tool 工具开关与会话上下文
 */
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    /** GET 便于浏览器直接演示：/api/chat?modelId=3&message=你好&knowledgeId=1 */
    @GetMapping
    public Mono<CommonResult<String>> chatGet(@RequestParam Long modelId,
                                              @RequestParam String message,
                                              @RequestParam(defaultValue = "true") boolean useTools,
                                              @RequestParam(required = false) Long conversationId,
                                              @RequestParam(required = false) Long knowledgeId) {
        return chatService.chat(modelId, message, useTools, conversationId, knowledgeId)
                .map(CommonResult::success);
    }

    @PostMapping
    public Mono<CommonResult<String>> chatPost(@RequestBody ChatRequest request) {
        return chatService.chat(request.getModelId(), request.getMessage(),
                Boolean.TRUE.equals(request.getUseTools()), request.getConversationId(),
                request.getKnowledgeId())
                .map(CommonResult::success);
    }

    /** SSE 流式对话：/api/chat/stream?modelId=3&message=你好&conversationId=1&knowledgeId=1 */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> stream(@RequestParam Long modelId,
                                                @RequestParam String message,
                                                @RequestParam(defaultValue = "true") boolean useTools,
                                                @RequestParam(required = false) Long conversationId,
                                                @RequestParam(required = false) Long knowledgeId) {
        return chatService.stream(modelId, message, useTools, conversationId, knowledgeId);
    }
}
