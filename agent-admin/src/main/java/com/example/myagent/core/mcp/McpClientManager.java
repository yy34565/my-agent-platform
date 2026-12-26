package com.example.myagent.core.mcp;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.example.myagent.domain.AiMcpServer;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientSseClientTransport;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.jackson2.JacksonMcpJsonMapper;
import io.modelcontextprotocol.spec.McpClientTransport;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;
import reactor.core.scheduler.Schedulers;

import java.net.http.HttpRequest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 动态 MCP 客户端实例管理器与连接池（对标原项目 McpClientManager）
 * <p>
 * 1. 支持三种传输：1=SSE、2=Streamable HTTP、3=Stdio 子进程；
 * 2. testConnection 握手并拉取工具清单，成功后缓存 McpSyncClient（key=serverId）；
 * 3. getToolCallbacks 把 MCP Server 的工具转成 Spring AI ToolCallback，
 *    与 @Tool、SKILL.md 统一挂进 ChatOptions；
 * 4. WebFlux 非阻塞线程上调用时切到独立线程池，避免阻塞 Netty 事件循环。
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class McpClientManager {

    private final ObjectMapper objectMapper;
    private final Map<Long, McpSyncClient> clientCache = new ConcurrentHashMap<>();

    public record McpTestResult(Long id, String name, String status,
                                List<String> capabilities, String errorMsg, LocalDateTime lastConnectDt) {
    }

    /** 测试连通性并获取工具能力清单 */
    public McpTestResult testConnection(AiMcpServer server) {
        if (Schedulers.isNonBlockingThread(Thread.currentThread())) {
            try {
                return CompletableFuture.supplyAsync(() -> doTestConnection(server)).get(20, TimeUnit.SECONDS);
            } catch (Exception e) {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                log.error("[testConnection] MCP [{}] 异步测试异常: {}", server.getName(), cause.getMessage());
                return new McpTestResult(server.getId(), server.getName(), "error",
                        Collections.emptyList(), cause.getMessage(), LocalDateTime.now());
            }
        }
        return doTestConnection(server);
    }

    private McpTestResult doTestConnection(AiMcpServer server) {
        McpSyncClient client = clientCache.get(server.getId());
        boolean createdNew = false;
        try {
            if (client == null || !client.isInitialized()) {
                if (client != null) {
                    clientCache.remove(server.getId());
                    try { client.closeGracefully(); } catch (Exception ignored) { }
                }
                client = buildClient(server);
                client.initialize();
                clientCache.put(server.getId(), client);
                createdNew = true;
            }
            McpSchema.ListToolsResult toolsResult = client.listTools();
            List<String> capabilities = new ArrayList<>();
            if (toolsResult != null && toolsResult.tools() != null) {
                for (McpSchema.Tool tool : toolsResult.tools()) {
                    capabilities.add(tool.name());
                }
            }
            log.info("[testConnection] MCP [{}] 连接成功，工具: {}", server.getName(), capabilities);
            return new McpTestResult(server.getId(), server.getName(), "connected",
                    capabilities, null, LocalDateTime.now());
        } catch (Exception e) {
            log.error("[testConnection] MCP [{}] 连接失败: {}", server.getName(), e.getMessage(), e);
            if (createdNew) {
                closeClient(server.getId());
            } else {
                clientCache.remove(server.getId());
            }
            return new McpTestResult(server.getId(), server.getName(), "error",
                    Collections.emptyList(), extractErrorDetail(e), LocalDateTime.now());
        }
    }

    /** 获取或创建已握手的服务端连接 */
    public McpSyncClient getOrCreateClient(AiMcpServer server) {
        if (server == null || server.getId() == null) {
            return null;
        }
        if (Schedulers.isNonBlockingThread(Thread.currentThread())) {
            try {
                return CompletableFuture.supplyAsync(() -> doGetOrCreateClient(server)).get(65, TimeUnit.SECONDS);
            } catch (Exception e) {
                log.warn("[getOrCreateClient] MCP [{}] 异步获取失败: {}", server.getName(), e.getMessage());
                return null;
            }
        }
        return doGetOrCreateClient(server);
    }

    private McpSyncClient doGetOrCreateClient(AiMcpServer server) {
        return clientCache.compute(server.getId(), (id, existing) -> {
            if (existing != null && existing.isInitialized()) {
                return existing;
            }
            if (existing != null) {
                try { existing.closeGracefully(); } catch (Exception ignored) { }
            }
            try {
                McpSyncClient newClient = buildClient(server);
                newClient.initialize();
                return newClient;
            } catch (Exception e) {
                log.warn("[getOrCreateClient] MCP [{}] 连接失败: {}", server.getName(), e.getMessage());
                return null;
            }
        });
    }

    /** 把启用的 MCP Server 工具统一转成 Spring AI ToolCallback */
    public List<ToolCallback> getToolCallbacks(List<AiMcpServer> servers) {
        if (CollUtil.isEmpty(servers)) {
            return Collections.emptyList();
        }
        List<ToolCallback> callbacks = new ArrayList<>();
        for (AiMcpServer server : servers) {
            try {
                McpSyncClient client = getOrCreateClient(server);
                if (client != null) {
                    McpSchema.ListToolsResult tools = client.listTools();
                    if (tools == null || tools.tools() == null || tools.tools().isEmpty()) {
                        continue;
                    }
                    SyncMcpToolCallbackProvider provider = SyncMcpToolCallbackProvider.builder()
                            .mcpClients(client)
                            .build();
                    callbacks.addAll(Arrays.asList(provider.getToolCallbacks()));
                }
            } catch (Exception e) {
                log.warn("[getToolCallbacks] MCP [{}] 异常: {}", server.getName(), e.getMessage());
            }
        }
        return callbacks;
    }

    /** 直接调用某个 MCP 工具，便于页面调试验证 */
    public String callTool(AiMcpServer server, String toolName, Map<String, Object> arguments) {
        McpSyncClient client = getOrCreateClient(server);
        if (client == null) {
            throw new IllegalStateException("MCP 服务未连接: " + server.getName());
        }
        McpSchema.CallToolRequest request = new McpSchema.CallToolRequest(toolName,
                arguments == null ? Collections.emptyMap() : arguments);
        McpSchema.CallToolResult result = client.callTool(request);
        if (result == null) {
            return "（空结果）";
        }
        StringBuilder sb = new StringBuilder();
        if (result.content() != null) {
            for (McpSchema.Content content : result.content()) {
                if (content instanceof McpSchema.TextContent text) {
                    sb.append(text.text());
                }
            }
        }
        if (result.isError() != null && result.isError()) {
            return "[MCP 工具错误] " + sb;
        }
        return sb.toString();
    }

    private McpSyncClient buildClient(AiMcpServer server) {
        JacksonMcpJsonMapper jsonMapper = new JacksonMcpJsonMapper(objectMapper);
        McpClientTransport transport;
        Integer type = server.getTransportType() == null ? 1 : server.getTransportType();

        if (type == 1 || type == 2) {
            boolean streamable = type == 2;
            String endpoint = StrUtil.blankToDefault(server.getEndpoint(), "");
            if (streamable) {
                HttpClientStreamableHttpTransport.Builder builder =
                        HttpClientStreamableHttpTransport.builder(endpoint).jsonMapper(jsonMapper);
                builder.customizeRequest(req -> applyAuth(req, server));
                transport = builder.build();
            } else {
                HttpClientSseClientTransport.Builder builder =
                        HttpClientSseClientTransport.builder(endpoint).jsonMapper(jsonMapper);
                builder.customizeRequest(req -> applyAuth(req, server));
                transport = builder.build();
            }
        } else if (type == 3) {
            ServerParameters.Builder paramBuilder = ServerParameters.builder(server.getCommand());
            if (CollUtil.isNotEmpty(server.getArgs())) {
                paramBuilder.args(server.getArgs());
            }
            Map<String, String> env = new HashMap<>();
            // Windows 下保留系统 PATH 原样，避免覆盖成 POSIX 路径导致 python/node 找不到
            String currentPath = System.getenv("PATH");
            if (StrUtil.isNotBlank(currentPath)) {
                env.put("PATH", currentPath);
            }
            // 强制 Python 子进程使用 UTF-8 输出，避免中文在 gbk 管道中乱码
            env.putIfAbsent("PYTHONIOENCODING", "utf-8");
            env.putIfAbsent("PYTHONUTF8", "1");
            if (server.getEnvVars() != null) {
                env.putAll(server.getEnvVars());
            }
            paramBuilder.env(env);
            transport = new StdioClientTransport(paramBuilder.build(), jsonMapper);
        } else {
            throw new IllegalArgumentException("不支持的 MCP 传输类型: " + type);
        }

        Duration timeout = type == 3 ? Duration.ofSeconds(60) : Duration.ofSeconds(20);
        return McpClient.sync(transport).requestTimeout(timeout).build();
    }

    private void applyAuth(HttpRequest.Builder req, AiMcpServer server) {
        req.header("User-Agent", "Mozilla/5.0 (compatible; my-agent-MCP/1.0)");
        Integer authType = server.getAuthType();
        Map<String, Object> authConfig = server.getAuthConfig();
        if (authType == null || authType == 0 || authConfig == null) {
            return;
        }
        if (authType == 1) {
            String key = StrUtil.blankToDefault(String.valueOf(authConfig.getOrDefault("key", "X-API-Key")), "X-API-Key");
            String value = (String) authConfig.get("value");
            if (StrUtil.isNotBlank(value)) {
                req.header(key, value);
            }
        } else if (authType == 2 || authType == 3) {
            String token = (String) authConfig.get("token");
            if (StrUtil.isNotBlank(token)) {
                String t = token.trim();
                req.header("Authorization", StrUtil.startWithIgnoreCase(t, "Bearer ") ? t : "Bearer " + t);
            }
        }
    }

    public void closeClient(Long serverId) {
        if (serverId == null) {
            return;
        }
        McpSyncClient client = clientCache.remove(serverId);
        if (client != null) {
            try { client.closeGracefully(); } catch (Exception e) {
                log.warn("[closeClient] 关闭 MCP [{}] 异常: {}", serverId, e.getMessage());
            }
        }
    }

    public boolean isConnected(Long serverId) {
        McpSyncClient client = clientCache.get(serverId);
        return client != null && client.isInitialized();
    }

    @PreDestroy
    public void closeAll() {
        log.info("[closeAll] 关闭所有 MCP 客户端连接, 数量: {}", clientCache.size());
        clientCache.keySet().forEach(this::closeClient);
    }

    private String extractErrorDetail(Throwable e) {
        if (e == null) return "未知异常";
        StringBuilder sb = new StringBuilder(StrUtil.blankToDefault(e.getMessage(), e.getClass().getSimpleName()));
        Throwable cur = e.getCause();
        while (cur != null && cur != e) {
            if (cur.getMessage() != null && !sb.toString().contains(cur.getMessage())) {
                sb.append(" -> ").append(cur.getMessage());
            }
            cur = cur.getCause();
        }
        return sb.toString();
    }
}
