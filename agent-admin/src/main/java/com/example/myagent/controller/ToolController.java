package com.example.myagent.controller;

import com.example.myagent.common.pojo.CommonResult;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

/**
 * 查看当前自动注册进 Spring AI 的 @Tool 工具清单
 */
@RestController
@RequestMapping("/api/tools")
@RequiredArgsConstructor
public class ToolController {

    private final MethodToolCallbackProvider toolCallbackProvider;

    @GetMapping
    public CommonResult<List<String>> list() {
        return CommonResult.success(Arrays.stream(toolCallbackProvider.getToolCallbacks())
                .map(callback -> callback.getToolDefinition().name())
                .toList());
    }
}
