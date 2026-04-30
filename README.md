# Home Agent Monorepo

当前仓库按模块拆分为：

- [`backend`](D:\projects\home_agent\backend): Spring Boot 后端，负责业务编排、风控、任务状态与 API
- [`agent-service`](D:\projects\home_agent\agent-service): FastAPI Agent 服务，负责命令生成与结果解释
- [`frontend`](D:\projects\home_agent\frontend): 前端原型，负责页面交互与调用后端 API
- [`docs/modules`](D:\projects\home_agent\docs\modules): 各模块说明文档

当前实现目标：

1. 起出可运行的模块骨架
2. 打通“生成命令 -> 风险判断 -> 确认执行 -> 查看结果”的最小链路
3. 为每个模块补齐 markdown 文档，便于后续扩展

当前阶段说明：

- `backend` 的服务器与模型管理数据已切换到 MySQL
- `backend` 先使用 mock SSH 执行器代替真实 SSH
- `backend` 先使用本地规则型 Agent 适配器，后续再切到真实 `agent-service` HTTP 调用
- `frontend` 当前为轻量原型，不依赖 Node 安装即可阅读结构
