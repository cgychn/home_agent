# Agent Service 模块

目录：[`agent-service`](D:\projects\home_agent\agent-service)

职责：

- 提供 MCP tools 服务
- 执行 shell 命令并输出严格 JSON 结果

当前实现：

- Pydantic 模型
- MCP tool registry，用于把 Python 能力按 tool 模块注册
- `shell_tool` MCP tool，用于执行本机 shell 命令并返回 `return_value`、`stdout`、`errorout`

MCP tool 约定：

- 每个 tool 放在 `agent-service/app/mcp_tools/` 下独立模块
- tool 继承 `McpTool`，提供 `name`、`description`、`input_schema` 和 `call(arguments)`
- tool 调用结果固定为 `return_value`、`stdout`、`errorout`
- 在 `create_default_registry()` 中注册后，由 `app.mcp_server` 暴露给 MCP client 调用
- 按 `ai-docs/环境配置.txt` 使用 `D:\anaconda_env\python3.10\python.exe` 运行
- 需要真实 MCP 协议时，启动 `D:\anaconda_env\python3.10\python.exe -m app.mcp_server`
- 需要通过 `fastmcp` CLI 启动 SSE 服务时，使用 `fastmcp run app\mcp_server.py:mcp --transport sse --port 8000`
