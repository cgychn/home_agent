from pathlib import Path
import os
import sys
from typing import Any

from fastmcp import FastMCP
from fastmcp.server.auth.providers.jwt import StaticTokenVerifier

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from app.mcp_tools import create_default_registry


AUTH_TOKEN_ENV = "MCP_BEARER_TOKEN"
AUTH_CLIENT_ID_ENV = "MCP_AUTH_CLIENT_ID"
AUTH_SCOPE = "shell:execute"


def create_auth() -> StaticTokenVerifier:
    token = os.getenv(AUTH_TOKEN_ENV)
    if not token:
        raise RuntimeError(f"Missing required environment variable: {AUTH_TOKEN_ENV}")

    return StaticTokenVerifier(
        tokens={
            token: {
                "client_id": os.getenv(AUTH_CLIENT_ID_ENV, "home-agent-client"),
                "scopes": [AUTH_SCOPE],
            },
        },
        required_scopes=[AUTH_SCOPE],
    )


mcp = FastMCP("home-agent-tools", auth=create_auth())
registry = create_default_registry()


@mcp.tool(
    name="shell_tool",
    description="执行一条 shell 命令，并返回 return_value、stdout、errorout。",
)
def shell_tool(
    command: str,
    cwd: str | None = None,
    timeout_seconds: int = 30,
    max_output_chars: int = 20000,
) -> dict[str, Any]:
    result = registry.call_tool(
        "shell_tool",
        {
            "command": command,
            "cwd": cwd,
            "timeout_seconds": timeout_seconds,
            "max_output_chars": max_output_chars,
        },
    )
    return result.model_dump()


if __name__ == "__main__":
    mcp.run()
