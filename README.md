# Home Agent Monorepo

Home Agent 是一个面向本地/服务器运维场景的 AI Agent 控制台。当前项目已经从早期骨架推进到可运行的三模块原型：前端控制台、Spring Boot 后端、FastAPI/FastMCP 工具服务。

## 当前进度

- 前端已迁移为 `Vue 3 + Vite + Element Plus` 控制台，包含聊天、服务器、模型、MCP、Skills 等主要页面。
- 后端已提供聊天式运维 API、模型管理、服务器管理、MCP 服务管理、命令生成/风险判断/确认执行等能力。
- 后端数据已切换到 MySQL，包含服务器、模型、MCP 配置、聊天会话、消息和上下文摘要等表结构脚本。
- Agent Service 已提供 FastMCP 工具服务，当前内置 `shell_tool`，可通过 SSE/stdio 方式启动。
- 后端已支持 Codex 风格 Skill 目录，当前包含 `server_ops`、`command_plan`、`result_explain`。
- 当前 SSH 执行仍使用 `MockSshExecutor`，真实远程执行尚未接入。

## 目录结构

```text
home_agent/
  agent-service/   FastAPI/FastMCP 工具服务
  backend/         Spring Boot 后端 API 与业务编排
  frontend/        Vue 3 前端控制台
  docs/modules/    模块设计与说明文档
```

## 模块说明

| 模块 | 说明 | 文档 |
| --- | --- | --- |
| `frontend` | Vue 3 + Vite + Element Plus 控制台，负责页面交互与调用后端 API | `frontend/README.md` |
| `backend` | Spring Boot 后端，负责会话、模型、服务器、MCP、风险判断与命令编排 | `backend/README.md` |
| `agent-service` | FastMCP 工具服务，当前提供本机 shell 工具 | `agent-service/README.md` |
| `docs/modules` | 各模块拆分说明 | `docs/modules/` |

## 快速启动

### 1. 准备 MySQL

后端默认连接：

```yaml
url: jdbc:mysql://localhost:3306/home_agent
username: root
password: 123456
```

先创建数据库，再按 `backend/sql/` 中的脚本初始化表结构。数据库连接配置位于：

```text
backend/src/main/resources/application.yml
```

### 2. 启动后端

```bash
cd backend
mvn spring-boot:run
```

默认端口：

```text
http://localhost:8080
```

### 3. 启动前端

```bash
cd frontend
npm install
npm run dev
```

默认访问：

```text
http://localhost:5173
```

Vite 开发模式会把 `/api` 代理到 `http://localhost:8080`。

### 4. 启动 Agent Service MCP 服务

stdio 模式：

```bash
cd agent-service
python -m app.mcp_server
```

SSE 模式：

```bash
cd agent-service
fastmcp run app/mcp_server.py:mcp --transport sse --port 8000
```

MCP 管理页面可配置 endpoint：

```text
http://localhost:8000/mcp
```

## 主要能力

### 聊天式运维

- `POST /api/command/chat`
- 支持 SSE 流式返回。
- 支持按消息自动匹配 Skills。
- 支持按服务器 ID 或消息内容选择目标服务器。
- 支持动态加载目标服务器关联的 MCP 服务。

### 命令链路

- 生成命令建议。
- 后端做最终风险判断。
- 高风险或需确认命令进入确认流程。
- 确认后执行并返回结果。

当前执行器仍是 mock，实现位置：

```text
backend/src/main/java/com/homeagent/backend/service/MockSshExecutor.java
```

### 模型管理

- `GET /api/admin/models`
- 支持 `ollama`、`openai` 类型模型提供商。
- 支持 `CHAT`、`EMBEDDING`、`RERANK` 模型类型。
- 每种模型类型同时最多启用一个模型。

### 服务器管理

- `GET /api/servers`
- 支持维护服务器名称、地址、标签、备注等信息。
- 聊天请求可基于服务器信息构建上下文和动态 MCP 候选。

### MCP 管理

- `GET /api/admin/mcp/servers`
- 支持新增、更新、删除、启用、停用 MCP 服务。
- 支持同步 `tools/list`。
- 支持调用已启用 MCP 服务的 tool。
- 当前后端支持 HTTP、Streamable HTTP、SSE endpoint 的 JSON-RPC 调用；`STDIO` 配置可保存，但暂不由后端托管子进程。

### Skills

Skill 目录位于：

```text
backend/skills/
```

当前内置：

- `server_ops`：服务器运维排障。
- `command_plan`：命令规划与风险提示。
- `result_explain`：命令结果解释。

## 测试与构建

后端测试：

```bash
cd backend
mvn test
```

前端构建：

```bash
cd frontend
npm run build
```

## 当前限制

- 真实 SSH 执行器未接入，命令执行仍为 mock。
- Agent Service 当前只提供基础 `shell_tool`。
- 后端已能管理 MCP 配置和调用远端 MCP 工具，但暂不负责拉起 stdio MCP 子进程。
- 数据库连接参数仍写在 `application.yml`，后续应迁移到环境变量或本地配置覆盖。

## 下一步建议

1. 接入真实 SSH 执行器，并完善命令执行审计。
2. 将数据库、模型 API Key 等敏感配置迁移到环境变量。
3. 完善 Agent Service 的工具集，例如文件查看、进程检查、日志检索等。
4. 补充端到端联调脚本，覆盖“前端聊天 -> 后端 SSE -> MCP tool -> 结果解释”链路。
5. 为前端核心交互补充冒烟测试。
