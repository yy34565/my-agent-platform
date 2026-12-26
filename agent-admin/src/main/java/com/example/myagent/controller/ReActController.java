package com.example.myagent.controller;

import cn.hutool.core.util.StrUtil;
import com.example.myagent.common.pojo.CommonResult;
import com.example.myagent.controller.dto.ChatStreamEvent;
import com.example.myagent.core.plan.AutonomousReActExecutor;
import com.example.myagent.util.ReactiveStreamUtils;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;

/**
 * 自主智能体执行入口：Planner → ReAct → Reflector → Summarizer
 */
@RestController
@RequestMapping("/api/react")
@RequiredArgsConstructor
public class ReActController {

    private final AutonomousReActExecutor executor;
    private final ObjectMapper objectMapper;

    /** 一次性返回完整执行报告（便于 curl / 程序调用） */
    @GetMapping("/run")
    public Mono<CommonResult<String>> run(@RequestParam String task,
                                          @RequestParam(defaultValue = "3") Long modelId,
                                          @RequestParam(defaultValue = "8") Integer maxSteps,
                                          @RequestParam(defaultValue = "true") boolean useTools) {
        return executor.execute(task, modelId, maxSteps, useTools)
                .collectList()
                .map(parts -> CommonResult.success(String.join("", parts)));
    }

    /** SSE 实时推送规划、执行、反思与最终报告，与 /api/chat/stream 保持同一帧约定 */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> stream(@RequestParam String task,
                                                @RequestParam(defaultValue = "3") Long modelId,
                                                @RequestParam(defaultValue = "8") Integer maxSteps,
                                                @RequestParam(defaultValue = "true") boolean useTools) {
        Flux<ServerSentEvent<String>> content = Flux.defer(
                        () -> executor.execute(task, modelId, maxSteps, useTools))
                .map(text -> sse("message", text))
                .concatWith(Mono.just(sse("done", "")))
                .onErrorResume(error -> Flux.just(
                        sse("error", StrUtil.blankToDefault(error.getMessage(), error.toString()))));
        return ReactiveStreamUtils.attachKeepAlivePing(content, Duration.ofSeconds(15), () -> sse("heartbeat", ""));
    }

    private ServerSentEvent<String> sse(String type, String content) {
        String data;
        try {
            data = objectMapper.writeValueAsString(new ChatStreamEvent(type, content));
        } catch (JsonProcessingException e) {
            data = "{\"type\":\"error\",\"content\":\"JSON 序列化失败\"}";
        }
        return ServerSentEvent.<String>builder().event("message").data(data).build();
    }
}
