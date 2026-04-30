from app.mcp_tools.base import McpTool, McpToolCallResult
from app.mcp_tools.shell_tool import ShellTool


class McpToolRegistry:
    def __init__(self) -> None:
        self._tools: dict[str, McpTool] = {}

    def register(self, tool: McpTool) -> None:
        self._tools[tool.name] = tool

    def list_tools(self) -> list[dict]:
        return [tool.metadata() for tool in self._tools.values()]

    def call_tool(self, name: str, arguments: dict) -> McpToolCallResult:
        tool = self._tools.get(name)
        if tool is None:
            return McpToolCallResult(return_value=-1, errorout=f"Unknown MCP tool: {name}")
        return tool.call(arguments)


def create_default_registry() -> McpToolRegistry:
    registry = McpToolRegistry()
    registry.register(ShellTool())
    return registry
