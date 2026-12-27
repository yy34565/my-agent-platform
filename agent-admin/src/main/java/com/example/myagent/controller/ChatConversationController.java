package com.example.myagent.controller;

import com.example.myagent.common.pojo.CommonResult;
import com.example.myagent.domain.AiChatConversation;
import com.example.myagent.domain.AiChatMessage;
import com.example.myagent.service.ChatConversationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 会话管理入口：新建 / 列表 / 历史消息 / 删除
 */
@RestController
@RequestMapping("/api/conversations")
@RequiredArgsConstructor
public class ChatConversationController {

    private final ChatConversationService conversationService;

    @GetMapping
    public CommonResult<List<AiChatConversation>> list() {
        return CommonResult.success(conversationService.listConversations());
    }

    @PostMapping
    public CommonResult<AiChatConversation> create(@RequestBody(required = false) Map<String, Object> body) {
        String title = body == null ? null : (String) body.get("title");
        Long modelId = body == null || body.get("modelId") == null
                ? null : ((Number) body.get("modelId")).longValue();
        return CommonResult.success(conversationService.createConversation(title, modelId));
    }

    @GetMapping("/{id}/messages")
    public CommonResult<List<AiChatMessage>> messages(@PathVariable Long id) {
        return CommonResult.success(conversationService.listMessages(id));
    }

    @PutMapping("/{id}/title")
    public CommonResult<Boolean> rename(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        conversationService.renameConversation(id, body == null ? null : (String) body.get("title"));
        return CommonResult.success(true);
    }

    @DeleteMapping("/{id}")
    public CommonResult<Boolean> delete(@PathVariable Long id) {
        conversationService.deleteConversation(id);
        return CommonResult.success(true);
    }
}
