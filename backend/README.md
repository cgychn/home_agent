# Backend

Spring Boot 后端模块。

运行职责：

- 提供 REST API
- 负责任务编排
- 做最终风险判断
- 执行确认后的命令

启动方式：

```bash
mvn spring-boot:run
```

接口定义：

1. /api/command/chat
   
   聊天接口，使用sse长连接和前台交互，流式输出token，如果某些操作需要用户确认，也应当在此接口中通过特殊的格式相应前台。
   该接口会自动使用系统中启用的 `CHAT` 类型模型。
   请求体可选传入 `skills`，例如：

   ```json
   {
     "message": "帮我看一下 8003 端口为什么不可用",
     "conversationId": "web-session-001",
     "skills": ["server_ops", "command_plan"]
   }
   ```

   如果未传 `skills`，后端会根据消息关键词自动选择合适 skill，并通过 SSE `skills` 事件返回本次命中的 skill 列表。

   聊天请求也可以传入 `serverIds` 指定本轮目标服务器；如果未传，后端会从用户消息中匹配服务器名称、host、标签、备注、`所有服务器` 这类全量表达，以及 `server 1` / `服务器1` / `1号服务器` 这类编号表达。匹配到目标服务器后，本轮只动态加载这些服务器对应的 agent-service MCP 服务；如果没有明确命中特定服务器，则会把用户拥有的全部服务器作为候选写入系统 prompt，并动态加载这些服务器的 MCP 服务，让模型根据用户消息选择。后端会通过 SSE `servers`、`mcp` 事件返回本轮候选服务器和 MCP 服务。

   ```json
   {
     "message": "在 web-01 上查看 nginx 最近 100 行错误日志",
     "conversationId": "web-session-001",
     "serverIds": [1]
   }
   ```

   可选 skill 列表：

   - `GET /api/command/chat/skills`

   Skill 定义使用 Codex 风格目录格式，默认启动时读取 `backend/skills/*/SKILL.md`。可通过 `application.yml` 修改：

   ```yaml
   home-agent:
     chat:
       skills-dir: skills
   ```

   单个 skill 目录格式：

   ```text
   skills/
     server_ops/
       SKILL.md
       agents/
         openai.yaml
       references/
       scripts/
       assets/
   ```

   `SKILL.md` 使用 YAML frontmatter + Markdown 正文。正文可以很长，会整体作为该 skill 的 system prompt 注入模型。

   ```markdown
   ---
   name: server_ops
   description: 面向 Linux 服务器排障、状态检查和安全命令建议。
   metadata:
     display-name: 服务器运维
     keywords:
       - 端口
       - 进程
       - 日志
   ---

   # 服务器运维

   这里写长说明、工作流、注意事项和示例。
   ```

   可选的 `agents/openai.yaml` 用于前端展示信息：

   ```yaml
   interface:
     display_name: "服务器运维"
     short_description: "Linux 服务器排障、状态检查和安全命令建议"
     icon_small: "./assets/server-ops-small.svg"
     icon_large: "./assets/server-ops.png"
     default_prompt: "使用服务器运维 skill，帮我排查这台服务器的问题。"
   ```

2. /api/admin/models

   模型管理接口，支持：

   - 添加模型提供商
   - 模型提供商类型分为 `ollama`、`openai`
   - 在提供商下添加模型
   - 模型类型分为 `CHAT`、`EMBEDDING`、`RERANK`
   - 三种类型在系统中各自同时最多只能启用一个模型

   主要接口：

   - `GET /api/admin/models` 查询模型目录和当前启用模型
   - `GET /api/admin/models/providers` 查询提供商列表
   - `GET /api/admin/models/items` 查询模型列表
   - `POST /api/admin/models/providers` 新增提供商
   - `POST /api/admin/models/providers/{providerId}/items` 在提供商下新增模型
   - `POST /api/admin/models/items/{modelId}/enable` 启用模型，会自动停用同类型已启用模型
   - `POST /api/admin/models/items/{modelId}/disable` 停用模型

   提供商请求示例：

   ```json
   {
     "name": "Local Ollama",
     "type": "ollama",
     "baseUrl": "http://localhost:11434"
   }
   ```

3. /api/admin/mcp

   MCP 服务管理接口，支持用户动态配置、启用、停用、持久化 MCP 服务，并可调用已启用 MCP 服务的 tool。

   数据表：

   - `mcp_server_config`

   主要接口：

   - `GET /api/admin/mcp/servers` 查询 MCP 服务列表
   - `POST /api/admin/mcp/servers` 新增 MCP 服务
   - `PUT /api/admin/mcp/servers/{serverId}` 更新 MCP 服务
   - `DELETE /api/admin/mcp/servers/{serverId}` 删除 MCP 服务
   - `POST /api/admin/mcp/servers/{serverId}/enable` 启用 MCP 服务
   - `POST /api/admin/mcp/servers/{serverId}/disable` 停用 MCP 服务
   - `POST /api/admin/mcp/servers/{serverId}/sync-tools` 通过 `tools/list` 同步工具清单
   - `POST /api/admin/mcp/servers/{serverId}/tools/{toolName}/call` 调用已启用 MCP 服务的工具
   - `POST /api/admin/mcp/servers/{serverId}/tools/call` 从请求体读取 `toolName` 并调用工具，适合 tool 名包含特殊字符的场景

   请求示例：

   ```json
   {
     "name": "Home Agent Tools",
     "code": "home_agent_tools",
     "transportType": "STREAMABLE_HTTP",
     "endpointUrl": "http://localhost:8000/mcp",
     "headers": {
       "Authorization": "Bearer token"
     },
     "tools": [
       {
         "name": "shell_tool",
         "description": "执行一条 shell 命令"
       }
     ],
     "enabled": true,
     "remark": "本地 MCP 工具服务"
   }
   ```

   Tool 调用示例：

   ```json
   {
     "toolName": "shell_tool",
     "arguments": {
       "command": "pwd",
       "timeout_seconds": 10
     }
   }
   ```

   当前后端调用能力支持 HTTP / Streamable HTTP / SSE endpoint 的 JSON-RPC `tools/list` 与 `tools/call`；`STDIO` 配置可持久化和启停，但后端暂不托管 stdio MCP 子进程。

   ```json
   {
     "name": "OpenAI",
     "type": "openai",
     "baseUrl": "https://api.openai.com/v1",
     "apiKey": "sk-..."
   }
   ```

   模型请求示例：

   ```json
   {
     "name": "GPT 4.1 mini",
     "modelKey": "gpt-4.1-mini",
     "type": "CHAT",
     "enabled": true,
     "extraParams": {
       "temperature": 0.2,
       "max_tokens": 1024
     }
   }
   ```
