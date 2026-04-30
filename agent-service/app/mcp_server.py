from pathlib import Path
import sys
from typing import Any

from fastmcp import FastMCP

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from app.mcp_tools import create_default_registry

mcp = FastMCP("home-agent-tools")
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
