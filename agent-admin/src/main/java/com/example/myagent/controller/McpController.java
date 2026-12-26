package com.example.myagent.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.myagent.common.exception.enums.GlobalErrorCodeConstants;
import com.example.myagent.common.pojo.CommonResult;
import com.example.myagent.core.mcp.McpClientManager;
import com.example.myagent.domain.AiMcpServer;
import com.example.myagent.mapper.AiMcpServerMapper;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.LocalDateTime;
import java.util.*;

/**
 * MCP 客户端管理接口：服务注册、连通性测试、工具清单与直接调用
 */
@RestController
@RequestMapping("/api/mcp")
@RequiredArgsConstructor
@Slf4j
public class McpController {

    private final AiMcpServerMapper serverMapper;
    private final McpClientManager mcpClientManager;

    @GetMapping("/servers")
    public Mono<CommonResult<List<AiMcpServer>>> servers() {
        return bounded(() -> CommonResult.success(serverMapper.selectList(
                Wrappers.<AiMcpServer>lambdaQuery().orderByAsc(AiMcpServer::getId))));
    }

    /** 幂等注册演示用的独立 Python MCP Server（stdio 子进程） */
    @PostMapping("/seed")
    public Mono<CommonResult<Map<String, Object>>> seed() {
        return bounded(() -> {
            AiMcpServer server = serverMapper.selectOne(Wrappers.<AiMcpServer>lambdaQuery()
                    .eq(AiMcpServer::getName, "text_tools_mcp"));
            boolean created = false;
            if (server == null) {
                server = AiMcpServer.builder()
                        .name("text_tools_mcp")
                        .description("独立 Python stdio MCP Server：文本统计与参考汇率换算")
                        .transportType(3)
                        .command("python")
                        .args(List.of("D:/my-agent/mcp-server/text_tools_mcp_server.py"))
                        .authType(0)
                        .status("disconnected")
                        .build();
                serverMapper.insert(server);
                created = true;
                log.info("[McpController] 已注册演示 MCP Server: id={}", server.getId());
            }
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("created", created);
            data.put("serverId", server.getId());
            data.put("name", server.getName());
            return CommonResult.success(data);
        });
    }

    /** 注册自定义 MCP Server（SSE / Streamable HTTP / Stdio） */
    @PostMapping("/servers")
    public Mono<CommonResult<AiMcpServer>> addServer(@RequestBody AiMcpServer server) {
        return bounded(() -> {
            server.setId(null);
            if (server.getStatus() == null) {
                server.setStatus("disconnected");
            }
            serverMapper.insert(server);
            return CommonResult.success(server);
        });
    }

    /** 测试连通性 + 拉取工具清单，成功则缓存客户端并回写数据库 */
    @PostMapping("/servers/{id}/test")
    public Mono<CommonResult<McpClientManager.McpTestResult>> test(@PathVariable Long id) {
        return bounded(() -> {
            AiMcpServer server = serverMapper.selectById(id);
            if (server == null) {
                return CommonResult.error(GlobalErrorCodeConstants.BAD_REQUEST.getCode(), "MCP 服务不存在: " + id);
            }
            McpClientManager.McpTestResult result = mcpClientManager.testConnection(server);
            AiMcpServer update = new AiMcpServer();
            update.setId(id);
            update.setStatus(result.status());
            update.setCapabilities(result.capabilities());
            update.setLastConnectDt(result.lastConnectDt());
            serverMapper.updateById(update);
            return CommonResult.success(result);
        });
    }

    /** 直接调用某个 MCP 工具（不经模型），用于验证协议链路 */
    @PostMapping("/servers/{id}/call")
    public Mono<CommonResult<String>> call(@PathVariable Long id,
                                           @RequestBody Map<String, Object> body) {
        return bounded(() -> {
            AiMcpServer server = serverMapper.selectById(id);
            if (server == null) {
                return CommonResult.error(GlobalErrorCodeConstants.BAD_REQUEST.getCode(), "MCP 服务不存在: " + id);
            }
            String toolName = String.valueOf(body.get("toolName"));
            @SuppressWarnings("unchecked")
            Map<String, Object> arguments = (Map<String, Object>) body.getOrDefault("arguments", Collections.emptyMap());
            return CommonResult.success(mcpClientManager.callTool(server, toolName, arguments));
        });
    }

    /** 断开并释放某个 MCP 客户端连接 */
    @PostMapping("/servers/{id}/disconnect")
    public Mono<CommonResult<Map<String, Object>>> disconnect(@PathVariable Long id) {
        return bounded(() -> {
            mcpClientManager.closeClient(id);
            AiMcpServer update = new AiMcpServer();
            update.setId(id);
            update.setStatus("disconnected");
            serverMapper.updateById(update);
            return CommonResult.success(Map.of("id", id, "connected", false));
        });
    }

    /** 汇总所有已连接 MCP Server 暴露的工具定义 */
    @GetMapping("/tools")
    public Mono<CommonResult<List<Map<String, Object>>>> tools() {
        return bounded(() -> {
            List<Map<String, Object>> tools = new ArrayList<>();
            List<AiMcpServer> servers = serverMapper.selectList(
                    Wrappers.<AiMcpServer>lambdaQuery().eq(AiMcpServer::getStatus, "connected"));
            for (AiMcpServer server : servers) {
                McpSyncClient client = mcpClientManager.getOrCreateClient(server);
                if (client == null) {
                    continue;
                }
                McpSchema.ListToolsResult result = client.listTools();
                if (result == null || result.tools() == null) {
                    continue;
                }
                for (McpSchema.Tool tool : result.tools()) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("server", server.getName());
                    item.put("name", tool.name());
                    item.put("description", tool.description());
                    item.put("inputSchema", tool.inputSchema());
                    tools.add(item);
                }
            }
            return CommonResult.success(tools);
        });
    }

    private <T> Mono<T> bounded(java.util.function.Supplier<T> supplier) {
        return Mono.fromSupplier(supplier).subscribeOn(Schedulers.boundedElastic());
    }
}
