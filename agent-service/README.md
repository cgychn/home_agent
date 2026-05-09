# Agent Service

FastAPI Agent 服务模块。

## SSE / HTTP auth

服务端使用 FastMCP 原生 Bearer token auth。SSE / HTTP 客户端必须通过 HTTP header 传入令牌：

```text
Authorization: Bearer replace-with-a-long-random-token
```

启动前配置：

```powershell
$env:MCP_BEARER_TOKEN = "replace-with-a-long-random-token"
```

可选安全配置：

```powershell
# 只允许这些命令名作为命令开头，逗号分隔；不配置则不限制命令名
$env:MCP_SHELL_ALLOWED_COMMANDS = "git,npm,python"

# 只允许在指定目录及其子目录中执行
$env:MCP_SHELL_ALLOWED_CWD_ROOT = "D:\projects\home_agent"

# Bearer token 对应的 client_id，默认 home-agent-client
$env:MCP_AUTH_CLIENT_ID = "home-agent-client"
```

启动 MCP SSE server：

```bash
fastmcp run app\mcp_server.py:mcp --transport sse --port 8000
```

SSE 服务启动后，MCP 客户端的连接地址通常是：

```text
http://127.0.0.1:8000/sse
```

调用 `shell_tool` 时只传命令参数，认证由 SSE / HTTP header 处理：

```json
{
  "command": "git status",
  "cwd": "D:\\projects\\home_agent",
  "timeout_seconds": 30,
  "max_output_chars": 20000
}
```

如果配置了 `MCP_SHELL_ALLOWED_COMMANDS`，`command` 的第一个 token 必须在白名单中，并且服务端会用参数列表直接执行，不经过 shell；如果配置了 `MCP_SHELL_ALLOWED_CWD_ROOT`，`cwd` 必须位于该目录或其子目录内。

当前 MCP tool：

- `shell_tool`：执行本机 shell 命令，参数为 `command`、`cwd`、`timeout_seconds`、`max_output_chars`
- 返回结构固定为 `return_value`、`stdout`、`errorout`
