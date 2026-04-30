# Agent Service

FastAPI Agent 服务模块。

启动 MCP stdio server：

```bash
D:\anaconda_env\python3.10\python.exe -m app.mcp_server
```

启动 MCP SSE server：

```bash
fastmcp run app\mcp_server.py:mcp --transport sse --port 8000
```

当前 MCP tool：

- `shell_tool`：执行本机 shell 命令，参数为 `command`、`cwd`、`timeout_seconds`、`max_output_chars`
- 返回结构固定为 `return_value`、`stdout`、`errorout`
