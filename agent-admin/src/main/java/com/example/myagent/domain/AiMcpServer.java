package com.example.myagent.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.example.myagent.common.pojo.BaseEntity;
import lombok.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * AI MCP 服务端配置（对应 ai_mcp_server）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName(value = "ai_mcp_server", autoResultMap = true)
public class AiMcpServer extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;
    private String description;
    /** 1=SSE, 2=Streamable HTTP, 3=Stdio */
    private Integer transportType;
    private String endpoint;
    private String command;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> args;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, String> envVars;

    /** 0=无认证, 1=API Key, 2=Bearer Token, 3=OAuth */
    private Integer authType;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> authConfig;

    /** connected / disconnected / error */
    private String status;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> capabilities;
    private LocalDateTime lastConnectDt;
}
