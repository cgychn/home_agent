from abc import ABC, abstractmethod
from typing import Any

from pydantic import BaseModel


class McpToolCallResult(BaseModel):
    return_value: int | None
    stdout: str = ""
    errorout: str = ""


class McpTool(ABC):
    name: str
    title: str
    description: str
    input_schema: dict[str, Any]

    def metadata(self) -> dict[str, Any]:
        return {
            "name": self.name,
            "title": self.title,
            "description": self.description,
            "inputSchema": self.input_schema,
        }

    @abstractmethod
    def call(self, arguments: dict[str, Any]) -> McpToolCallResult:
        raise NotImplementedError
