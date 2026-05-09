import os
import shlex
import subprocess
from typing import Any

from pydantic import BaseModel, Field, ValidationError

from app.mcp_tools.base import McpTool, McpToolCallResult

ALLOWED_COMMANDS_ENV = "MCP_SHELL_ALLOWED_COMMANDS"
ALLOWED_CWD_ROOT_ENV = "MCP_SHELL_ALLOWED_CWD_ROOT"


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

        command_parts, command_error = self._validate_command(args.command)
        if command_error:
            return McpToolCallResult(return_value=-1, errorout=command_error)

        cwd = os.path.abspath(args.cwd or os.getcwd())
        if not os.path.isdir(cwd):
            return McpToolCallResult(
                return_value=-1,
                errorout=f"工作目录不存在: {cwd}",
            )

        cwd_error = self._validate_cwd(cwd)
        if cwd_error:
            return McpToolCallResult(return_value=-1, errorout=cwd_error)

        try:
            completed = subprocess.run(
                command_parts or args.command,
                cwd=cwd,
                shell=command_parts is None,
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

    @staticmethod
    def _validate_command(command: str) -> tuple[list[str] | None, str | None]:
        allowed_commands = [
            item.strip()
            for item in os.getenv(ALLOWED_COMMANDS_ENV, "").split(",")
            if item.strip()
        ]
        if not allowed_commands:
            return None, None

        try:
            command_parts = shlex.split(command, posix=False)
        except ValueError as exc:
            return None, f"命令解析失败: {exc}"

        if not command_parts:
            return None, "命令不能为空"

        executable = command_parts[0].lower()
        if executable in {item.lower() for item in allowed_commands}:
            return command_parts, None

        return None, f"命令不在白名单中: {executable}"

    @staticmethod
    def _validate_cwd(cwd: str) -> str | None:
        allowed_root = os.getenv(ALLOWED_CWD_ROOT_ENV)
        if not allowed_root:
            return None

        root = os.path.abspath(allowed_root)
        try:
            if os.path.commonpath([root, cwd]) == root:
                return None
        except ValueError:
            pass

        return f"工作目录不在允许范围内: {cwd}"
