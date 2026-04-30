import os
import subprocess
from typing import Any

from pydantic import BaseModel, Field, ValidationError

from app.mcp_tools.base import McpTool, McpToolCallResult


class ShellToolArguments(BaseModel):
    command: str = Field(min_length=1, description="要执行的命令")
    cwd: str | None = Field(default=None, description="命令工作目录，默认使用 agent-service 当前目录")
    timeout_seconds: int = Field(default=30, ge=1, le=300, description="命令超时时间，单位秒")
    max_output_chars: int = Field(default=20000, ge=1000, le=200000, description="stdout/errorout 最大返回字符数")


class ShellTool(McpTool):
    name = "shell_tool"
    title = "Shell Tool"
    description = "执行一条 shell 命令，并返回 return_value、stdout、errorout。"
    input_schema = ShellToolArguments.model_json_schema()

    def call(self, arguments: dict[str, Any]) -> McpToolCallResult:
        try:
            args = ShellToolArguments.model_validate(arguments)
        except ValidationError as exc:
            return McpToolCallResult(
                return_value=-1,
                errorout=f"参数校验失败: {exc.errors()}",
            )

        cwd = args.cwd or os.getcwd()
        if not os.path.isdir(cwd):
            return McpToolCallResult(
                return_value=-1,
                errorout=f"工作目录不存在: {cwd}",
            )

        try:
            completed = subprocess.run(
                args.command,
                cwd=cwd,
                shell=True,
                text=True,
                capture_output=True,
                timeout=args.timeout_seconds,
            )
            return McpToolCallResult(
                return_value=completed.returncode,
                stdout=self._truncate(completed.stdout, args.max_output_chars),
                errorout=self._truncate(completed.stderr, args.max_output_chars),
            )
        except subprocess.TimeoutExpired as exc:
            stdout = self._truncate(exc.stdout or "", args.max_output_chars)
            stderr = self._truncate(exc.stderr or "", args.max_output_chars)
            return McpToolCallResult(
                return_value=None,
                stdout=stdout,
                errorout=stderr or f"命令执行超时: {args.timeout_seconds}s",
            )

    @staticmethod
    def _truncate(value: str, max_chars: int) -> str:
        if len(value) <= max_chars:
            return value
        return value[:max_chars] + "\n...[truncated]"
