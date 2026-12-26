-- =================================================================================
-- 数据库初始化脚本 (MySQL 8.0+)
-- 字符集: utf8mb4 / 排序规则: utf8mb4_unicode_ci
-- =================================================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ---------------------------------------------------------------------------------
-- 模块一：系统基础用户模块
-- ---------------------------------------------------------------------------------

-- 1. 用户信息表 (对应实体: AdminUser -> system_users)
CREATE TABLE `system_users` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '用户ID',
  `username` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '用户账号',
  `password` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '加密后的密码(BCrypt)',
  `nickname` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '用户昵称',
  `remark` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
  `dept_id` bigint DEFAULT NULL COMMENT '部门 ID',
  `email` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '用户邮箱',
  `mobile` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '手机号码',
  `sex` tinyint DEFAULT '0' COMMENT '用户性别 (0: 保密, 1: 男, 2: 女)',
  `avatar` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '用户头像 URL',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '帐号状态 (0: 正常, 1: 停用)',
  `login_ip` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '最后登录IP',
  `login_date` datetime DEFAULT NULL COMMENT '最后登录时间',
  `creator` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  `deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否删除 (0: 否, 1: 是)',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统管理用户表';


-- ---------------------------------------------------------------------------------
-- 模块二：AI 大模型基座配置模块
-- ---------------------------------------------------------------------------------

-- 2. AI 模型管理表 (对应实体: AiModel -> ai_model)
CREATE TABLE `ai_model` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键编号',
  `apikey` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'API 秘钥',
  `name` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '模型友好名称 (如 通义千问-Plus)',
  `model` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '模型物理标志 (如 qwen-plus, deepseek-chat)',
  `platform` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '所属平台 (DashScope, DeepSeek, OpenAI, ZhipuAI 等)',
  `type` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '模型类型 (chat, image, audio, embedding)',
  `sort` int DEFAULT '0' COMMENT '展示排序值',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '状态 (0: 正常启用, 1: 停用)',
  `temperature` double DEFAULT '0.7' COMMENT '温度参数 (0.0~2.0)',
  `max_tokens` int DEFAULT '2048' COMMENT '单条回复最大 Token 数量',
  `max_contexts` int DEFAULT '10' COMMENT '上下文最大携带 Message 数量',
  `creator` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  `deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  KEY `idx_model` (`model`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 大语言模型管理表';


-- ---------------------------------------------------------------------------------
-- 模块三：智能体角色与对话中心模块
-- ---------------------------------------------------------------------------------

-- 3. AI 聊天角色表 (对应实体: AiChatRole -> ai_chat_role)
CREATE TABLE `ai_chat_role` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '角色 ID',
  `code` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '角色业务唯一编码',
  `name` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '角色名称',
  `avatar` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '角色头像',
  `category` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '角色分类',
  `description` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '角色描述',
  `system_message` text COLLATE utf8mb4_unicode_ci COMMENT '角色系统人设与提示词设定',
  `user_id` bigint DEFAULT NULL COMMENT '归属用户编号',
  `model_id` bigint DEFAULT NULL COMMENT '绑定的基座模型编号',
  `knowledge_ids` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '引用的知识库编号列表 (逗号分隔)',
  `tool_ids` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '引用的工具编号列表 (逗号分隔)',
  `skill_ids` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '引用的动态技能编号列表 (逗号分隔)',
  `mcp_client_names` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '引用的静态 MCP Client 名字列表 (逗号分隔)',
  `mcp_server_ids` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '引用的动态 MCP 服务编号列表 (逗号分隔)',
  `public_status` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否公开 (0: 私有, 1: 公开)',
  `sort` int DEFAULT '0' COMMENT '排序值',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '状态 (0: 正常, 1: 停用)',
  `creator` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  `deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_code` (`code`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 智能体角色定义表';

-- 4. AI 对话会话表 (对应实体: AiChatConversation -> ai_chat_conversation)
CREATE TABLE `ai_chat_conversation` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '对话会话 ID',
  `code` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '会话业务唯一编码',
  `user_id` bigint NOT NULL COMMENT '归属用户编号',
  `title` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '新对话' COMMENT '对话标题',
  `role_id` bigint DEFAULT NULL COMMENT '绑定的角色编号',
  `pinned` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否置顶 (0: 否, 1: 是)',
  `pinned_time` datetime DEFAULT NULL COMMENT '置顶时间',
  `model_id` bigint DEFAULT NULL COMMENT '当前生效模型编号',
  `model` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '当前生效模型标志',
  `system_message` text COLLATE utf8mb4_unicode_ci COMMENT '覆盖的角色人设设定',
  `temperature` double DEFAULT NULL COMMENT '会话私有温度参数',
  `max_tokens` int DEFAULT NULL COMMENT '单条回复最大 Token 数量',
  `max_contexts` int DEFAULT NULL COMMENT '上下文最大 Message 数量',
  `creator` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  `deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_code` (`code`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 对话会话表';

-- 5. AI 对话历史消息表 (对应实体: AiChatMessage -> ai_chat_message)
CREATE TABLE `ai_chat_message` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '消息编号',
  `code` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '消息业务唯一编码',
  `conversation_id` bigint NOT NULL COMMENT '对话编号',
  `reply_id` bigint DEFAULT NULL COMMENT '回复消息编号 (问答配对自关联)',
  `model` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '生成此消息的模型标志',
  `model_id` bigint DEFAULT NULL COMMENT '生成此消息的模型编号',
  `role_id` bigint DEFAULT NULL COMMENT '角色编号',
  `type` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '消息类型 (user, assistant, system, tool)',
  `user_id` bigint DEFAULT NULL COMMENT '用户编号',
  `content` text COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '聊天正文内容',
  `reasoning_content` text COLLATE utf8mb4_unicode_ci COMMENT '深度思考/推理思维链内容',
  `use_context` tinyint(1) DEFAULT 1 COMMENT '是否携带历史上下文',
  `segment_ids` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '引用知识库段落编号数组',
  `web_search_pages` text COLLATE utf8mb4_unicode_ci COMMENT '联网搜索的网页参考内容 (JSON)',
  `attachment_urls` text COLLATE utf8mb4_unicode_ci COMMENT '附件 URL 列表 (JSON)',
  `creator` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  `deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_code` (`code`),
  KEY `idx_conversation_id` (`conversation_id`),
  KEY `idx_reply_id` (`reply_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 对话历史消息表';


-- ---------------------------------------------------------------------------------
-- 模块四：RAG 知识库与切片索引模块
-- ---------------------------------------------------------------------------------

-- 6. RAG 知识库主表 (对应实体: AiKnowledge -> ai_knowledge)
CREATE TABLE `ai_knowledge` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `code` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '知识库业务唯一编码',
  `name` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '知识库名称',
  `description` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '知识库描述',
  `embedding_model_id` bigint DEFAULT NULL COMMENT '向量模型编号',
  `embedding_model` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '模型标识',
  `top_k` int DEFAULT '4' COMMENT '单次召回段落数 TopK',
  `similarity_threshold` double DEFAULT '0.7' COMMENT '相似度检索过滤阈值',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '状态 (0: 正常, 1: 禁用)',
  `creator` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  `deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='RAG 知识库主表';

-- 7. RAG 知识库-文档表 (对应实体: AiKnowledgeDocument -> ai_knowledge_document)
CREATE TABLE `ai_knowledge_document` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `code` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '文档业务唯一编码',
  `knowledge_id` bigint NOT NULL COMMENT '所属知识库编号',
  `name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '文档原始名称',
  `url` varchar(512) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '文档存储路径/URL',
  `content` mediumtext COLLATE utf8mb4_unicode_ci COMMENT '提取的文档全文内容',
  `content_length` int DEFAULT NULL COMMENT '文档字符长度',
  `tokens` int DEFAULT NULL COMMENT '文档 Token 总量估算',
  `segment_max_tokens` int DEFAULT '500' COMMENT '分片最大 Token 阈值',
  `split_strategy` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'auto' COMMENT '文档切片策略',
  `retrieval_count` int DEFAULT '0' COMMENT '召回累计命中次数',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '切片解析状态 (0: 成功, 1: 解析中, 2: 失败)',
  `creator` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  `deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_code` (`code`),
  KEY `idx_knowledge_id` (`knowledge_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='RAG 知识库-文档表';

-- 8. RAG 知识库-文档分段表 (对应实体: AiKnowledgeSegment -> ai_knowledge_segment)
CREATE TABLE `ai_knowledge_segment` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `knowledge_id` bigint NOT NULL COMMENT '知识库编号',
  `document_id` bigint NOT NULL COMMENT '文档编号',
  `content` text COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '切片纯文本内容',
  `content_length` int DEFAULT NULL COMMENT '切片内容字符长度',
  `vector_id` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '向量数据库(Qdrant/Milvus)中 Point 编号',
  `tokens` int DEFAULT NULL COMMENT '切片 Token 数量',
  `retrieval_count` int DEFAULT '0' COMMENT '命中召回次数',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '状态 (0: 正常已入库, 1: 禁用)',
  `creator` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  `deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  KEY `idx_document_id` (`document_id`),
  KEY `idx_knowledge_id` (`knowledge_id`),
  KEY `idx_vector_id` (`vector_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='RAG 知识库-文档分段表';


-- ---------------------------------------------------------------------------------
-- 模块五：工具生态、动态技能与 MCP 跨服务模块
-- ---------------------------------------------------------------------------------

-- 9. AI 原生工具表 (对应实体: AiTool -> ai_tool)
CREATE TABLE `ai_tool` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '工具编号',
  `name` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '工具名称 (对应 Spring Bean 容器名称，如 weather_query)',
  `description` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '工具功能描述',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '状态 (0: 正常, 1: 禁用)',
  `creator` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  `deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 原生工具配置表';

-- 10. AI 动态技能表 (对应实体: AiSkill -> ai_skill)
CREATE TABLE `ai_skill` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '技能编号',
  `name` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '技能唯一标识编码 (如 python_data_cleaner)',
  `display_name` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '技能显示名称 (如 Python 数据清洗器)',
  `description` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '技能功能说明 (用于 LLM 识别与 Skill RAG 意图检索)',
  `script_type` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '脚本语言类型 (GROOVY, JAVASCRIPT, PYTHON)',
  `script_code` text COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '技能可执行源码脚本',
  `input_schema` text COLLATE utf8mb4_unicode_ci COMMENT '入参 JSON Schema 描述结构体',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '状态 (0: 正常, 1: 停用)',
  `creator` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  `deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 动态可执行技能表 (沙箱环境)';

-- 11. AI MCP 服务端配置表 (对应实体: AiMcpServer -> ai_mcp_server)
CREATE TABLE `ai_mcp_server` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '服务 ID',
  `name` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '服务唯一标识名称',
  `description` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '服务描述说明',
  `transport_type` tinyint NOT NULL COMMENT '传输协议类型 (1: SSE, 2: Streamable HTTP, 3: Stdio)',
  `endpoint` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '网络端点 URL (SSE/HTTP 模式有效)',
  `command` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '启动命令行 (Stdio 模式有效，如 npx, uvx, node)',
  `args` json DEFAULT NULL COMMENT '启动命令行参数列表 (Stdio 模式 JSON 数组)',
  `env_vars` json DEFAULT NULL COMMENT '子进程注入的环境变量字典 (Stdio 模式 JSON 键值对)',
  `auth_type` tinyint DEFAULT '0' COMMENT '认证方式 (0: 无认证, 1: API Key, 2: Bearer Token, 3: OAuth)',
  `auth_config` json DEFAULT NULL COMMENT '认证配置明细 (JSON)',
  `status` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT 'disconnected' COMMENT '连接状态 (connected, disconnected, error)',
  `capabilities` json DEFAULT NULL COMMENT '暴露的工具/资源能力列表清单 (JSON)',
  `last_connect_dt` datetime DEFAULT NULL COMMENT '最后连接探活测试时间',
  `creator` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  `deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI MCP 跨系统服务连接配置表';


-- ---------------------------------------------------------------------------------
-- 模块六：状态图有环工作流 (Graph Workflow) 引擎模块
-- ---------------------------------------------------------------------------------

-- 12. 工作流模版定义表 (对应实体: AiGraphTemplate -> ai_graph_template)
CREATE TABLE `ai_graph_template` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '工作流模版 ID',
  `code` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '工作流业务唯一编码 (如 contract_audit_graph)',
  `name` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '工作流名称',
  `description` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '工作流业务描述说明',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '状态 (0: 正常启用, 1: 停用下线)',
  `creator` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  `deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 智能体有环工作流模版表';

-- 13. 工作流节点配置表 (对应实体: AiGraphNode -> ai_graph_node)
CREATE TABLE `ai_graph_node` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '节点 ID',
  `graph_id` bigint NOT NULL COMMENT '所属工作流模版 ID',
  `node_code` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '节点内业务唯一编码 (如 reader_node)',
  `name` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '节点显示名称',
  `type` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '节点类型 (AGENT: 智能体角色, CODE: Java物理代码, ROUTER: 路由决策器)',
  `role_id` bigint DEFAULT NULL COMMENT '绑定的角色 ID (类型为 AGENT 时关联 ai_chat_role.id)',
  `config_data` text COLLATE utf8mb4_unicode_ci COMMENT '节点专有配置参数 (JSON 格式)',
  `creator` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  `deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_graph_node` (`graph_id`,`node_code`),
  KEY `idx_graph_id` (`graph_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 工作流节点配置表';

-- 14. 工作流边路由配置表 (对应实体: AiGraphEdge -> ai_graph_edge)
CREATE TABLE `ai_graph_edge` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '连线 ID',
  `graph_id` bigint NOT NULL COMMENT '所属工作流模版 ID',
  `from_node_code` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '起始节点 Code',
  `to_node_code` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '目标节点 Code',
  `condition_type` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'DEFAULT' COMMENT '过渡条件类型 (DEFAULT: 直接跳转, CONDITIONAL: 条件分支路由)',
  `condition_expression` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '条件路由判定表达式 (支持 SpEL 表达式)',
  `creator` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  `deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  KEY `idx_graph_id` (`graph_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 工作流路由连线表';

-- 15. 工作流运行实例表 (对应实体: AiGraphExecution -> ai_graph_execution)
CREATE TABLE `ai_graph_execution` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '运行实例 ID',
  `code` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '运行实例唯一业务编码',
  `graph_id` bigint NOT NULL COMMENT '绑定的工作流模版 ID',
  `user_id` bigint NOT NULL COMMENT '发起用户 ID',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '执行状态 (0: 运行中, 1: 等待人工审批挂起, 2: 成功结束, 3: 异常失败)',
  `current_node_code` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '当前正停留在哪一个节点 Code',
  `state_data` mediumtext COLLATE utf8mb4_unicode_ci COMMENT '序列化后的全局状态上下文数据 (JSON 实时状态快照)',
  `creator` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '更新者',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  `deleted` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_code` (`code`),
  KEY `idx_graph_id` (`graph_id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 工作流执行会话实例表';

-- 16. 工作流状态历史检查点表 (对应实体: AiGraphCheckpoint -> ai_graph_checkpoint)
CREATE TABLE `ai_graph_checkpoint` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '检查点 ID',
  `execution_id` bigint NOT NULL COMMENT '所属运行实例 ID',
  `node_code` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '触发检查点保存的节点 Code',
  `state_snapshot` mediumtext COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '该节点执行完毕后的 State 全局数据快照 (JSON)',
  `creator` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '创建者',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '检查点生成时间',
  PRIMARY KEY (`id`),
  KEY `idx_execution_id` (`execution_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 工作流状态历史检查点表 (用于有环流时间旅行与回溯)';


-- ---------------------------------------------------------------------------------
-- 初始化种子数据 (系统开箱即用)
-- ---------------------------------------------------------------------------------

-- 初始管理员账号: admin / 密码: 123456 (BCrypt 加密密文)
INSERT INTO `system_users` (`id`, `username`, `password`, `nickname`, `remark`, `dept_id`, `email`, `mobile`, `sex`, `avatar`, `status`, `creator`, `create_time`)
VALUES (1, 'admin', '$2a$10$gZ4JbgnKCHrwpNL.U/wmGu/Yqtv7BkFEeS0jesE8nqLSn6d9Wn/cC', '超级管理员', '系统默认超级管理员账户', 1, 'admin@szb.com', '13800138000', 1, 'https://wpimg.wallstcn.com/f778738c-e4f8-4870-b634-56703b4acafe.gif', 0, 'system', NOW())
ON DUPLICATE KEY UPDATE `nickname` = VALUES(`nickname`);

-- 初始原生工具: 天气查询工具
INSERT INTO `ai_tool` (`id`, `name`, `description`, `status`, `creator`, `create_time`)
VALUES (1, 'weather_query', '实时天气查询工具，支持基于城市名称检索当前温度、湿度与天气状况', 0, 'system', NOW())
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`);

-- 初始常用 AI 模型底座注册
INSERT INTO `ai_model` (`id`, `name`, `model`, `platform`, `type`, `sort`, `status`, `temperature`, `max_tokens`, `max_contexts`, `creator`, `create_time`)
VALUES 
(1, '通义千问 Plus', 'qwen-plus', 'DashScope', 'chat', 1, 0, 0.7, 4096, 15, 'system', NOW()),
(2, '通义千问 Turbo', 'qwen-turbo', 'DashScope', 'chat', 2, 0, 0.7, 2048, 10, 'system', NOW()),
(3, 'DeepSeek-V3', 'deepseek-chat', 'DeepSeek', 'chat', 3, 0, 0.6, 4096, 20, 'system', NOW()),
(4, 'DeepSeek-R1 (推理模型)', 'deepseek-reasoner', 'DeepSeek', 'chat', 4, 0, 0.6, 8192, 20, 'system', NOW())
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`);

-- 初始通用智能助手角色
INSERT INTO `ai_chat_role` (`id`, `code`, `name`, `avatar`, `category`, `description`, `system_message`, `model_id`, `tool_ids`, `public_status`, `sort`, `status`, `creator`, `create_time`)
VALUES (1, 'general_assistant', '全能智能专家', 'https://api.dicebear.com/7.x/bottts/svg?seed=expert', '通用助手', '具备联网检索、多工具调用与深层次分析能力的通用大模型智能体', '你是由天工智枢构建的智能助手，具备敏锐的洞察力和严谨的逻辑推理能力。你需要以礼貌、准确、高效的方式协助用户解决各种专业和日常问题。', 1, '1', 1, 1, 0, 'system', NOW())
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`);

SET FOREIGN_KEY_CHECKS = 1;
