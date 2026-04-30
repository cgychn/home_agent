# Backend 模块

目录：[`backend`](D:\projects\home_agent\backend)

职责：

- 对前端提供业务 API
- 管理服务器、任务、任务项
- 统一进行风险判断
- 统一进行确认策略判定
- 调用 Agent 与 SSH 执行器

当前实现：

- Spring Boot 2.7 + Java 8
- 内存版 `ServerService`
- 内存版 `CommandService`
- 规则版 `CommandRiskService`
- Mock 版 `SshExecutor`
- 本地规则版 `AgentFacade`
